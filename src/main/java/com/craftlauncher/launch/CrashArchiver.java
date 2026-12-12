package com.craftlauncher.launch;

import com.craftlauncher.download.GamePaths;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/// Archives crash reports written by the game after an abnormal exit.
///
/// Minecraft writes `crash-reports/crash-*.txt` inside the instance's game
/// directory. The archiver copies the newest report into a shared
/// `<gameDir>/crash-reports/` folder with the instance id and a timestamp in the
/// name, so reports survive a later cleanup of the instance folder.
public final class CrashArchiver {
    /// Timestamp format used in archived file names.
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.ROOT);

    private CrashArchiver() {
    }

    /// Copies the newest crash report written after the given start time.
    ///
    /// @param paths             filesystem layout of the game directory
    /// @param versionId         instance id
    /// @param instanceDirectory isolated game directory of the instance
    /// @param startedAt         launch time; older reports are ignored
    /// @return archived file, or `null` when nothing new was written
    public static Path archive(GamePaths paths, String versionId, Path instanceDirectory, LocalDateTime startedAt) {
        Path crashDirectory = instanceDirectory.resolve("crash-reports");
        if (!Files.isDirectory(crashDirectory)) {
            return null;
        }
        long threshold = startedAt == null ? 0L : startedAt.atZone(java.time.ZoneId.systemDefault())
                .toInstant().toEpochMilli() - 2000L;
        Path newest = null;
        long newestTime = Long.MIN_VALUE;
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(crashDirectory, "*.txt")) {
            for (Path file : stream) {
                if (!Files.isRegularFile(file)) {
                    continue;
                }
                long modified = Files.getLastModifiedTime(file).toMillis();
                if (modified >= threshold && modified > newestTime) {
                    newest = file;
                    newestTime = modified;
                }
            }
        } catch (IOException ignored) {
            return null;
        }
        if (newest == null) {
            return null;
        }
        try {
            Path targetDirectory = paths.root().resolve("crash-reports");
            Files.createDirectories(targetDirectory);
            String targetName = versionId + "-" + STAMP.format(LocalDateTime.now()) + "-"
                    + newest.getFileName();
            Path target = targetDirectory.resolve(targetName);
            Files.copy(newest, target, StandardCopyOption.REPLACE_EXISTING);
            return target;
        } catch (IOException ignored) {
            return null;
        }
    }
}
