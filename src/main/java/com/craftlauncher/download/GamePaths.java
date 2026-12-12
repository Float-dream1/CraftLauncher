package com.craftlauncher.download;

import java.nio.file.Path;

/// Filesystem layout of a Minecraft game directory.
///
/// @param root the game directory itself
public record GamePaths(Path root) {

    /// Directory holding all installed versions.
    public Path versions() {
        return root.resolve("versions");
    }

    /// Directory of one installed version.
    public Path versionDir(String versionId) {
        return versions().resolve(versionId);
    }

    /// Isolated working directory of one instance.
    ///
    /// The launcher runs every instance in its own directory so that mods,
    /// saves, options and logs do not leak between instances. This is the
    /// directory passed to the game as `--gameDir`.
    ///
    /// @param versionId version id
    /// @return per-instance game directory
    public Path instanceDir(String versionId) {
        return versionDir(versionId);
    }

    /// Mods directory of one isolated instance.
    ///
    /// @param versionId version id
    /// @return `<instance>/mods`
    public Path instanceMods(String versionId) {
        return instanceDir(versionId).resolve("mods");
    }

    /// Version metadata file.
    public Path versionJson(String versionId) {
        return versionDir(versionId).resolve(versionId + ".json");
    }

    /// Client jar of a version.
    public Path clientJar(String versionId) {
        return versionDir(versionId).resolve(versionId + ".jar");
    }

    /// Directory holding all libraries.
    public Path libraries() {
        return root.resolve("libraries");
    }

    /// Absolute path of a library.
    ///
    /// @param relativePath Mojang-style library path
    public Path libraryFile(String relativePath) {
        return libraries().resolve(relativePath);
    }

    /// Directory holding assets.
    public Path assets() {
        return root.resolve("assets");
    }

    /// Asset index file.
    public Path assetIndex(String indexId) {
        return assets().resolve("indexes").resolve(indexId + ".json");
    }

    /// Stored asset object addressed by its SHA-1.
    public Path assetObject(String hash) {
        String prefix = hash.length() >= 2 ? hash.substring(0, 2) : "00";
        return assets().resolve("objects").resolve(prefix).resolve(hash);
    }

    /// Client log configuration file.
    public Path loggingConfig(String configId) {
        return assets().resolve("log_configs").resolve(configId);
    }

    /// Directory holding downloaded Java runtimes.
    public Path runtime() {
        return root.resolve("runtime");
    }

    /// Directory holding local runtime caches for launcher tools (installers).
    public Path launcherCache() {
        return root.resolve("launcher-cache");
    }

    /// Directory holding patch data extracted by loader tools (OptiFine).
    public Path patches() {
        return root.resolve("patches");
    }
}
