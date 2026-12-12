package com.craftlauncher.debug;

import com.craftlauncher.core.AppState;
import com.craftlauncher.download.DownloadProgress;
import com.craftlauncher.download.DownloadService;
import com.craftlauncher.download.ProgressListener;
import com.craftlauncher.download.VersionResolution;
import com.craftlauncher.loader.InstallerJarInstaller;
import com.craftlauncher.loader.LiteLoaderInstaller;
import com.craftlauncher.loader.LoaderCatalog;
import com.craftlauncher.loader.LoaderInstaller;
import com.craftlauncher.loader.LoaderVersion;
import com.craftlauncher.loader.MetaProfileInstaller;
import com.craftlauncher.loader.ModLoader;
import com.craftlauncher.loader.OptiFineInstaller;

import java.util.List;
import java.util.Locale;

/// Headless check of the mod loader installation pipeline.
///
/// Invoked with `CRAFT_SELFTEST_LOADER=<loader>:<mcVersion>[:<loaderVersion>]`,
/// for example `CRAFT_SELFTEST_LOADER=FABRIC:1.21.4` or
/// `CRAFT_SELFTEST_LOADER=NEOFORGE:1.21.4:21.4.161`.
public final class LoaderProbe {

    /// Runs the probe and returns the process exit code.
    ///
    /// @param spec loader specification
    /// @return 0 on success, 1 on failure
    public int run(String spec) {
        try {
            String[] parts = spec.split(":");
            if (parts.length < 2) {
                System.out.println("[loader] FAIL bad spec, expected LOADER:MC[:VERSION]");
                return 1;
            }
            ModLoader loader = ModLoader.valueOf(parts[0].toUpperCase(Locale.ROOT));
            String mcVersion = parts[1];
            String wanted = parts.length > 2 ? parts[2] : null;
            AppState state = AppState.demo();
            DownloadService downloads = new DownloadService(state);
            long started = System.nanoTime();
            List<LoaderVersion> candidates = LoaderCatalog.list(loader, mcVersion);
            System.out.println("[loader] " + loader.label() + " " + mcVersion + " candidates="
                    + candidates.size() + " first=" + (candidates.isEmpty() ? "-" : candidates.get(0).loaderVersion()));
            if (candidates.isEmpty()) {
                System.out.println("[loader] FAIL no builds available");
                return 1;
            }
            LoaderVersion target = candidates.get(0);
            if (wanted != null) {
                target = candidates.stream()
                        .filter(candidate -> candidate.loaderVersion().equals(wanted))
                        .findFirst()
                        .orElse(null);
                if (target == null) {
                    System.out.println("[loader] FAIL build not found: " + wanted);
                    return 1;
                }
            }
            LoaderInstaller installer = switch (loader) {
                case FABRIC, QUILT -> new MetaProfileInstaller(state, downloads);
                case FORGE, NEOFORGE -> new InstallerJarInstaller(state, downloads);
                case OPTIFINE -> new OptiFineInstaller(state, downloads);
                case LITELOADER -> new LiteLoaderInstaller(state, downloads);
            };
            String versionId = installer.install(target, consoleProgress(), () -> false);
            long millis = (System.nanoTime() - started) / 1_000_000L;
            VersionResolution resolution = downloads.localResolution(versionId);
            System.out.println("[loader] installed id=" + versionId + " mainClass="
                    + resolution.details().mainClass() + " libraries="
                    + resolution.details().libraries().size() + " elapsed=" + millis + " ms");
            System.out.println("[loader] PASS");
            return 0;
        } catch (Exception exception) {
            System.out.println("[loader] FAIL " + exception);
            exception.printStackTrace();
            return 1;
        }
    }

    /// Prints coarse progress to the console.
    private static ProgressListener consoleProgress() {
        long[] last = {System.nanoTime()};
        String[] lastStage = {""};
        return update -> {
            long now = System.nanoTime();
            boolean stageChanged = !update.stage().equals(lastStage[0]);
            boolean interval = now - last[0] > 2_000_000_000L;
            if (stageChanged || interval || update.done() == update.total()) {
                last[0] = now;
                lastStage[0] = update.stage();
                System.out.println("[loader] " + update.stage() + " " + update.done()
                        + "/" + update.total() + " " + update.current());
            }
        };
    }
}
