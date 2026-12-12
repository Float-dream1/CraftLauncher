package com.craftlauncher.launch;

import com.craftlauncher.core.AppState;
import com.craftlauncher.download.Downloader;
import com.craftlauncher.download.FileTask;
import com.craftlauncher.download.GamePaths;
import com.craftlauncher.download.Http;
import com.craftlauncher.download.MirrorSource;
import com.craftlauncher.download.ProgressListener;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;

/// Resolves the Java runtime required by a version, downloading Mojang's
/// runtime bundle when no suitable local installation exists.
///
/// Download preference: an already downloaded runtime for the same component,
/// then a system/configured runtime with a sufficient major version, and only
/// then the Mojang runtime manifest (unless `CRAFT_FORCE_RUNTIME=1`).
public final class RuntimeInstaller {
    /// Mojang runtime catalogue.
    private static final String ALL_URL = "https://launchermeta.mojang.com/v1/products/java-runtime/"
            + "2ec0cc96c44e5a76b9c8b7c39df7210883d12871/all.json";

    /// Environment variable that forces a fresh runtime download (used by tests).
    private static final String FORCE_ENV = "CRAFT_FORCE_RUNTIME";

    /// Java version assumed for versions that never mention a runtime.
    ///
    /// Everything that predates the `javaVersion` metadata block needs Java 8;
    /// newer versions that omit the block (rare, e.g. hand-written profiles) are
    /// also served best by the legacy runtime.
    private static final int LEGACY_DEFAULT_MAJOR = 8;

    /// Highest major that can only be satisfied by an exact runtime version.
    private static final int LEGACY_MAX_MAJOR = 8;

    private final AppState state;
    private final GamePaths paths;
    private final Downloader downloader;

    /// Creates an installer bound to the launcher state.
    ///
    /// @param state launcher state; game directory, mirror and thread count are read from it
    public RuntimeInstaller(AppState state) {
        this.state = state;
        this.paths = new GamePaths(Path.of(state.gameDirectory.get()));
        this.downloader = new Downloader(state.mirror.get(), state.downloadThreads.get());
    }

    /// Ensures a runtime for the given component and returns it.
    ///
    /// @param component Mojang runtime component, e.g. `java-runtime-delta`; may be `null`
    /// @param listener progress receiver
    /// @param cancelled polled to support cancellation
    /// @return usable runtime
    /// @throws Exception when no runtime could be found or downloaded
    public JavaRuntime ensure(String component, ProgressListener listener, BooleanSupplier cancelled)
            throws Exception {
        return ensure(component, 0, listener, cancelled);
    }

    /// Ensures a runtime able to run a version that requires `requiredMajor`.
    ///
    /// When the version metadata does not name a runtime component, a matching
    /// Mojang runtime is picked automatically; versions without any Java hint are
    /// treated as Java 8 era titles.
    ///
    /// @param component Mojang runtime component from the version JSON; may be `null`
    /// @param requiredMajor Java version requested by the version JSON, or `0`
    /// @param listener progress receiver
    /// @param cancelled polled to support cancellation
    /// @return usable runtime
    /// @throws Exception when no runtime could be found or downloaded
    public JavaRuntime ensure(String component, int requiredMajor, ProgressListener listener,
            BooleanSupplier cancelled) throws Exception {
        int required = requiredMajor > 0 ? requiredMajor : requiredMajor(component);
        if (required <= 0) {
            required = LEGACY_DEFAULT_MAJOR;
        }
        String effectiveComponent = component == null || component.isBlank()
                ? componentFor(required)
                : component;
        Path home = home(effectiveComponent);
        if (home != null) {
            Path executable = executableIn(home);
            if (executable != null) {
                int major = JavaRuntime.majorOf(executable);
                if (major > 0 && isSuitable(new JavaRuntime(executable, major), required)) {
                    return new JavaRuntime(executable, major);
                }
            }
        }
        JavaRuntime local = JavaRuntime.resolve(state.javaPath.get(), required);
        boolean forced = "1".equals(System.getenv(FORCE_ENV));
        if (!forced && isSuitable(local, required)) {
            return local;
        }
        return download(effectiveComponent, home, listener, cancelled);
    }

    /// Path of a downloaded runtime home.
    ///
    /// @param component Mojang runtime component
    public Path home(String component) {
        return paths.runtime().resolve(component).resolve(platform());
    }

    /// Platform key used by the Mojang runtime catalogue.
    public static String platform() {
        String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
        String arch = System.getProperty("os.arch", "").toLowerCase(java.util.Locale.ROOT);
        String suffix = arch.contains("aarch64") || arch.contains("arm64") ? "-arm64" : "-x64";
        if (os.contains("win")) {
            return "windows" + suffix;
        }
        if (os.contains("mac") || os.contains("darwin")) {
            return "mac-os" + suffix;
        }
        return "linux" + suffix;
    }

    /// Minimum major version implied by a component id (`jre-legacy` needs 8).
    ///
    /// @param component Mojang component id, may be `null`
    /// @return required major, or 0 when unknown
    public static int requiredMajor(String component) {
        if (component == null) {
            return 0;
        }
        return switch (component) {
            case "jre-legacy" -> 8;
            default -> 0;
        };
    }

