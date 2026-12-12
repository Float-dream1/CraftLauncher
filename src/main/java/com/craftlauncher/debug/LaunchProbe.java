package com.craftlauncher.debug;

import com.craftlauncher.core.AppState;
import com.craftlauncher.download.AssetIndex;
import com.craftlauncher.download.DownloadProgress;
import com.craftlauncher.download.DownloadService;
import com.craftlauncher.download.GamePaths;
import com.craftlauncher.download.InstallReport;
import com.craftlauncher.download.ProgressListener;
import com.craftlauncher.download.VersionDetails;
import com.craftlauncher.download.VersionManifest;
import com.craftlauncher.download.VersionResolution;
import com.craftlauncher.download.VersionSummary;
import com.craftlauncher.download.VerifyReport;
import com.craftlauncher.launch.AssetMaterializer;
import com.craftlauncher.launch.GameProcess;
import com.craftlauncher.launch.JavaRuntime;
import com.craftlauncher.launch.LaunchCommand;
import com.craftlauncher.launch.NativeExtractor;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/// Headless end-to-end probe of the real launch pipeline.
///
/// Run with `CRAFT_SELFTEST_LAUNCH=<version id>` to prepare, start and report a
/// game; it prints masked diagnostics and stops the game again.
public final class LaunchProbe {

    /// Seconds the game is expected to stay alive before being considered started.
    private static final int ALIVE_SECONDS = 20;

    /// Progress listener printing stage changes only.
    private static final ProgressListener PRINT_PROGRESS = progress -> {
        if (progress.stage() != null && (progress.done() == progress.total() || progress.done() % 100 == 0)) {
            System.out.println("[probe] " + progress.stage() + " " + progress.done() + "/" + progress.total()
                    + " · " + progress.current());
        }
    };

    /// Runs the probe.
    ///
    /// @param versionId version to launch
    /// @return process exit code: 0 success, 1 preparation failure, 3 game died immediately
    public int run(String versionId) {
        try {
            AppState state = AppState.demo();
            DownloadService downloads = new DownloadService(state);
            GamePaths paths = downloads.paths();
            System.out.println("[probe] version " + versionId);
            if (!downloads.isInstalled(versionId)) {
                InstallReport report = downloads.install(versionId, PRINT_PROGRESS, () -> false);
                System.out.println("[probe] installed " + report.downloaded() + "/" + report.total());
            }
            VerifyReport verify = downloads.verify(versionId, PRINT_PROGRESS, () -> false);
            if (!verify.healthy()) {
                System.out.println("[probe] verify found " + verify.missing() + " missing, repairing");
                downloads.repair(versionId, PRINT_PROGRESS, () -> false);
            }
            VersionResolution resolution = downloads.prepareResolution(versionId, PRINT_PROGRESS, () -> false);
            VersionDetails details = resolution.details();
            JavaRuntime runtime = new com.craftlauncher.launch.RuntimeInstaller(state)
                    .ensure(details.javaComponent(), details.javaMajor(), PRINT_PROGRESS, () -> false);
            System.out.println("[probe] java " + runtime.executable() + " major=" + runtime.major()
                    + " required=" + details.javaMajor() + " component=" + details.javaComponent());
            if (details.javaMajor() > 0 && runtime.major() > 0 && runtime.major() < details.javaMajor()) {
                System.out.println("[probe] FAIL java runtime too old");
                return 1;
            }
            Path natives = NativeExtractor.extract(paths, details, PRINT_PROGRESS, () -> false);
            Path instanceDirectory = paths.instanceDir(resolution.id());
            AssetIndex index = downloads.localAssetIndex(versionId);
            Path assetsRoot;
            if (index == null || details.assetIndexId() == null || details.assetIndexId().isBlank()) {
                assetsRoot = paths.assets();
            } else {
                assetsRoot = AssetMaterializer.prepare(paths, instanceDirectory, details.assetIndexId(), index,
                        PRINT_PROGRESS, () -> false);
            }
            LaunchCommand command = LaunchCommand.build(state, paths, resolution, assetsRoot, natives, runtime);
            System.out.println("[probe] command " + mask(command.command()));
            System.out.println("[probe] log " + command.logFile());
            ProcessBuilder builder = new ProcessBuilder(command.command())
                    .directory(instanceDirectory.toFile())
                    .redirectErrorStream(true);
            builder.redirectOutput(ProcessBuilder.Redirect.appendTo(command.logFile().toFile()));
            Process process = builder.start();
            GameProcess game = new GameProcess(versionId, process, command.logFile());
            System.out.println("[probe] pid " + process.pid());
            boolean alive = waitAlive(game);
            if (alive) {
                System.out.println("[probe] PASS started and stayed alive for " + ALIVE_SECONDS + " s");
                game.stop();
                return 0;
            }
            System.out.println("[probe] game exited with " + game.exitCode() + " before "
                    + ALIVE_SECONDS + " s, log tail:");
            for (String line : game.tail(40)) {
                System.out.println("  " + line);
            }
            return 3;
        } catch (Exception exception) {
            System.out.println("[probe] FAIL " + exception);
            exception.printStackTrace(System.out);
            return 1;
        }
    }

    /// Waits for the game to exit or to stay alive for the expected duration.
    private boolean waitAlive(GameProcess game) throws InterruptedException {
        long deadline = System.nanoTime() + ALIVE_SECONDS * 1_000_000_000L;
        while (System.nanoTime() < deadline) {
            if (!game.isAlive()) {
                return false;
            }
            Thread.sleep(250);
        }
        return game.isAlive();
    }

    /// Masks access tokens in the command line before printing it.
    public static String mask(List<String> command) {
        List<String> masked = new ArrayList<>(command.size());
        for (String part : command) {
            if (part.startsWith("--accessToken")) {
                masked.add(part.substring(0, Math.min(part.length(), 15)) + "…");
                continue;
            }
            masked.add(part.toLowerCase(Locale.ROOT).contains("token") ? "<token>" : part);
        }
        return String.join(" ", masked);
    }
}
