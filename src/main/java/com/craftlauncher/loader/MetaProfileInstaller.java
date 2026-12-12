package com.craftlauncher.loader;

import com.craftlauncher.core.AppState;
import com.craftlauncher.download.DownloadService;
import com.craftlauncher.download.Downloader;
import com.craftlauncher.download.FileTask;
import com.craftlauncher.download.GamePaths;
import com.craftlauncher.download.Http;
import com.craftlauncher.download.ProgressListener;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.nio.file.Files;
import java.util.List;
import java.util.function.BooleanSupplier;

/// Installs loaders that publish a JSON profile (Fabric, Quilt).
///
/// The profile already carries the loader libraries, so installation is a
/// matter of storing the profile and downloading its maven artifacts.
public final class MetaProfileInstaller implements LoaderInstaller {
    private final AppState state;
    private final DownloadService downloads;

    /// Creates an installer.
    ///
    /// @param state launcher state
    /// @param downloads download service used for the vanilla parent version
    public MetaProfileInstaller(AppState state, DownloadService downloads) {
        this.state = state;
        this.downloads = downloads;
    }

    @Override
    public String install(LoaderVersion target, ProgressListener listener, BooleanSupplier cancelled)
            throws Exception {
        Loaders.ensureVanilla(downloads, target.mcVersion(), listener, cancelled);
        String url = LoaderCatalog.profileUrl(target.loader(), target.mcVersion(), target.loaderVersion());
        if (url == null) {
            throw new IllegalArgumentException("该加载器没有 JSON 配置文件: " + target.loader());
        }
        listener.onProgress(new com.craftlauncher.download.DownloadProgress("获取加载器配置",
                0, 1, 0, -1, 0, target.loaderVersion()));
        JsonObject profile = JsonParser.parseString(Http.getString(url)).getAsJsonObject();
        if (!profile.has("id")) {
            throw new IllegalStateException("加载器配置缺少 id: " + url);
        }
        String id = profile.get("id").getAsString();
        GamePaths paths = Loaders.paths(state);
        Files.createDirectories(paths.versionDir(id));
        Loaders.writeJson(paths.versionJson(id), profile);
        JsonArray libraries = profile.getAsJsonArray("libraries");
        List<FileTask> tasks = Loaders.mavenTasks(paths, libraries);
        if (!tasks.isEmpty()) {
            new Downloader(state.mirror.get(), state.downloadThreads.get())
                    .execute("下载加载器库", tasks, listener, cancelled);
        }
        return id;
    }
}
