package com.sputnikboi.slopmatica.cloud;

import com.sputnikboi.slopmatica.schematic.ModCheck;
import com.google.gson.Gson;
import com.mojang.blaze3d.Blaze3D;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sputnikboi.slopmatica.SlopmaticaActions;
import com.sputnikboi.slopmatica.render.SchematicThumbnails;
import com.sputnikboi.slopmatica.schematic.SchematicFormats;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Slopmatica Cloud: schematics stored per Minecraft account on a Slopmatica Cloud server and kept
 * in sync with {@code schematics/cloud/} in every game instance logged in to that account.
 *
 * <p>Login is the same check servers use: the game proves to Mojang that it holds the account's
 * session for a one-off id, and the cloud server asks Mojang to confirm. The access token itself
 * never leaves the game. The cloud server then hands out its own API token, stored in
 * {@code config/slopmatica-cloud.json}.
 *
 * <p>Sync is two-way against the state of the last sync: a file changed on one side is copied to
 * the other; a file deleted on one side is deleted on the other (locally it goes to
 * {@code schematics/.cloud-trash/}, never straight to nothing); if both sides changed, the cloud
 * version wins and the local one is kept as a "(conflict ...)" copy, which then uploads too.
 */
public final class CloudSync {
    private static final Logger LOGGER = LoggerFactory.getLogger("Slopmatica/cloud");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    /** This many files gone at once, and more than half of them, isn't taken for deleting. */
    private static final int MANY_DELETED = 5;
    private static final long AUTOSYNC_INTERVAL_MS = 60_000;
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH-mm");
    /** Declared after the statics the constructor uses (GSON), so they exist when it runs. */
    public static final CloudSync INSTANCE = new CloudSync();

    /** The public Slopmatica Cloud; any other server can be entered on the Cloud screen. */
    public static final String DEFAULT_URL = "https://homeserver.taila182df.ts.net/slopmatica";

    /** Stored settings and credentials. */
    public static final class Account {
        public String url = DEFAULT_URL;
        public @Nullable String token;
        public @Nullable String uuid;
        public @Nullable String name;
        public boolean autosync = true;
    }

