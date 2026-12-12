package com.craftlauncher.loader;

import com.craftlauncher.core.AppState;
import com.craftlauncher.download.DownloadService;
import com.craftlauncher.download.Downloader;
import com.craftlauncher.download.FileTask;
import com.craftlauncher.download.GamePaths;
import com.craftlauncher.download.Http;
import com.craftlauncher.download.ProgressListener;
import com.craftlauncher.download.Sha1;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/// Installs the legacy LiteLoader for old Minecraft versions.
///
/// LiteLoader publishes no installer and no version JSON, so the launcher
/// synthesises a profile that inherits the vanilla version, uses
/// `net.minecraft.launchwrapper.Launch` and injects the LiteLoader tweak class.
public final class LiteLoaderInstaller implements LoaderInstaller {
    /// LiteLoader catalogue.
    private static final String CATALOG = "https://dl.liteloader.com/versions/versions.json";

    /// Default tweak class for LiteLoader builds.
    private static final String DEFAULT_TWEAK = "com.mumfrey.liteloader.launch.LiteLoaderTweaker";

    private final AppState state;
    private final DownloadService downloads;

    /// Creates an installer.
    ///
    /// @param state launcher state
    /// @param downloads download service used for the vanilla parent version
    public LiteLoaderInstaller(AppState state, DownloadService downloads) {
        this.state = state;
        this.downloads = downloads;
    }

    @Override
    public String install(LoaderVersion target, ProgressListener listener, BooleanSupplier cancelled)
            throws Exception {
        String mcVersion = target.mcVersion();
        Loaders.ensureVanilla(downloads, mcVersion, listener, cancelled);
        GamePaths paths = Loaders.paths(state);
        JsonObject build = findBuild(mcVersion, target.loaderVersion());
        String version = build.get("version").getAsString();
        String tweakClass = build.has("tweakClass") ? build.get("tweakClass").getAsString() : DEFAULT_TWEAK;
        Path jar = Loaders.cachedDownload(state, "liteloader", target.downloadUrl(),
                Loaders.fileName(target.downloadUrl()), listener, cancelled);
        Loaders.placeLibrary(paths, "com.mumfrey:liteloader:" + version, jar);

        JsonArray libraries = build.has("libraries") ? build.getAsJsonArray("libraries") : new JsonArray();
        List<FileTask> tasks = Loaders.mavenTasks(paths, libraries);
        if (!tasks.isEmpty()) {
            try {
                new Downloader(state.mirror.get(), state.downloadThreads.get())
                        .execute("下载加载器库", tasks, listener, cancelled);
            } catch (Exception firstFailure) {
                retryFromCentral(tasks, listener, cancelled);
            }
        }

        String id = mcVersion + "-LiteLoader" + version;
        JsonObject profile = new JsonObject();
        profile.addProperty("id", id);
        profile.addProperty("inheritsFrom", mcVersion);
        profile.addProperty("type", "release");
        profile.addProperty("mainClass", "net.minecraft.launchwrapper.Launch");
        JsonObject arguments = new JsonObject();
        JsonArray game = new JsonArray();
        game.add("--tweakClass");
        game.add(tweakClass);
        arguments.add("game", game);
        profile.add("arguments", arguments);
        JsonArray profileLibraries = new JsonArray();
        for (JsonElement element : libraries) {
            profileLibraries.add(element.deepCopy());
        }
        JsonObject liteloaderLibrary = new JsonObject();
        liteloaderLibrary.addProperty("name", "com.mumfrey:liteloader:" + version);
        liteloaderLibrary.addProperty("url", libraryBase(paths));
        profileLibraries.add(liteloaderLibrary);
        profile.add("libraries", profileLibraries);
        Loaders.writeJson(paths.versionJson(id), profile);
        return id;
    }

    /// Retries libraries that are not available on the Mojang repository from Maven Central.
    private void retryFromCentral(List<FileTask> tasks, ProgressListener listener, BooleanSupplier cancelled)
            throws Exception {
        List<FileTask> retry = new ArrayList<>();
        for (FileTask task : tasks) {
            if (!Sha1.matches(task.target(), task.sha1())) {
                retry.add(new FileTask(task.target(), Loaders.CENTRAL_MAVEN + task.label(),
                        task.sha1(), task.size(), task.label()));
            }
        }
        if (retry.isEmpty()) {
            return;
        }
        new Downloader(state.mirror.get(), state.downloadThreads.get())
                .execute("下载加载器库（备用源）", retry, listener, cancelled);
    }

    /// Locates one build entry in the LiteLoader catalogue.
    private static JsonObject findBuild(String mcVersion, String loaderVersion)
            throws IOException, InterruptedException {
        JsonObject root = JsonParser.parseString(Http.getString(CATALOG)).getAsJsonObject();
        JsonObject versions = root.getAsJsonObject("versions");
        if (versions == null || !versions.has(mcVersion)) {
            throw new IOException("LiteLoader 不支持该版本: " + mcVersion);
        }
        JsonObject mcEntry = versions.getAsJsonObject(mcVersion);
        JsonObject container = mcEntry.has("artefacts")
                ? mcEntry.getAsJsonObject("artefacts") : mcEntry.getAsJsonObject("snapshots");
        if (container == null || !container.has("com.mumfrey:liteloader")) {
            throw new IOException("LiteLoader 没有可用构建: " + mcVersion);
        }
        JsonObject builds = container.getAsJsonObject("com.mumfrey:liteloader");
        if (builds.has("latest")
                && builds.getAsJsonObject("latest").get("version").getAsString().equals(loaderVersion)) {
            return builds.getAsJsonObject("latest");
        }
        for (String key : builds.keySet()) {
            if ("latest".equals(key)) {
                continue;
            }
            JsonObject build = builds.getAsJsonObject(key);
            if (build.has("version") && build.get("version").getAsString().equals(loaderVersion)) {
                return build;
            }
        }
        throw new IOException("找不到 LiteLoader 构建: " + mcVersion + " / " + loaderVersion);
    }

    /// Local libraries directory as a trailing-slash `file:` URL base.
    private static String libraryBase(GamePaths paths) {
        String base = paths.libraries().toUri().toString();
        return base.endsWith("/") ? base : base + "/";
    }
}
