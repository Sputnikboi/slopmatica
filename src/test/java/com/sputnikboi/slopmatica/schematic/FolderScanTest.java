package com.sputnikboi.slopmatica.schematic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FolderScanTest {
    private static boolean schematic(Path p) {
        return p.getFileName().toString().endsWith(".litematic");
    }

    private static List<String> names(FolderScan.Result r, Path root) {
        return r.paths().stream().map(p -> root.relativize(p).toString().replace('\\', '/')).sorted().toList();
    }

    @Test
    void anUnreadableFolderIsSkippedNotFatal(@TempDir Path root) throws Exception {
        assumeTrue(root.getFileSystem().supportedFileAttributeViews().contains("posix"));
        Files.writeString(root.resolve("house.litematic"), "x");
        Path ok = Files.createDirectory(root.resolve("ok"));
        Files.writeString(ok.resolve("tower.litematic"), "x");
        Path locked = Files.createDirectory(root.resolve("locked"));
        Files.writeString(locked.resolve("secret.litematic"), "x");
        Files.createSymbolicLink(root.resolve("gone"), root.resolve("nowhere"));
        Files.setPosixFilePermissions(locked, PosixFilePermissions.fromString("---------"));
        try {
            assumeTrue(!Files.isReadable(locked), "running as root: permissions aren't enforced");
            // What the browser's search did before: one unreadable folder threw away everything.
            assertThrows(UncheckedIOException.class, () -> {
                try (Stream<Path> s = Files.walk(root, 8)) {
                    s.forEach(p -> { });
                }
            });
            FolderScan.Result r = FolderScan.walk(root, 8, FolderScanTest::schematic);
            assertEquals(List.of("house.litematic", "ok/tower.litematic"), names(r, root));
            assertNotNull(r.problem());
            assertTrue(r.problem().contains("locked"), r.problem());

            FolderScan.Result top = FolderScan.list(root, p -> true);
            assertEquals(List.of("gone", "house.litematic", "locked", "ok"), names(top, root), "the folder itself is still listed");
        } finally {
            Files.setPosixFilePermissions(locked, PosixFilePermissions.fromString("rwx------"));
        }
    }

    @Test
    void aMissingFolderReportsWhy(@TempDir Path root) {
        FolderScan.Result r = FolderScan.list(root.resolve("absent"), p -> true);
        assertTrue(r.paths().isEmpty());
        assertNotNull(r.problem());
        assertTrue(r.problem().contains("not found"), r.problem());
    }

    @Test
    void aHealthyFolderHasNoProblem(@TempDir Path root) throws Exception {
        Files.writeString(root.resolve("a.litematic"), "x");
        Files.createDirectory(root.resolve("sub"));
        FolderScan.Result r = FolderScan.list(root, p -> true);
        assertEquals(List.of("a.litematic", "sub"), names(r, root));
        assertNull(r.problem());
    }
}
