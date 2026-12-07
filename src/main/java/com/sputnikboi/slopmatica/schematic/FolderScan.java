package com.sputnikboi.slopmatica.schematic;

import java.io.IOException;
import java.nio.file.FileVisitOption;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Lists folders without letting one bad entry spoil the rest. {@link Files#walk} and
 * {@link Files#list} throw (unchecked, mid-stream) on the first folder or file they can't
 * read, such as one locked by antivirus, a cloud-sync placeholder or a broken link, which
 * left the browser empty. Here unreadable entries are skipped, and the first problem is kept
 * so it can be shown and logged.
 */
public final class FolderScan {
    private static final Logger LOGGER = LoggerFactory.getLogger("Slopmatica");

    /** Paths found, and the first thing that couldn't be read (null if everything could). */
    public record Result(List<Path> paths, @Nullable String problem) {
    }

    private FolderScan() {
    }

    /** Files and folders directly in {@code dir} that pass {@code keep}. */
    public static Result list(Path dir, Predicate<Path> keep) {
        return walk(dir, 1, keep);
    }

    /** Everything under {@code root} (not root itself) up to {@code depth} levels down that passes {@code keep}. */
    public static Result walk(Path root, int depth, Predicate<Path> keep) {
        List<Path> out = new ArrayList<>();
        String[] problem = {null};
        try {
            Files.walkFileTree(root, EnumSet.of(FileVisitOption.FOLLOW_LINKS), depth, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                    if (!dir.equals(root)) {
                        add(dir);
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                    add(file);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException e) {
                    if (file.equals(root)) {
                        note(problem, file, e);
                        return FileVisitResult.TERMINATE;
                    }
                    if (problem[0] == null) {
                        note(problem, file, e);
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path dir, @Nullable IOException e) {
                    if (e != null && problem[0] == null) {
                        note(problem, dir, e);
                    }
                    return FileVisitResult.CONTINUE;
                }

                private void add(Path p) {
                    try {
                        if (keep.test(p)) {
                            out.add(p);
                        }
                    } catch (RuntimeException e) {
                        if (problem[0] == null) {
                            note(problem, p, e);
                        }
                    }
                }
            });
        } catch (IOException | RuntimeException e) {
            if (problem[0] == null) {
                note(problem, root, e);
            }
        }
        return new Result(out, problem[0]);
    }

    private static void note(String[] problem, Path where, Exception e) {
        problem[0] = describe(where, e);
        LOGGER.warn("Can't read {}: {}", where.toAbsolutePath(), e.toString());
    }

    /** A short reason for the screen: what failed and why, without a stack trace. */
    public static String describe(Path where, Exception e) {
        String kind = switch (e) {
            case java.nio.file.AccessDeniedException a -> "access denied";
            case java.nio.file.NoSuchFileException n -> "not found";
            case java.nio.file.FileSystemLoopException l -> "folder links loop back on themselves";
            case java.nio.file.NotDirectoryException d -> "not a folder";
            default -> e.getMessage() != null ? e.getClass().getSimpleName() + ": " + e.getMessage() : e.getClass().getSimpleName();
        };
        return where.toAbsolutePath() + " (" + kind + ")";
    }
}
