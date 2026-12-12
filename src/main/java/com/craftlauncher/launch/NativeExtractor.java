package com.craftlauncher.launch;

import com.craftlauncher.download.DownloadProgress;
import com.craftlauncher.download.GamePaths;
import com.craftlauncher.download.NativeArtifact;
import com.craftlauncher.download.ProgressListener;
import com.craftlauncher.download.VersionDetails;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/// Extracts the native jars of a version into its `natives` folder.
public final class NativeExtractor {

    private NativeExtractor() {
    }

    /// Deletes the previous extraction and unpacks every native jar again.
    ///
    /// Versions using the modern `arguments` format usually ship their natives as
    /// regular classpath jars which LWJGL unpacks itself, so nothing is added to
    /// the folder. Loader profiles may still declare native artifacts, and in
    /// that case they are extracted just like for legacy versions.
    ///
    /// @param paths filesystem layout of the game directory
    /// @param details version metadata
    /// @param listener progress receiver
    /// @param cancelled polled to support cancellation
    /// @return the natives directory to pass to the JVM
    /// @throws IOException when a jar cannot be read or written
    public static Path extract(GamePaths paths, VersionDetails details,
                               ProgressListener listener, BooleanSupplier cancelled) throws IOException {
        Path nativesDirectory = paths.versionDir(details.id()).resolve("natives");
        if (details.structuredArguments() && details.natives().isEmpty()) {
            Files.createDirectories(nativesDirectory);
            listener.onProgress(new DownloadProgress("解压本地库", 1, 1, 0, -1, 0, nativesDirectory.getFileName().toString()));
            return nativesDirectory;
        }
        deleteRecursively(nativesDirectory);
        Files.createDirectories(nativesDirectory);

        List<NativeArtifact> natives = details.natives();
        int total = Math.max(natives.size(), 1);
        int done = 0;
        for (NativeArtifact nativeArtifact : natives) {
            if (cancelled.getAsBoolean()) {
                throw new CancellationException("已取消");
            }
            Path jar = paths.libraryFile(nativeArtifact.path());
            done++;
            if (Files.isRegularFile(jar)) {
                extractJar(jar, nativesDirectory, nativeArtifact.excludes());
            }
            listener.onProgress(new DownloadProgress("解压本地库", done, total, 0, -1, 0, nativeArtifact.path()));
        }
        return nativesDirectory;
    }

    /// Extracts one jar, skipping the excluded prefixes.
    private static void extractJar(Path jar, Path nativesDirectory, List<String> excludes) throws IOException {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                if (entry.isDirectory() || name.isBlank()) {
                    continue;
                }
                if (excluded(name, excludes)) {
                    continue;
                }
                Path target = nativesDirectory.resolve(name).normalize();
                if (!target.startsWith(nativesDirectory)) {
                    // Reject paths escaping the natives folder.
                    continue;
                }
                Files.createDirectories(target.getParent());
                try (InputStream input = zip.getInputStream(entry);
                     OutputStream output = Files.newOutputStream(target)) {
                    input.transferTo(output);
                }
            }
        }
    }

    /// Whether a jar entry is excluded from extraction.
    private static boolean excluded(String name, List<String> excludes) {
        for (String prefix : excludes) {
            if (!prefix.isEmpty() && name.startsWith(prefix)) {
                return true;
            }
        }
        return name.startsWith("META-INF/");
    }

    /// Deletes a directory tree, ignoring failures.
    private static void deleteRecursively(Path directory) {
        if (!Files.isDirectory(directory)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(directory)) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                    // Keep files that are still locked; they get overwritten later.
                }
            });
        } catch (IOException ignored) {
            // Best effort cleanup.
        }
    }
}