    private volatile @Nullable String applyUrl;
    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NORMAL).build();
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Slopmatica cloud");
        t.setDaemon(true);
        return t;
    });
    private final AtomicBoolean syncing = new AtomicBoolean();
    private Account account;
    private volatile String status = "";
    private volatile long usedBytes = -1, quotaBytes = -1;
    private long lastAutosync;

    private CloudSync() {
        account = loadAccount();
    }

    /** A cloud file added from the schematics board: the post's author and title. */
    public record Source(String author, String title, String postId) {
    }

    /** Board origins by cloud-relative path, from the last sync (or the saved state before one). */
    private volatile Map<String, Source> sources = Map.of();
    private boolean sourcesLoaded;

    /** Your files that are posted on the board, by cloud-relative path: the post's visibility. */
    private volatile Map<String, String> listings = Map.of();

    /** "public", "unlisted" or "private" if this cloud file is one of your board posts; else null. */
    public @Nullable String listingOf(Path file) {
        Path dir = cloudDir().toAbsolutePath().normalize();
        Path abs = file.toAbsolutePath().normalize();
        return abs.startsWith(dir) ? listings.get(dir.relativize(abs).toString().replace('\\', '/')) : null;
    }

    /** Where a file in the cloud folder came from, if it was added from the board. */
    public @Nullable Source sourceOf(Path file) {
        if (!sourcesLoaded && account.uuid != null) {
            sourcesLoaded = true;
            Map<String, Source> saved = SyncState.load(account).sources;
            if (sources.isEmpty() && saved != null) {
                sources = saved;
            }
        }
        Path dir = cloudDir().toAbsolutePath().normalize();
        Path abs = file.toAbsolutePath().normalize();
        return abs.startsWith(dir) ? sources.get(dir.relativize(abs).toString().replace('\\', '/')) : null;
    }

    public Account account() {
        return account;
    }

    public boolean loggedIn() {
        return account.token != null && !account.url.isBlank();
    }

    /** Where to apply for access, while the server refuses this account as not whitelisted; else null. */
    public @Nullable String applyUrl() {
        return applyUrl;
    }

    public String status() {
        return status;
    }

    /** Storage used and limit in bytes; limit -1 = unlimited, used -1 = unknown. */
    public long usedBytes() {
        return usedBytes;
    }

    public long quotaBytes() {
        return quotaBytes;
    }

    public boolean syncing() {
        return syncing.get();
    }

    public static Path cloudDir() {
        return SlopmaticaActions.schematicsDir().resolve("cloud");
    }

    public void setUrl(String url) {
        String clean = url.trim().replaceAll("/+$", "");
        if (!clean.equals(account.url)) {
            account.url = clean;
            // A different server knows nothing of the old token.
            account.token = null;
            saveAccount();
        }
    }

    public void setAutosync(boolean on) {
        account.autosync = on;
        saveAccount();
    }

    /** A string member, or fallback when it is missing or null. */
    private static String string(JsonObject object, String key, String fallback) {
        JsonElement value = object.get(key);
        return value == null || value.isJsonNull() ? fallback : value.getAsString();
    }

    // ---- login ----------------------------------------------------------------------------

    public void login() {
        if (account.url.isBlank()) {
            status = "Enter the cloud server's address first";
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        var user = mc.getUser();
        status = "Logging in...";
        worker.execute(() -> {
            try {
                JsonObject challenge = postJson("/api/auth/challenge", new JsonObject(), false);
                String serverId = challenge.get("serverId").getAsString();
                if (!Boolean.getBoolean("slopmatica.dev.skipJoin")) {
                    // Tell Mojang this session is joining "serverId"; the cloud server checks with Mojang.
                    mc.services().sessionService().joinServer(user.getProfileId(), user.getAccessToken(), serverId);
                }
                JsonObject body = new JsonObject();
                body.addProperty("username", user.getName());
                body.addProperty("serverId", serverId);
                JsonObject result = postJson("/api/auth/verify", body, false);
                account.token = result.get("token").getAsString();
                account.uuid = result.get("uuid").getAsString();
                account.name = result.get("name").getAsString();
                readUsage(result);
                saveAccount();
                status = "Logged in as " + account.name;
                SettingsProfiles.INSTANCE.onLogin();
                syncNow();
            } catch (Exception e) {
                status = "Login failed: " + message(e);
                LOGGER.warn("Cloud login failed", e);
            }
        });
    }

    public void logout() {
        account.token = null;
        account.uuid = null;
        account.name = null;
        saveAccount();
        usedBytes = quotaBytes = -1;
        status = "Logged out";
    }

    /** Opens the website in the browser, already logged in (a one-time link). */
    public void openWebsite() {
        openWebsite("/");
    }

    /**
     * Opens a page of the website, already logged in. {@code /account} is where a website
     * password is set, so the password is typed on the site and never in the game.
     */
    public void openWebsite(String page) {
        if (!loggedIn()) {
            status = "Log in first";
            return;
        }
        worker.execute(() -> {
            try {
                JsonObject body = new JsonObject();
                body.addProperty("next", page);
                String url = postJson("/api/weblogin", body, true).get("url").getAsString();
                Minecraft.getInstance().execute(() -> Blaze3D.openUri(URI.create(url)));
            } catch (Exception e) {
                status = "Could not open the website: " + message(e);
            }
        });
    }

    /** Copies a schematic into the cloud folder (the next sync uploads it) and syncs. */
    public void upload(Path file) {
        if (!loggedIn()) {
            SlopmaticaActions.actionBar(Component.literal("Log in to the cloud first (menu → Cloud)").withColor(SlopmaticaActions.ERROR));
            return;
        }
        Set<String> mods = ModCheck.namespaces(file);
        if (!mods.isEmpty()) {
            SlopmaticaActions.actionBar(Component.literal("Schematics with modded blocks stay on this computer (uses " + String.join(", ", mods) + ")")
                .withColor(SlopmaticaActions.ERROR));
            return;
        }
        worker.execute(() -> {
            try {
                Path dir = cloudDir();
                Path abs = file.toAbsolutePath().normalize();
                if (!abs.startsWith(dir.toAbsolutePath().normalize())) {
                    Files.createDirectories(dir);
                    Path target = dir.resolve(file.getFileName().toString());
                    for (int i = 2; Files.exists(target) && !sameContent(target, file); i++) {
                        target = dir.resolve(SchematicFormats.baseName(file) + " (" + i + ")" + SchematicFormats.of(file).extension);
                    }
                    Files.copy(file, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
                }
                notify("Uploading " + file.getFileName() + "...");
            } catch (IOException e) {
                status = "Upload failed: " + message(e);
                return;
            }
            syncNow();
        });
    }

    // ---- sync -----------------------------------------------------------------------------

    /** Client tick: autosync every minute while logged in. */
    public void tick() {
        if (loggedIn() && account.autosync && Util.getMillis() - lastAutosync > AUTOSYNC_INTERVAL_MS) {
            lastAutosync = Util.getMillis();
            syncNow();
        }
    }

    public void syncNow() {
        if (!loggedIn() || !syncing.compareAndSet(false, true)) {
            return;
        }
        worker.execute(() -> {
            try {
                sync();
            } catch (Exception e) {
                status = "Sync failed: " + message(e);
                LOGGER.warn("Cloud sync failed", e);
            } finally {
                syncing.set(false);
            }
        });
    }

    private void sync() throws Exception {
        Path dir = cloudDir();
        if (!Files.isDirectory(dir)) {
            Files.createDirectories(dir);
        }
        dir = dir.toRealPath(); // Followed if it's a link: walking the link itself finds nothing, as if all was deleted.
        syncFolder(dir);
    }

    private void syncFolder(Path dir) throws Exception {
        SyncState state = SyncState.load(account);

        JsonObject listing = getJson("/api/files");
        readUsage(listing);
        Map<String, String> remote = new HashMap<>();
        Map<String, Source> sourcesNow = new HashMap<>();
        Map<String, String> listingsNow = new HashMap<>();
        for (JsonElement e : listing.getAsJsonArray("files")) {
            JsonObject f = e.getAsJsonObject();
            remote.put(f.get("path").getAsString(), f.get("sha256").getAsString());
            if (f.has("listing") && f.get("listing").isJsonObject()) {
                JsonObject l = f.getAsJsonObject("listing");
                listingsNow.put(f.get("path").getAsString(), l.has("hidden") && l.get("hidden").getAsBoolean() ? "hidden" : string(l, "visibility", "public"));
            }
            if (f.has("source") && f.get("source").isJsonObject()) {
                JsonObject src = f.getAsJsonObject("source");
                sourcesNow.put(f.get("path").getAsString(), new Source(
                    string(src, "author", "?"), string(src, "title", ""), string(src, "postId", "")));
            }
        }
        sources = sourcesNow;
        listings = listingsNow;
        state.sources = new HashMap<>(sourcesNow);
        Map<String, String> local = scanLocal(dir, state);

        Set<String> paths = new HashSet<>(remote.keySet());
        paths.addAll(local.keySet());
        int up = 0, down = 0, removed = 0, keptModded = 0;
        boolean quotaHit = false;
        Path root = dir.toAbsolutePath().normalize();
        // Gone from here, but in the last sync and still in the cloud: deleted here. A lot at once is more likely a folder
        // that was moved, emptied by something else or on a drive that isn't there: put those back instead.
        long deleted = remote.entrySet().stream().filter(e -> !local.containsKey(e.getKey()) && e.getValue().equals(state.synced.get(e.getKey()))).count();
        boolean restore = deleted >= MANY_DELETED && deleted * 2 > state.synced.size();
        // Removals first: a file renamed only by its capitals is a removal and a new file, and on Windows and macOS the same one.
        List<String> order = new java.util.ArrayList<>(paths);
        order.sort(java.util.Comparator.comparing((String p) -> local.containsKey(p) && remote.containsKey(p)
            || !java.util.Objects.equals(local.getOrDefault(p, remote.get(p)), state.synced.get(p))).thenComparing(p -> p));
        int failed = 0;
        String problem = "";
        try {
            for (String path : order) {
                try {
                    if (!root.resolve(path).normalize().startsWith(root)) {
                        LOGGER.warn("Ignoring cloud path outside the cloud folder: {}", path);
                        continue;
                    }
                    String l = local.get(path), r = remote.get(path), base = state.synced.get(path);
                    if (l != null && l.equals(r)) {
                        state.synced.put(path, l);
                    } else if (l != null && r != null) {
                        if (l.equals(base)) {
                            download(dir, path, r);
                            state.synced.put(path, r);
                            down++;
                        } else if (r.equals(base)) {
                            if (!ModCheck.namespaces(dir.resolve(path)).isEmpty()) {
                                keptModded++;
                            } else if (quotaHit || !upload(dir, path, l)) {
                                quotaHit = true;
                            } else {
                                state.synced.put(path, l);
                                up++;
                            }
                        } else {
                            // Both changed: keep the cloud's, save ours beside it (it uploads next sync).
                            Path ours = dir.resolve(path);
                            String conflict = SchematicFormats.baseName(ours) + " (conflict " + LocalDateTime.now().format(STAMP) + ")" + SchematicFormats.of(ours).extension;
                            Files.move(ours, ours.resolveSibling(conflict));
                            download(dir, path, r);
                            state.synced.put(path, r);
                            down++;
                        }
                    } else if (l != null) {
                        if (l.equals(base)) {
                            // Synced before, gone from the cloud now: deleted there (website or another instance).
                            trash(dir, path);
                            state.synced.remove(path);
                            removed++;
                        } else if (!ModCheck.namespaces(dir.resolve(path)).isEmpty()) {
                            // Modded schematics never go to the cloud (they'd be broken for everyone without the mod).
                            keptModded++;
                        } else if (quotaHit || !upload(dir, path, l)) {
                            quotaHit = true;
                        } else {
                            state.synced.put(path, l);
                            up++;
                        }
                    } else if (Files.exists(dir.resolve(path)) && remote.keySet().stream().anyMatch(o -> !o.equals(path) && o.equalsIgnoreCase(path))) {
                        // Two cloud files whose names differ only in capitals, on a disk that can hold just one of them.
                        LOGGER.warn("{} can't be kept here beside another file of that name", path);
                    } else if (r.equals(base) && !restore) {
                        // Synced before, deleted here: delete in the cloud too.
                        request("DELETE", "/api/files/" + encodePath(path), HttpRequest.BodyPublishers.noBody(), Map.of(), true);
                        state.synced.remove(path);
                        removed++;
                    } else {
                        download(dir, path, r);
                        state.synced.put(path, r);
                        down++;
                    }
                } catch (IOException | RuntimeException e) {
                    if (!loggedIn()) {
                        throw e; // The login was refused: so will the rest be.
                    }
                    // One bad file (locked, a name this disk doesn't allow, refused by the server) doesn't stop the others.
                    LOGGER.warn("Could not sync {}", path, e);
                    failed++;
                    problem = path + ": " + message(e);
                    if (e instanceof java.net.ConnectException || e instanceof java.net.http.HttpTimeoutException) {
                        throw e; // No connection: no use trying them all.
                    }
                }
            }
        } finally {
            state.save(); // What did get through counts, whatever happened after.
        }
        // Icons the website is missing: upload them once they have been rendered here.
        for (JsonElement e : listing.getAsJsonArray("files")) {
            JsonObject f = e.getAsJsonObject();
            Path file = dir.resolve(f.get("path").getAsString());
            if (!f.get("hasThumbnail").getAsBoolean() && Files.isRegularFile(file)) {
                var png = SchematicThumbnails.INSTANCE.cachedPng(file);
                if (png.isPresent()) {
                    request("PUT", "/api/thumbnails/" + encodePath(f.get("path").getAsString()), HttpRequest.BodyPublishers.ofFile(png.get()),
                        Map.of("Content-Type", "image/png"), false);
                } else {
                    Minecraft.getInstance().execute(() -> SchematicThumbnails.INSTANCE.get(file));
                }
            }
        }
        if (up + down + removed > 0) {
            JsonObject me = getJson("/api/me");
            readUsage(me);
            notify(String.format(Locale.ROOT, "Cloud: %d uploaded, %d downloaded, %d removed", up, down, removed));
            CloudPresence.INSTANCE.refresh();
        }
        status = quotaHit ? "Cloud storage is full: some files were not uploaded" : "Synced " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm"));
        if (failed > 0) {
            status = "Synced, except " + failed + " file" + (failed == 1 ? "" : "s") + " (" + problem + ")";
        }
        if (restore) {
            status += " (" + deleted + " files missing here were put back; delete them on the website if you meant to)";
        }
        if (keptModded > 0) {
            status += " (" + keptModded + " modded file" + (keptModded == 1 ? "" : "s") + " kept on this computer)";
        }
    }

    /** Uploads one file and its icon; false if the account's storage is full. */
    private boolean upload(Path dir, String path, String sha) throws Exception {
        Path file = dir.resolve(path);
        HttpResponse<String> response = request("PUT", "/api/files/" + encodePath(path), HttpRequest.BodyPublishers.ofFile(file),
            Map.of("X-Sha256", sha, "Content-Type", "application/octet-stream"), false);
        if (response.statusCode() == 413) {
            return false;
        }
        check(response);
        SchematicThumbnails.INSTANCE.cachedPng(file).ifPresent(png -> {
            try {
                request("PUT", "/api/thumbnails/" + encodePath(path), HttpRequest.BodyPublishers.ofFile(png), Map.of("Content-Type", "image/png"), true);
            } catch (Exception e) {
                LOGGER.debug("Icon upload failed for {}", path, e);
            }
        });
        return true;
    }

    private void download(Path dir, String path, String sha) throws Exception {
        HttpRequest request = authorized(HttpRequest.newBuilder(uri("/api/files/" + encodePath(path)))).GET().build();
        HttpResponse<InputStream> response = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
        if (response.statusCode() != 200) {
            response.body().close();
            throw new IOException("download of " + path + " failed: HTTP " + response.statusCode());
        }
        Path target = dir.resolve(path);
        Files.createDirectories(target.getParent());
        Path tmp = target.resolveSibling(target.getFileName() + ".download");
        try (InputStream in = response.body()) {
            Files.copy(in, tmp, StandardCopyOption.REPLACE_EXISTING);
        }
        if (!sha.equals(sha256(tmp))) {
            Files.deleteIfExists(tmp);
            throw new IOException("download of " + path + " was corrupted");
        }
        Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
    }

    private static void trash(Path dir, String path) throws IOException {
        Path file = dir.resolve(path);
        Path trash = SlopmaticaActions.schematicsDir().resolve(".cloud-trash").resolve(path);
        Files.createDirectories(trash.getParent());
        Files.move(file, trash, StandardCopyOption.REPLACE_EXISTING);
    }

    /** sha256 of every schematic in the cloud folder, reusing hashes of files that haven't changed. */
    private static Map<String, String> scanLocal(Path dir, SyncState state) throws IOException {
        Map<String, String> out = new HashMap<>();
        Map<String, SyncState.Hash> hashes = new HashMap<>();
        try (Stream<Path> files = Files.walk(dir, 8)) {
            for (Path p : (Iterable<Path>) files::iterator) {
                if (!SchematicFormats.isSchematic(p)) {
                    continue;
                }
                String rel = dir.relativize(p).toString().replace('\\', '/');
                long size = Files.size(p), mtime = Files.getLastModifiedTime(p).toMillis();
                SyncState.Hash known = state.hashes.get(rel);
                String sha = known != null && known.size == size && known.mtime == mtime ? known.sha : sha256(p);
                hashes.put(rel, new SyncState.Hash(size, mtime, sha));
                out.put(rel, sha);
            }
        } catch (java.io.UncheckedIOException e) {
            // An unreadable folder: fail this sync rather than take its files for deleted.
            throw e.getCause();
        }
        state.hashes = hashes;
        return out;
    }

    // ---- HTTP -----------------------------------------------------------------------------

    /** A GET returning raw bytes (thumbnails, files); IOException with the server's message if it fails. */
    byte[] requestBytes(String path) throws Exception {
        HttpRequest.Builder builder = authorized(HttpRequest.newBuilder(uri(path))).timeout(Duration.ofMinutes(2)).GET();
        HttpResponse<byte[]> response = http.send(builder.build(), HttpResponse.BodyHandlers.ofByteArray());
        if (response.statusCode() / 100 != 2) {
            throw new IOException("HTTP " + response.statusCode());
        }
        return response.body();
    }

    JsonObject getJson(String path) throws Exception {
        return parse(check(request("GET", path, HttpRequest.BodyPublishers.noBody(), Map.of(), true)));
    }

    JsonObject postJson(String path, JsonObject body, boolean auth) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(30))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body.toString()));
        if (auth) {
            authorized(builder);
        }
        return parse(check(http.send(builder.build(), HttpResponse.BodyHandlers.ofString())));
    }

    HttpResponse<String> request(String method, String path, HttpRequest.BodyPublisher body, Map<String, String> headers, boolean checked) throws Exception {
        HttpRequest.Builder builder = authorized(HttpRequest.newBuilder(uri(path))).timeout(Duration.ofMinutes(5)).method(method, body);
        headers.forEach(builder::header);
        HttpResponse<String> response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        return checked ? check(response) : response;
    }

    /** As {@link #request}, checked, but without the login: the server can't tell who sent it. */
    HttpResponse<String> requestAnonymously(String method, String path, HttpRequest.BodyPublisher body, Map<String, String> headers) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofMinutes(5)).method(method, body);
        headers.forEach(builder::header);
        return check(http.send(builder.build(), HttpResponse.BodyHandlers.ofString()));
    }

    private HttpRequest.Builder authorized(HttpRequest.Builder builder) {
        String token = account.token;
        return token == null ? builder : builder.header("Authorization", "Bearer " + token);
    }

    private HttpResponse<String> check(HttpResponse<String> response) throws IOException {
        int code = response.statusCode();
        if (code == 401 && account.token != null) {
            logout();
            throw new IOException("the cloud server no longer accepts this login; log in again");
        }
        if (code / 100 != 2) {
            String error = "HTTP " + code;
            try {
                JsonObject json = JsonParser.parseString(response.body()).getAsJsonObject();
                error = json.get("error").getAsString();
                if (code == 403 && json.has("code") && "not_whitelisted".equals(json.get("code").getAsString())) {
                    // The cloud is for Fruitbowl members; the server says where to apply.
                    applyUrl = json.has("apply") && !json.get("apply").isJsonNull() ? json.get("apply").getAsString() : account.url + "/apply";
                    error = "Cloud access is for Fruitbowl members: apply in the Cloud menu";
                }
            } catch (RuntimeException ignored) {
                // Not our JSON error shape.
            }
            throw new IOException(error);
        }
        applyUrl = null;
        return response;
    }

    private static JsonObject parse(HttpResponse<String> response) {
        return response.body().isBlank() ? new JsonObject() : JsonParser.parseString(response.body()).getAsJsonObject();
    }

    private URI uri(String path) {
        return URI.create(account.url + path);
    }

    private void readUsage(JsonObject o) {
        if (o.has("usedBytes")) {
            usedBytes = o.get("usedBytes").getAsLong();
        }
        if (o.has("quotaBytes")) {
            quotaBytes = o.get("quotaBytes").isJsonNull() ? -1 : o.get("quotaBytes").getAsLong();
        }
    }

    private static String encodePath(String path) {
        StringBuilder out = new StringBuilder();
        for (String segment : path.split("/")) {
            if (!out.isEmpty()) {
                out.append('/');
            }
            out.append(URLEncoder.encode(segment, StandardCharsets.UTF_8).replace("+", "%20"));
        }
        return out.toString();
    }

    // ---- helpers ----------------------------------------------------------------------------

    private static String sha256(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[64 * 1024];
            for (int n; (n = in.read(buffer)) > 0; ) {
                digest.update(buffer, 0, n);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean sameContent(Path a, Path b) throws IOException {
        return Files.size(a) == Files.size(b) && sha256(a).equals(sha256(b));
    }


    private static String message(Exception e) {
        String m = e.getMessage();
        return m == null || m.isBlank() ? e.getClass().getSimpleName() : m;
    }

    private static void notify(String message) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.player != null) {
                SlopmaticaActions.actionBar(Component.literal(message).withColor(SlopmaticaActions.ACCENT));
            }
        });
    }

    private static Path accountFile() {
        return FabricLoader.getInstance().getConfigDir().resolve("slopmatica-cloud.json");
    }

    private static Account loadAccount() {
        try {
            Account a = GSON.fromJson(Files.readString(accountFile()), Account.class);
            if (a != null) {
                if (a.url == null || a.url.isBlank()) {
                    a.url = DEFAULT_URL;
                }
                return a;
            }
        } catch (IOException | RuntimeException ignored) {
            // First run, or unreadable: start logged out.
        }
        return new Account();
    }

    private void saveAccount() {
        try {
            Files.createDirectories(accountFile().getParent());
            Files.writeString(accountFile(), GSON.toJson(account));
        } catch (IOException e) {
            LOGGER.error("Could not save cloud settings", e);
        }
    }

    /** What the last sync saw, per account: synced content per path, plus a hash cache. */
    private static final class SyncState {
        Map<String, String> synced = new HashMap<>();
        Map<String, Hash> hashes = new HashMap<>();
        /** Where board-sourced files came from, as of the last sync. */
        Map<String, Source> sources = new HashMap<>();
        transient Path file;

        record Hash(long size, long mtime, String sha) {
        }

        /** Per server too: another one's files aren't this one's deleted ones. */
        static SyncState load(Account account) {
            Path folder = Minecraft.getInstance().gameDirectory.toPath().resolve("slopmatica");
            Path file = folder.resolve("cloud-state-" + account.uuid + "-" + Integer.toHexString(account.url.toLowerCase(Locale.ROOT).hashCode()) + ".json");
            Path old = folder.resolve("cloud-state-" + account.uuid + ".json"); // Up to 0.65.
            if (!Files.exists(file) && Files.exists(old)) {
                try {
                    Files.move(old, file);
                } catch (IOException e) {
                    file = old;
                }
            }
            SyncState state = null;
            try {
                state = GSON.fromJson(Files.readString(file), SyncState.class);
            } catch (IOException | RuntimeException ignored) {
                // Never synced with this account here.
            }
            if (state == null) {
                state = new SyncState();
            }
            if (state.synced == null) {
                state.synced = new HashMap<>();
            }
            if (state.hashes == null) {
                state.hashes = new HashMap<>();
            }
            if (state.sources == null) {
                state.sources = new HashMap<>();
            }
            state.file = file;
            return state;
        }

        void save() throws IOException {
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, GSON.toJson(this));
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
