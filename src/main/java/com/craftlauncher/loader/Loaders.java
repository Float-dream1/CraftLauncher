package com.craftlauncher.loader;

import com.craftlauncher.core.AppState;
import com.craftlauncher.download.DownloadProgress;
import com.craftlauncher.download.Downloader;
import com.craftlauncher.download.FileTask;
import com.craftlauncher.download.GamePaths;
import com.craftlauncher.download.ProgressListener;
import com.craftlauncher.launch.JavaRuntime;
import com.craftlauncher.launch.RuntimeInstaller;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.jar.JarFile;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/// Shared helpers used by loader installers.
public final class Loaders {
    /// Default maven repository used by Mojang libraries.
    public static final String MOJANG_MAVEN = "https://libraries.minecraft.net/";

    /// Maven Central mirror, used as fallback for old libraries.
    public static final String CENTRAL_MAVEN = "https://repo1.maven.org/maven2/";

    private Loaders() {
    }

    /// Filesystem layout of the current game directory.
    public static GamePaths paths(AppState state) {
        return new GamePaths(Path.of(state.gameDirectory.get()));
    }

    /// Directory used to cache launcher own downloads (installers, patchers).
    public static Path cacheDir(AppState state, String name) throws IOException {
        Path dir = paths(state).launcherCache().resolve(name);
        Files.createDirectories(dir);
        return dir;
    }

    /// Converts a maven coordinate into its repository path.
    public static String mavenPath(String coordinate) {
        String[] parts = coordinate.split(":");
        if (parts.length < 3) {
            return coordinate;
        }
        String group = parts[0].replace('.', '/');
        String artifact = parts[1];
        String version = parts[2];
        String classifier = parts.length > 3 ? "-" + parts[3] : "";
        return group + "/" + artifact + "/" + version + "/" + artifact + "-" + version + classifier + ".jar";
    }

    /// Writes pretty printed JSON, creating parent directories.
    public static void writeJson(Path file, JsonObject json) throws IOException {
        Path parent = file.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.writeString(file, json.toString(), StandardCharsets.UTF_8);
    }

    /// Reads a JSON file from a jar archive.
    public static JsonObject readJsonEntry(Path jar, String entryName) throws IOException {
        String body = readEntry(jar, entryName);
        if (body == null) {
            throw new IOException(jar.getFileName() + " 中缺少 " + entryName);
        }
        return JsonParser.parseString(body).getAsJsonObject();
    }

