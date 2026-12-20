package com.sputnikboi.slopmatica.cloud;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sputnikboi.slopmatica.SlopmaticaActions;
import com.sputnikboi.slopmatica.config.SlopmaticaConfig;
import com.sputnikboi.slopmatica.pack.PackFiles;
import com.sputnikboi.slopmatica.schematic.FolderScan;
import com.sputnikboi.slopmatica.update.Updates;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The Fruitbowl resource pack, for Fruitbowl members (accounts on the Slopmatica Cloud's whitelist):
 * download it into the resourcepacks folder, switch it on, and optionally keep it up to date.
 *
 * <p>The pack comes from the Fruitbowl website ({@code /api/pack/info}, then its download) and is
 * checked against the sha1 the site publishes. Each version is its own zip, named as the website names
 * it, so an update never overwrites a zip the game has open (Windows locks it): the new one is switched
 * in where the old one was in the pack list, and old versions are deleted once nothing uses them.
 *
 * <p>Switching packs reloads the game's resources. On the title screen that happens at once; in a world,
 * an automatic update waits until the player leaves it (or presses Apply in the pack screen).
 */
public final class FruitbowlPack {
    public static final FruitbowlPack INSTANCE = new FruitbowlPack();

    private static final Logger LOGGER = LoggerFactory.getLogger("Slopmatica/fruitbowl-pack");
    private static final long RECHECK_MS = 30 * 60_000;

    /** The newest pack the site offers. */
    public record Info(String version, String sha1, long size, int models, String download, String page) {
    }

    public enum Access { UNKNOWN, LOGGED_OUT, MEMBER, NOT_MEMBER }

    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(8))
        .followRedirects(HttpClient.Redirect.NORMAL).build();
    private volatile Access access = Access.UNKNOWN;
    private volatile @Nullable Info latest;
    private volatile @Nullable String error;
    private volatile boolean checking;
    /** Downloading: bytes so far, and how many there are (or -1). */
    private volatile long got = -1, total = -1;
    /** A downloaded version waiting to be switched to (an automatic update that arrived in a world). */
    private volatile @Nullable String waiting;
    /** The version a chat note was last shown for, so it isn't repeated every check. */
    private @Nullable String announced;
    /**
     * Chat lines waiting for a world with resources loaded. Chat turns text into words when a line is added, so a
     * line added during a resource reload (the first check runs while the game is still loading, and switching packs
     * reloads) would show its raw translation key.
     */
    private final java.util.List<Component> notes = new java.util.ArrayList<>();
    private long lastCheck = Long.MIN_VALUE / 2;
    /** Dev harness only: act as a member without a cloud login (the dev client can't log in). */
    private volatile boolean devMember;
    private @Nullable String accountChecked;

    private FruitbowlPack() {
    }

    /** Whether this account may have the pack: logged out until there is a cloud login, then what the server said. */
    public Access access() {
        if (devMember) {
            return Access.MEMBER;
        }
        return CloudSync.INSTANCE.loggedIn() ? access : Access.LOGGED_OUT;
    }

    /** Shown in the menu: a cloud account that isn't known to be outside Fruitbowl. */
    public boolean offered() {
        return devMember || CloudSync.INSTANCE.loggedIn() && access != Access.NOT_MEMBER;
    }

    public @Nullable Info latest() {
        return latest;
    }

    public @Nullable String error() {
        return error;
    }

    public boolean checking() {
        return checking;
    }

    public boolean downloading() {
        return got >= 0;
    }

    /** 0..1 while downloading with a known size, else -1. */
    public double progress() {
        long g = got, t = total;
        return g >= 0 && t > 0 ? Math.min(1, (double) g / t) : -1;
    }

    public @Nullable String waiting() {
        return waiting;
    }

    // ---- what is on disk and switched on ----------------------------------------------------

    private static Path folder() {
        return Minecraft.getInstance().getResourcePackDirectory();
    }

    /** Every Fruitbowl pack version in the resourcepacks folder. */
    public static List<String> installedVersions() {
        List<String> out = new ArrayList<>();
        for (Path p : FolderScan.list(folder(), Files::isRegularFile).paths()) {
            String v = PackFiles.versionOf(p.getFileName().toString());
            if (v != null) {
                out.add(v);
            }
        }
        return out;
    }

    /** The newest version on disk, or null. */
    public static @Nullable String installed() {
        return PackFiles.newest(installedVersions());
    }

    /** The Fruitbowl version that is switched on, or null. */
    public static @Nullable String enabled() {
        for (String id : Minecraft.getInstance().options.resourcePacks) {
            String v = PackFiles.versionOfId(id);
            if (v != null) {
                return v;
            }
        }
        return null;
    }

    /** A newer version than the newest on disk is out. */
    public boolean updateAvailable() {
        Info info = latest;
        String have = installed();
        return info != null && (have == null || PackFiles.newer(info.version(), have));
    }

    // ---- checking ----------------------------------------------------------------------------

    /** Client tick: a check now and then, and a waiting update applied once the player is out of a world. */
    private void say(Component line) {
        notes.add(line);
    }

    private void flushNotes(Minecraft mc) {
        if (!notes.isEmpty() && mc.level != null && mc.gui.overlay() == null) {
            notes.forEach(SlopmaticaActions::chat);
            notes.clear();
        }
    }

    public void tick(Minecraft mc) {
        flushNotes(mc);
        if (devMember) {
            applyWaiting(mc);
            return;
        }
        if (!CloudSync.INSTANCE.loggedIn()) {
            access = Access.LOGGED_OUT;
            accountChecked = null;
            return;
        }
        String account = CloudSync.INSTANCE.account().url + "|" + CloudSync.INSTANCE.account().token;
        if (!account.equals(accountChecked) || Util.getMillis() - lastCheck > RECHECK_MS) {
            accountChecked = account;
            check(null);
        }
        applyWaiting(mc);
    }

    private void applyWaiting(Minecraft mc) {
        String w = waiting;
        if (w != null && mc.level == null && mc.getConnection() == null && mc.gui.overlay() == null) {
            waiting = null;
            apply(w, false);
        }
    }

    /** Dev harness: treat this client as a Fruitbowl member and check now. */
    public void devMember() {
        devMember = true;
        check(null);
    }

    /** Asks whether this account is a member and what the newest pack is; {@code done} runs on the game thread after. */
    public void check(@Nullable Runnable done) {
        if (checking) {
            return;
        }
        checking = true;
        lastCheck = Util.getMillis();
        Util.ioPool().execute(() -> {
            try {
                if (devMember) {
                    access = Access.MEMBER;
                } else if (!CloudSync.INSTANCE.loggedIn()) {
                    access = Access.LOGGED_OUT;
                } else {
                    JsonObject me = CloudSync.INSTANCE.getJson("/api/me");
                    access = me.has("whitelisted") && me.get("whitelisted").getAsBoolean() ? Access.MEMBER : Access.NOT_MEMBER;
                }
                if (access == Access.MEMBER) {
                    latest = fetchInfo();
                    error = null;
                }
            } catch (Exception e) {
                LOGGER.debug("Fruitbowl pack check failed", e);
                error = "Couldn't reach " + site() + " (" + e.getClass().getSimpleName() + ")";
            } finally {
                checking = false;
            }
            Minecraft.getInstance().execute(() -> {
                afterCheck();
                if (done != null) {
                    done.run();
                }
            });
        });
    }

    private void afterCheck() {
        cleanUp();
        Info info = latest;
        if (access != Access.MEMBER || info == null || installed() == null || !updateAvailable() || downloading()) {
            return;
        }
        if (SlopmaticaConfig.get().fruitbowlPackAutoUpdate) {
            download(info, false);
        } else if (!info.version().equals(announced)) {
            announced = info.version();
            say(SlopmaticaActions.prefix().append(Component.translatable("slopmatica.fruitbowl_pack.update_note", info.version())));
        }
    }

    private Info fetchInfo() throws Exception {
        HttpResponse<String> r = http.send(request(site() + "/api/pack/info").timeout(Duration.ofSeconds(10)).GET().build(),
            HttpResponse.BodyHandlers.ofString());
        if (r.statusCode() != 200) {
            throw new IOException("HTTP " + r.statusCode());
        }
        JsonObject o = JsonParser.parseString(r.body()).getAsJsonObject();
        return new Info(o.get("version").getAsString(), o.get("sha1").getAsString(),
            o.has("size") && !o.get("size").isJsonNull() ? o.get("size").getAsLong() : -1,
            o.has("models") ? o.get("models").getAsInt() : 0,
            absolute(o.get("download").getAsString()), absolute(o.has("page") ? o.get("page").getAsString() : "/pack"));
    }

    // ---- downloading and switching ---------------------------------------------------------

    /**
     * Downloads a version (unless it is already on disk) and switches to it. {@code asked}: the player
     * pressed the button, so it is switched on even if no Fruitbowl pack was on, and applied at once even
     * in a world. Otherwise (auto-update) only a pack that was on is replaced, and in a world it waits.
     */
    public void download(Info info, boolean asked) {
        if (downloading()) {
            return;
        }
        Path target = folder().resolve(PackFiles.fileName(info.version()));
        if (Files.isRegularFile(target)) {
            finished(info.version(), asked);
            return;
        }
        got = 0;
        total = info.size();
        error = null;
        Util.ioPool().execute(() -> {
            Path part = target.resolveSibling(target.getFileName() + ".part");
            try {
                Files.createDirectories(target.getParent());
                HttpResponse<InputStream> r = http.send(request(info.download()).timeout(Duration.ofMinutes(5)).GET().build(),
                    HttpResponse.BodyHandlers.ofInputStream());
                if (r.statusCode() != 200) {
                    throw new IOException("HTTP " + r.statusCode());
                }
                r.headers().firstValueAsLong("content-length").ifPresent(n -> total = n);
                MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
                try (InputStream in = r.body(); OutputStream out = Files.newOutputStream(part)) {
                    byte[] buffer = new byte[64 * 1024];
                    for (int n; (n = in.read(buffer)) > 0; ) {
                        out.write(buffer, 0, n);
                        sha1.update(buffer, 0, n);
                        got += n;
                    }
                }
                if (!HexFormat.of().formatHex(sha1.digest()).equalsIgnoreCase(info.sha1())) {
                    throw new IOException("the download was corrupted (sha1 mismatch)");
                }
                Files.move(part, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                Minecraft.getInstance().execute(() -> {
                    got = -1;
                    finished(info.version(), asked);
                });
            } catch (Exception e) {
                LOGGER.warn("Fruitbowl pack download failed", e);
                try {
                    Files.deleteIfExists(part);
                } catch (IOException ignored) {
                    // Left for the next attempt to overwrite.
                }
                Minecraft.getInstance().execute(() -> {
                    got = -1;
                    error = "Download failed: " + e.getMessage();
                    say(Component.literal("[Slopmatica] Fruitbowl pack " + info.version() + ": " + error).withColor(SlopmaticaActions.ERROR));
                });
            }
        });
    }

    private void finished(String version, boolean asked) {
        Minecraft mc = Minecraft.getInstance();
        if (asked || mc.level == null) {
            apply(version, asked);
        } else if (enabled() != null) {
            waiting = version;
            say(SlopmaticaActions.prefix().append(Component.translatable("slopmatica.fruitbowl_pack.waiting", version)));
        }
    }

    /** Switches the pack list to this version (in the old one's place) and reloads if anything changed. */
    public void apply(String version, boolean addIfNone) {
        Minecraft mc = Minecraft.getInstance();
        if (version.equals(waiting)) {
            waiting = null;
        }
        PackRepository repo = mc.getResourcePackRepository();
        repo.reload(); // Find the new zip.
        String id = PackFiles.packId(version);
        if (!repo.isAvailable(id)) {
            error = "Minecraft didn't accept " + PackFiles.fileName(version);
            return;
        }
        List<String> selected = PackFiles.withPack(new ArrayList<>(repo.getSelectedIds()), id, addIfNone);
        if (selected.equals(new ArrayList<>(repo.getSelectedIds()))) {
            return;
        }
        repo.setSelected(selected);
        mc.options.updateResourcePacks(repo); // Saves the list and reloads resources.
        say(SlopmaticaActions.prefix().append(Component.translatable("slopmatica.fruitbowl_pack.switched", version)));
    }

    /** Deletes Fruitbowl zips older than the newest that aren't switched on (a locked one is retried next time). */
    private static void cleanUp() {
        List<String> versions = installedVersions();
        String newest = PackFiles.newest(versions);
        String on = enabled();
        for (String v : versions) {
            if (!v.equals(newest) && !v.equals(on)) {
                try {
                    Files.deleteIfExists(folder().resolve(PackFiles.fileName(v)));
                } catch (IOException | RuntimeException e) {
                    LOGGER.debug("Old Fruitbowl pack {} not removed yet: {}", v, e.toString());
                }
            }
        }
    }

    // ---- helpers ---------------------------------------------------------------------------

    public static String site() {
        String s = SlopmaticaConfig.get().fruitbowlPackSite;
        s = s == null || s.isBlank() ? "https://fruitbowl.gay" : s.trim();
        return s.endsWith("/") ? s.substring(0, s.length() - 1) : s;
    }

    private static String absolute(String url) {
        return url.startsWith("http://") || url.startsWith("https://") ? url : site() + (url.startsWith("/") ? url : "/" + url);
    }

    private static HttpRequest.Builder request(String url) {
        return HttpRequest.newBuilder(URI.create(url)).header("User-Agent", "Slopmatica/" + Updates.modVersion());
    }
}
