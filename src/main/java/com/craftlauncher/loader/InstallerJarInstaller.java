package com.craftlauncher.loader;

import com.craftlauncher.core.AppState;
import com.craftlauncher.download.DownloadService;
import com.craftlauncher.download.Downloader;
import com.craftlauncher.download.FileTask;
import com.craftlauncher.download.GamePaths;
import com.craftlauncher.download.ProgressListener;
import com.craftlauncher.launch.JavaRuntime;
import com.google.gson.JsonObject;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.BooleanSupplier;

/// Installs Forge and NeoForge by running their official installer headlessly.
///
/// The installer jars support `--installClient <dir>`, which runs the full
/// processor chain (binpatches, mappings, srg) against the vanilla parent
/// version. Re-implementing that chain in the launcher is intentionally avoided.
public final class InstallerJarInstaller implements LoaderInstaller {
    /// Seconds an installer normally needs, used for progress estimation.
    private static final int EXPECTED_SECONDS = 180;

    private final AppState state;
    private final DownloadService downloads;

    /// Creates an installer.
    ///
    /// @param state launcher state
    /// @param downloads download service used for the vanilla parent version
    public InstallerJarInstaller(AppState state, DownloadService downloads) {
        this.state = state;
        this.downloads = downloads;
    }

    @Override
    public String install(LoaderVersion target, ProgressListener listener, BooleanSupplier cancelled)
            throws Exception {
        Loaders.ensureVanilla(downloads, target.mcVersion(), listener, cancelled);
        String url = LoaderCatalog.installerJarUrl(target.loader(), target.mcVersion(), target.loaderVersion());
        if (url == null) {
            throw new IllegalArgumentException("加载器没有安装器: " + target.loader());
        }
        GamePaths paths = Loaders.paths(state);
        Path installer = Loaders.cachedDownload(state, "installer", url,
                Loaders.fileName(url), listener, cancelled);
        JsonObject versionJson = Loaders.readJsonEntry(installer, "version.json");
        if (!versionJson.has("id")) {
            throw new IllegalStateException("安装器缺少版本信息: " + installer.getFileName());
        }
        String producedId = versionJson.get("id").getAsString();
        int requiredMajor = 21;
        if (versionJson.has("javaVersion")) {
            JsonObject javaVersion = versionJson.getAsJsonObject("javaVersion");
            if (javaVersion.has("majorVersion")) {
                requiredMajor = javaVersion.get("majorVersion").getAsInt();
            }
        }
        JavaRuntime runtime = Loaders.runtimeFor(state, requiredMajor, listener, cancelled);
        ensureLauncherProfile(paths);
        Path logFile = paths.root().resolve("logs")
                .resolve("installer-" + producedId + "-" + System.currentTimeMillis() + ".log");
        String stage = "运行 " + target.loader().label() + " 安装器";
        List<String> command = new java.util.ArrayList<>();
        command.add(runtime.executable().toString());
        command.addAll(Loaders.proxyJvmArgs());
        command.add("-jar");
        command.add(installer.toString());
        command.add("--installClient");
        command.add(paths.root().toString());
        int exitCode = Loaders.runProcess(command,
                paths.root(), logFile, EXPECTED_SECONDS, stage, listener, cancelled);
        if (exitCode != 0 || !Files.isRegularFile(paths.versionJson(producedId))) {
            throw new java.io.IOException(target.loader().label() + " 安装器执行失败（退出码 "
                    + exitCode + "），日志: " + logFile.getFileName());
        }
        ensureClientJar(paths, producedId, target.mcVersion());
        return producedId;
    }

    /// Forge and NeoForge pass `-DignoreList=client-extra,${version_name}.jar` and
    /// expect the installed version to carry a copy of the vanilla client jar named
    /// after the installed version. Their installers create it too, but older
    /// installers only alias it; copy the vanilla jar when it is missing.
    private static void ensureClientJar(GamePaths paths, String producedId, String mcVersion)
            throws java.io.IOException {
        Path ownJar = paths.clientJar(producedId);
        if (Files.isRegularFile(ownJar)) {
            return;
        }
        Path vanilla = paths.clientJar(mcVersion);
        if (!Files.isRegularFile(vanilla)) {
            throw new java.io.IOException("缺少原版客户端: " + vanilla.getFileName());
        }
        Files.createDirectories(ownJar.getParent());
        Files.copy(vanilla, ownJar, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    /// Forge/NeoForge installers refuse to run without a `launcher_profiles.json`
    /// in the game directory; write a minimal one when the launcher has never
    /// created it.
    private static void ensureLauncherProfile(GamePaths paths) throws java.io.IOException {
        Path profile = paths.root().resolve("launcher_profiles.json");
        if (!Files.isRegularFile(profile)) {
            Files.writeString(profile, "{\"profiles\":{},\"settings\":{\"enableSnapshots\":false},"
                    + "\"version\":3}", java.nio.charset.StandardCharsets.UTF_8);
        }
    }

    /// Adds an explicit download task for the installer so it participates in progress reporting.
    static List<FileTask> installerTasks(GamePaths paths, String url) {
        return List.of(new FileTask(paths.launcherCache().resolve("installer")
                .resolve(Loaders.fileName(url)), url, null, -1, Loaders.fileName(url)));
    }

    /// Creates a downloader configured from the state (kept for symmetry with other installers).
    static Downloader downloader(AppState state) {
        return new Downloader(state.mirror.get(), state.downloadThreads.get());
    }
}