    /// Reads a text entry from a zip archive, returning `null` when absent.
    public static String readEntry(Path jar, String entryName) throws IOException {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            ZipEntry entry = zip.getEntry(entryName);
            if (entry == null) {
                return null;
            }
            try (InputStream input = zip.getInputStream(entry)) {
                return new String(input.readAllBytes(), StandardCharsets.UTF_8);
            }
        }
    }

    /// Finds a zip entry whose name ends with the given suffix.
    public static String findEntry(Path jar, String suffix) throws IOException {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            for (ZipEntry entry : java.util.Collections.list(zip.entries())) {
                if (!entry.isDirectory() && entry.getName().endsWith(suffix)) {
                    return entry.getName();
                }
            }
        }
        return null;
    }

    /// Extracts a zip entry into a file.
    public static void extractEntry(Path jar, String entryName, Path target) throws IOException {
        Path parent = target.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            ZipEntry entry = zip.getEntry(entryName);
            if (entry == null) {
                throw new IOException(jar.getFileName() + " 中缺少 " + entryName);
            }
            try (InputStream input = zip.getInputStream(entry)) {
                Files.copy(input, target, StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }

    /// Copies a file into its maven location and returns a `file:` URL.
    public static String placeLibrary(GamePaths paths, String coordinate, Path source) throws IOException {
        Path target = paths.libraryFile(mavenPath(coordinate));
        Path parent = target.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
        return target.toUri().toString();
    }

    /// Downloads one file into the launcher cache when it does not exist yet.
    public static Path cachedDownload(AppState state, String cacheName, String url, String fileName,
                                      ProgressListener listener, BooleanSupplier cancelled) throws Exception {
        Path target = cacheDir(state, cacheName).resolve(fileName);
        if (Files.isRegularFile(target)) {
            return target;
        }
        new Downloader(state.mirror.get(), state.downloadThreads.get()).execute("下载安装器",
                List.of(new FileTask(target, url, null, -1, fileName)), listener, cancelled);
        return target;
    }

    /// Resolves a Java runtime of at least the required major version, downloading one if needed.
    public static JavaRuntime runtimeFor(AppState state, int requiredMajor,
                                         ProgressListener listener, BooleanSupplier cancelled) throws Exception {
        JavaRuntime runtime = JavaRuntime.resolve(state.javaPath.get(), requiredMajor);
        if (runtime != null && runtime.major() > 0
                && (requiredMajor <= 0 || runtime.major() >= requiredMajor)) {
            return runtime;
        }
        RuntimeInstaller installer = new RuntimeInstaller(state);
        return installer.ensure(RuntimeInstaller.componentFor(Math.max(requiredMajor, 21)), listener, cancelled);
    }

    /// Runs a child process while reporting coarse progress, returning its exit code.
    public static int runProcess(List<String> command, Path workDir, Path logFile, int expectedSeconds,
                                 String stage, ProgressListener listener, BooleanSupplier cancelled)
            throws IOException, InterruptedException {
        Path parent = logFile.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.directory(workDir.toFile());
        builder.redirectErrorStream(true);
        builder.redirectOutput(ProcessBuilder.Redirect.appendTo(logFile.toFile()));
        Process process = builder.start();
        long started = System.nanoTime();
        int tick = 0;
        while (process.isAlive()) {
            if (cancelled.getAsBoolean()) {
                process.destroyForcibly();
                throw new java.util.concurrent.CancellationException("已取消");
            }
            Thread.sleep(400);
            long elapsedSeconds = (System.nanoTime() - started) / 1_000_000_000L;
            tick = (int) Math.min(elapsedSeconds, Math.max(1, expectedSeconds - 1));
            listener.onProgress(new DownloadProgress(stage, tick, expectedSeconds, 0, -1, 0,
                    process.isAlive() ? "等待安装器完成…" : "安装器已退出"));
        }
        listener.onProgress(new DownloadProgress(stage, expectedSeconds, expectedSeconds, 0, -1, 0, "完成"));
        return process.exitValue();
    }

    /// Builds tasks for a maven library array, honoring per-entry repository URLs.
    public static List<FileTask> mavenTasks(GamePaths paths, JsonArray libraries) {
        List<FileTask> tasks = new ArrayList<>();
        if (libraries == null) {
            return tasks;
        }
        for (JsonElement element : libraries) {
            JsonObject library = element.getAsJsonObject();
            if (!library.has("name")) {
                continue;
            }
            String coordinate = library.get("name").getAsString();
            String path = mavenPath(coordinate);
            String base = library.has("url") ? library.get("url").getAsString() : MOJANG_MAVEN;
            String sha1 = library.has("sha1") ? library.get("sha1").getAsString() : null;
            long size = library.has("size") && !library.get("size").isJsonNull()
                    ? library.get("size").getAsLong() : -1;
            tasks.add(new FileTask(paths.libraryFile(path), base + path, sha1, size, path));
        }
        return tasks;
    }

    /// Ensures the vanilla parent version is installed.
    public static void ensureVanilla(com.craftlauncher.download.DownloadService downloads, String mcVersion,
                                     ProgressListener listener, BooleanSupplier cancelled) throws Exception {
        if (!downloads.isInstalled(mcVersion)) {
            downloads.install(mcVersion, listener, cancelled);
        }
    }

    /// Extracts the file name from a URL.
    public static String fileName(String url) {
        int slash = url.lastIndexOf('/');
        return slash >= 0 && slash + 1 < url.length() ? url.substring(slash + 1) : "file";
    }

    /// JVM flags that pass the current HTTP proxy down to installer subprocesses.
    ///
    /// Forge/NeoForge installers download metadata themselves with their own JVM,
    /// so the proxy discovered through the system settings has to be forwarded
    /// explicitly as `-Dhttp.proxyHost`/`-Dhttps.proxyHost` style properties.
    ///
    /// @return extra JVM arguments, empty when no proxy is configured
    public static List<String> proxyJvmArgs() {
        List<String> arguments = new ArrayList<>();
        boolean enabled = "true".equalsIgnoreCase(System.getProperty("java.net.useSystemProxies"));
        if (!enabled) {
            return arguments;
        }
        try {
            java.net.ProxySelector selector = java.net.ProxySelector.getDefault();
            if (selector == null) {
                return arguments;
            }
            for (java.net.Proxy proxy : selector.select(new java.net.URI("https://launchermeta.mojang.com/"))) {
                if (proxy.type() != java.net.Proxy.Type.HTTP
                        || !(proxy.address() instanceof java.net.InetSocketAddress address)) {
                    continue;
                }
                String host = address.getHostString();
                String port = Integer.toString(address.getPort());
                arguments.add("-Dhttp.proxyHost=" + host);
                arguments.add("-Dhttp.proxyPort=" + port);
                arguments.add("-Dhttps.proxyHost=" + host);
                arguments.add("-Dhttps.proxyPort=" + port);
                arguments.add("-Djava.net.useSystemProxies=true");
                break;
            }
        } catch (RuntimeException | java.net.URISyntaxException ignored) {
            // Ignore: direct access remains available as a fallback.
        }
        return arguments;
    }
}
