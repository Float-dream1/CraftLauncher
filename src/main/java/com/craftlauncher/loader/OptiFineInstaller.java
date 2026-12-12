package com.craftlauncher.loader;

import com.craftlauncher.core.AppState;
import com.craftlauncher.download.DownloadService;
import com.craftlauncher.download.GamePaths;
import com.craftlauncher.download.ProgressListener;
import com.craftlauncher.launch.JavaRuntime;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.BooleanSupplier;

/// Installs OptiFine for a vanilla version.
///
/// OptiFine ships no version JSON: its jar contains binary patches and a
/// launchwrapper fork. Installation mirrors the official installer: place the
/// OptiFine and launchwrapper libraries, patch the vanilla client jar with
/// `optifine.Patcher`, then synthesise a profile that inherits the vanilla
/// version and injects `--tweakClass optifine.OptiFineTweaker`.
public final class OptiFineInstaller implements LoaderInstaller {
    /// Seconds the patcher normally needs.
    private static final int EXPECTED_SECONDS = 60;

    private final AppState state;
    private final DownloadService downloads;

    /// Creates an installer.
    ///
    /// @param state launcher state
    /// @param downloads download service used for the vanilla parent version
    public OptiFineInstaller(AppState state, DownloadService downloads) {
        this.state = state;
        this.downloads = downloads;
    }

    @Override
    public String install(LoaderVersion target, ProgressListener listener, BooleanSupplier cancelled)
            throws Exception {
        String mcVersion = target.mcVersion();
        Loaders.ensureVanilla(downloads, mcVersion, listener, cancelled);
        GamePaths paths = Loaders.paths(state);
        String edition = target.loaderVersion();
        Path optifineJar = Loaders.cachedDownload(state, "optifine", target.downloadUrl(),
                Loaders.fileName(target.downloadUrl()), listener, cancelled);
        String launchwrapperVersion = Loaders.readEntry(optifineJar, "launchwrapper-of.txt");
        launchwrapperVersion = launchwrapperVersion == null ? "2.3" : launchwrapperVersion.trim();
        String launchwrapperEntry = Loaders.findEntry(optifineJar,
                "launchwrapper-of-" + launchwrapperVersion + ".jar");
        if (launchwrapperEntry == null) {
            throw new IllegalStateException("OptiFine jar 中缺少 launchwrapper: " + optifineJar.getFileName());
        }
        Path launchwrapperTemp = Loaders.cacheDir(state, "optifine")
                .resolve("launchwrapper-of-" + launchwrapperVersion + ".jar");
        Loaders.extractEntry(optifineJar, launchwrapperEntry, launchwrapperTemp);
        Loaders.placeLibrary(paths, "optifine:OptiFine:" + edition, optifineJar);
        Loaders.placeLibrary(paths, "optifine:launchwrapper-of:" + launchwrapperVersion, launchwrapperTemp);

        String id = mcVersion + "-OptiFine_" + edition;
        Path outputJar = paths.clientJar(id);
        Files.createDirectories(paths.versionDir(id));
        int parentMajor = 8;
        try {
            parentMajor = Math.max(8, downloads.localDetails(mcVersion).javaMajor());
        } catch (java.io.IOException ignored) {
            // Fall back to Java 8 when the parent metadata is unreadable.
        }
        JavaRuntime runtime = Loaders.runtimeFor(state, parentMajor, listener, cancelled);
        Path patchLog = paths.root().resolve("logs")
                .resolve("optifine-" + id + "-" + System.currentTimeMillis() + ".log");
        int exitCode = Loaders.runProcess(List.of(runtime.executable().toString(), "-cp",
                        optifineJar.toString(), "optifine.Patcher", paths.clientJar(mcVersion).toString(),
                        optifineJar.toString(), outputJar.toString()),
                paths.root(), patchLog, EXPECTED_SECONDS, "应用 OptiFine 补丁", listener, cancelled);
        if (exitCode != 0 || !Files.isRegularFile(outputJar)) {
            throw new java.io.IOException("OptiFine 补丁应用失败（退出码 " + exitCode + "），日志: "
                    + patchLog.getFileName());
        }
        Loaders.writeJson(paths.versionJson(id), profile(id, mcVersion, edition, launchwrapperVersion,
                libraryBase(paths)));
        listener.onProgress(new com.craftlauncher.download.DownloadProgress("安装 OptiFine",
                EXPECTED_SECONDS, EXPECTED_SECONDS, 0, -1, 0, id));
        return id;
    }

    /// Builds the synthesised OptiFine version profile.
    private static JsonObject profile(String id, String mcVersion, String edition, String launchwrapperVersion,
                                     String libraryBase) {
        JsonObject profile = new JsonObject();
        profile.addProperty("id", id);
        profile.addProperty("inheritsFrom", mcVersion);
        profile.addProperty("type", "release");
        profile.addProperty("mainClass", "net.minecraft.launchwrapper.Launch");
        JsonObject arguments = new JsonObject();
        JsonArray game = new JsonArray();
        game.add("--tweakClass");
        game.add("optifine.OptiFineTweaker");
        arguments.add("game", game);
        profile.add("arguments", arguments);
        JsonObject optifineLibrary = new JsonObject();
        optifineLibrary.addProperty("name", "optifine:OptiFine:" + edition);
        optifineLibrary.addProperty("url", libraryBase);
        JsonObject launchwrapperLibrary = new JsonObject();
        launchwrapperLibrary.addProperty("name", "optifine:launchwrapper-of:" + launchwrapperVersion);
        launchwrapperLibrary.addProperty("url", libraryBase);
        JsonArray libraries = new JsonArray();
        libraries.add(optifineLibrary);
        libraries.add(launchwrapperLibrary);
        profile.add("libraries", libraries);
        return profile;
    }

    /// Local libraries directory as a trailing-slash `file:` URL base.
    private static String libraryBase(GamePaths paths) {
        String base = paths.libraries().toUri().toString();
        return base.endsWith("/") ? base : base + "/";
    }
}
