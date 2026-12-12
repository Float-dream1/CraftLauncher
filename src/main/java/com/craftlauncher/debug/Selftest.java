package com.craftlauncher.debug;

import com.craftlauncher.core.AppState;
import com.craftlauncher.download.DownloadProgress;
import com.craftlauncher.download.DownloadService;
import com.craftlauncher.download.InstallReport;
import com.craftlauncher.download.MirrorSource;
import com.craftlauncher.download.VersionDetails;
import com.craftlauncher.download.VersionManifest;
import com.craftlauncher.download.VersionSummary;
import com.craftlauncher.download.VerifyReport;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/// Headless self test for the download pipeline.
///
/// Run with `CRAFT_SELFTEST=1`. The test installs a small historical version
/// into `build/selftest-game`, verifies it, removes a file to simulate damage,
/// checks that the problem is detected and repairs it again.
public final class Selftest {
    /// Versions small enough to download quickly; the first available one is used.
    private static final List<String> CANDIDATES = List.of("rd-132211", "rd-131655", "a1.1.2_01", "b1.7.3");

    private String lastStage = "";

    /// Runs the self test.
    ///
    /// @return process exit code, `0` on success
    public int run() {
        Path root = Path.of("build", "selftest-game").toAbsolutePath();
        try {
            deleteRecursively(root);
        } catch (IOException exception) {
            say("cleanup failed: " + exception.getMessage());
        }

        AppState state = AppState.demo();
        state.gameDirectory.set(root.toString());
        state.mirror.set(MirrorSource.BMCLAPI);
        state.downloadThreads.set(16);
        DownloadService service = new DownloadService(state);

        try {
            VersionManifest manifest = service.manifest(true);
            say("manifest ok: " + manifest.versions().size() + " versions, latest release "
                    + manifest.latestRelease() + ", latest snapshot " + manifest.latestSnapshot());

            VersionSummary target = pickSmallVersion(service, manifest);
            if (target == null) {
                say("FAIL: no small version candidate could be resolved");
                return 2;
            }
            say("target version " + target.id() + " (" + target.type() + ")");

            long startedAt = System.currentTimeMillis();
            InstallReport installed = service.install(target.id(), this::onProgress, () -> false);
            say("install ok: downloaded " + installed.downloaded() + " of " + installed.total()
                    + " files in " + (System.currentTimeMillis() - startedAt) + " ms");

            VerifyReport clean = service.verify(target.id(), this::onProgress, () -> false);
            say("verify clean: total " + clean.total() + ", missing " + clean.missing());
            if (!clean.healthy()) {
                say("FAIL: fresh install is not healthy: " + clean.problems());
                return 3;
            }

            Path clientJar = service.paths().clientJar(target.id());
            Files.deleteIfExists(clientJar);
            say("simulated damage: removed " + clientJar.getFileName());

            VerifyReport broken = service.verify(target.id(), this::onProgress, () -> false);
            say("verify damaged: missing " + broken.missing() + " " + broken.problems());
            if (broken.healthy()) {
                say("FAIL: missing client jar was not detected");
                return 4;
            }

            VerifyReport before = service.repair(target.id(), this::onProgress, () -> false);
            VerifyReport after = service.verify(target.id(), this::onProgress, () -> false);
            say("repair: missing before " + before.missing() + ", after " + after.missing());
            if (!after.healthy()) {
                say("FAIL: repair did not restore the installation");
                return 5;
            }

            say("PASS");
            return 0;
        } catch (Exception exception) {
            exception.printStackTrace();
            say("FAIL: " + exception);
            return 1;
        }
    }

    /// Resolves the first candidate version whose client jar is small.
    private VersionSummary pickSmallVersion(DownloadService service, VersionManifest manifest)
            throws IOException, InterruptedException {
        for (String candidate : CANDIDATES) {
            VersionSummary summary = manifest.find(candidate);
            if (summary == null) {
                continue;
            }
            VersionDetails details = service.details(summary);
            if (details.client() != null && details.client().size() > 0 && details.client().size() < 4_000_000) {
                return summary;
            }
        }
        return null;
    }

    /// Prints progress on stage changes only, keeping the console readable.
    private void onProgress(DownloadProgress progress) {
        if (!progress.stage().equals(lastStage) || progress.done() == progress.total()) {
            lastStage = progress.stage();
            say(progress.stage() + " " + progress.done() + "/" + progress.total()
                    + (progress.bytesPerSecond() > 0 ? " @" + Math.round(progress.bytesPerSecond() / 1024) + " KiB/s" : ""));
        }
    }

    /// Recursively deletes a directory tree.
    private static void deleteRecursively(Path root) throws IOException {
        if (!Files.exists(root)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(root)) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                    // Best effort cleanup.
                }
            });
        }
    }

    /// Prints one self test line.
    private static void say(String message) {
        System.out.println("[selftest] " + message);
    }
}
