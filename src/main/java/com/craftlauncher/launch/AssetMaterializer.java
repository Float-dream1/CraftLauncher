package com.craftlauncher.launch;

import com.craftlauncher.download.AssetIndex;
import com.craftlauncher.download.AssetObject;
import com.craftlauncher.download.DownloadProgress;
import com.craftlauncher.download.GamePaths;
import com.craftlauncher.download.ProgressListener;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/// Places legacy assets where old Minecraft versions expect them.
///
/// Modern indexes are read in place from `assets/objects`. Versions up to 1.6
/// reference assets by name instead of hash and need a materialised tree:
/// `map_to_resources` copies into `<instanceDir>/resources` (each instance is
/// isolated), `virtual` copies into `assets/virtual/<index>` (shared).
public final class AssetMaterializer {

    /// Nanoseconds between progress reports while copying.
    private static final long REPORT_INTERVAL_NANOS = 120_000_000L;

    private AssetMaterializer() {
    }

    /// Copies every indexed asset to the folder layout required by the version.
    ///
    /// @param paths            filesystem layout of the game directory
    /// @param instanceDirectory isolated game directory of the instance
    /// @param assetsId         asset index id (`pre-1.6`, `legacy`, `29`, ...)
    /// @param index            parsed asset index
    /// @param listener         progress receiver
    /// @param cancelled        polled to support cancellation
    /// @return the folder the game should use as `game_assets`
    /// @throws IOException when an asset cannot be copied
    public static Path prepare(GamePaths paths, Path instanceDirectory, String assetsId, AssetIndex index,
                               ProgressListener listener, BooleanSupplier cancelled) throws IOException {
        boolean mapToResources = index.mapToResources();
        boolean virtual = index.virtual();
        if (!mapToResources && !virtual) {
            // Modern indexes are consumed from assets/objects; nothing to copy.
            return paths.assets();
        }
        Path target = mapToResources
                ? instanceDirectory.resolve("resources")
                : paths.assets().resolve("virtual").resolve(assetsId == null ? "legacy" : assetsId);
        materialize(paths, index.objects(), target, listener, cancelled);
        return target;
    }

    /// Copies all objects of an index into the target folder by asset name.
    private static void materialize(GamePaths paths, Map<String, AssetObject> objects, Path target,
                                    ProgressListener listener, BooleanSupplier cancelled) throws IOException {
        Files.createDirectories(target);
        int total = Math.max(objects.size(), 1);
        int done = 0;
        long lastReport = System.nanoTime();
        for (Map.Entry<String, AssetObject> entry : objects.entrySet()) {
            if (cancelled.getAsBoolean()) {
                throw new CancellationException("已取消");
            }
            String name = entry.getKey();
            AssetObject object = entry.getValue();
            Path source = paths.assetObject(object.hash());
            Path destination = target.resolve(name).normalize();
            if (!destination.startsWith(target)) {
                // Reject names escaping the assets folder.
                done++;
                continue;
            }
            done++;
            if (Files.isRegularFile(source) && needsCopy(source, destination, object.size())) {
                Files.createDirectories(destination.getParent());
                copyFile(source, destination);
            }
            long now = System.nanoTime();
            if (done == total || now - lastReport > REPORT_INTERVAL_NANOS) {
                lastReport = now;
                listener.onProgress(new DownloadProgress("准备资源文件", done, total, 0, -1, 0, name));
            }
        }
    }

    /// Copies one file, replacing any existing partial output.
    private static void copyFile(Path source, Path destination) throws IOException {
        try (InputStream input = Files.newInputStream(source);
             OutputStream output = Files.newOutputStream(destination)) {
            input.transferTo(output);
        }
    }

    /// Whether the destination still needs to be written.
    private static boolean needsCopy(Path source, Path destination, long expectedSize) throws IOException {
        if (!Files.isRegularFile(destination)) {
            return true;
        }
        long actual = Files.size(destination);
        long expected = expectedSize > 0 ? expectedSize : Files.size(source);
        return actual != expected;
    }
}