    /// Maps a required major version to the closest Mojang runtime component.
    ///
    /// @param major required major version, may be 0
    /// @return component id
    public static String componentFor(int major) {
        if (major <= 8) {
            return "jre-legacy";
        }
        if (major <= 16) {
            return major <= 15 ? "java-runtime-alpha" : "java-runtime-beta";
        }
        if (major <= 20) {
            return "java-runtime-gamma";
        }
        if (major <= 24) {
            return "java-runtime-delta";
        }
        return "java-runtime-epsilon";
    }

    /// Downloads the runtime bundle from the Mojang catalogue.
    private JavaRuntime download(String component, Path home, ProgressListener listener, BooleanSupplier cancelled)
            throws Exception {
        JsonObject platformEntry = runtimePlatformEntry(component);
        if (platformEntry == null) {
            JavaRuntime local = JavaRuntime.resolve(state.javaPath.get(), requiredMajor(component));
            if (local != null) {
                return local;
            }
            throw new IOException("找不到适用于本机的 Java 运行时: " + component);
        }
        String manifestUrl = platformEntry.getAsJsonObject("manifest").get("url").getAsString();
        JsonObject manifest = JsonParser.parseString(fetch(manifestUrl)).getAsJsonObject();
        List<FileTask> tasks = new ArrayList<>();
        for (Map.Entry<String, JsonElement> entry : manifest.getAsJsonObject("files").entrySet()) {
            JsonObject file = entry.getValue().getAsJsonObject();
            if (!"file".equals(file.has("type") ? file.get("type").getAsString() : "")) {
                continue;
            }
            JsonObject raw = file.getAsJsonObject("downloads").getAsJsonObject("raw");
            String url = raw.get("url").getAsString();
            String sha1 = raw.has("sha1") ? raw.get("sha1").getAsString() : null;
            long size = raw.has("size") ? raw.get("size").getAsLong() : -1;
            tasks.add(new FileTask(home.resolve(entry.getKey()), url, sha1, size, entry.getKey()));
        }
        if (tasks.isEmpty()) {
            throw new IOException("Java 运行时清单为空: " + component);
        }
        listener.onProgress(new com.craftlauncher.download.DownloadProgress("下载 Java 运行时", 0,
                tasks.size(), 0, -1, 0, component));
        downloader.execute("下载 Java 运行时", tasks, listener, cancelled);
        Path executable = executableIn(home);
        if (executable == null) {
            throw new IOException("Java 运行时下载完成但缺少可执行文件: " + home);
        }
        int major = JavaRuntime.majorOf(executable);
        return new JavaRuntime(executable, major);
    }

    /// Reads one component entry of the runtime catalogue.
    ///
    /// Each platform maps a component id to an array of available builds; the
    /// first entry that carries a manifest is used.
    private JsonObject runtimePlatformEntry(String component) throws IOException, InterruptedException {
        JsonObject root = JsonParser.parseString(fetch(ALL_URL)).getAsJsonObject();
        JsonObject platform = root.getAsJsonObject(platform());
        if (platform == null) {
            return null;
        }
        JsonElement componentElement = platform.get(component);
        if (componentElement == null || !componentElement.isJsonArray()) {
            return null;
        }
        for (JsonElement element : componentElement.getAsJsonArray()) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject candidate = element.getAsJsonObject();
            if (candidate.has("manifest")) {
                return candidate;
            }
        }
        return null;
    }

    /// Whether a local runtime can satisfy the requirement.
    ///
    /// Java 8 and older must be matched exactly: old launchwrappers and LWJGL
    /// builds do not start on a newer runtime.
    private static boolean isSuitable(JavaRuntime runtime, int required) {
        if (runtime == null) {
            return false;
        }
        if (runtime.major() <= 0) {
            return false;
        }
        if (required <= 0) {
            return true;
        }
        return required <= LEGACY_MAX_MAJOR ? runtime.major() == required : runtime.major() >= required;
    }

    /// Finds the Java executable inside a runtime home.
    private static Path executableIn(Path home) {
        String name = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("win")
                ? "java.exe" : "java";
        Path direct = home.resolve("bin").resolve(name);
        if (Files.isRegularFile(direct)) {
            return direct;
        }
        Path nested = home.resolve("Contents").resolve("Home").resolve("bin").resolve(name);
        if (Files.isRegularFile(nested)) {
            return nested;
        }
        return null;
    }

    /// Fetches a document using the mirror fallback chain.
    private String fetch(String url) throws IOException, InterruptedException {
        Set<String> candidates = new java.util.LinkedHashSet<>();
        String mirrored = MirrorSource.BMCLAPI.resolve(url);
        if (mirrored != null && !mirrored.isBlank()) {
            candidates.add(mirrored);
        }
        candidates.add(url);
        IOException last = null;
        for (String candidate : candidates) {
            try {
                return Http.getString(candidate);
            } catch (IOException exception) {
                last = exception;
            }
        }
        throw last == null ? new IOException("无法获取 " + url) : last;
    }
}
