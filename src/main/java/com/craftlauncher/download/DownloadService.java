package com.craftlauncher.download;

import com.craftlauncher.core.AppState;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;

/// High level install, verify and repair operations backed by Mojang metadata.
///
/// Metadata is fetched from the preferred mirror first and falls back to the
/// official servers. File transfers use {@link Downloader}, which applies the
/// same fallback per file.
///
/// Versions that declare `inheritsFrom` (mod loader profiles) are resolved
/// against their parents by {@link VersionResolution}.
public final class DownloadService {
    /// Version manifest URL (Mojang official; mirrors rewrite it).
    private static final String MANIFEST_URL = "https://launchermeta.mojang.com/mc/game/version_manifest_v2.json";

    /// Network base address of asset objects.
    private static final String ASSET_BASE = "https://resources.download.minecraft.net/";

    /// Maximum number of problems kept in a verification report.
    private static final int PROBLEM_LIMIT = 20;

    /// Maximum supported `inheritsFrom` chain length.
    private static final int MAX_INHERIT_DEPTH = 10;

    private final AppState state;
    private final Map<String, VersionDetails> detailsCache = new ConcurrentHashMap<>();
    private volatile VersionManifest manifest;

    /// Creates a service bound to the launcher state.
    ///
    /// @param state launcher state; the game directory, mirror and thread count are read from it
    public DownloadService(AppState state) {
        this.state = state;
    }

    /// Filesystem layout currently configured by the state.
    public GamePaths paths() {
        return new GamePaths(Path.of(state.gameDirectory.get()));
    }

    /// Preferred mirror currently configured by the state.
    public MirrorSource mirror() {
        return state.mirror.get();
    }

    /// Loads the version manifest, optionally forcing a refresh.
    ///
    /// @param refresh whether cached metadata should be bypassed
    /// @return parsed manifest
    /// @throws IOException when no source could be reached
    public VersionManifest manifest(boolean refresh) throws IOException, InterruptedException {
        VersionManifest cached = manifest;
        if (!refresh && cached != null) {
            return cached;
        }
        String body = fetchText(MANIFEST_URL);
        VersionManifest parsed = VersionManifest.parse(body);
        manifest = parsed;
        return parsed;
    }

    /// Loads and caches the details of one version from the network.
    ///
    /// @param summary manifest entry
    /// @return parsed version details
    /// @throws IOException when the metadata cannot be fetched
    public VersionDetails details(VersionSummary summary) throws IOException, InterruptedException {
        VersionDetails cached = detailsCache.get(summary.id());
        if (cached != null) {
            return cached;
        }
        String body = fetchText(summary.url());
        VersionDetails parsed = VersionDetails.parse(body);
        detailsCache.put(summary.id(), parsed);
        return parsed;
    }

    /// Whether a version appears to be fully installed.
    ///
    /// @param versionId version id, e.g. `1.21.4` or `1.20.1-forge-47.4.28`
    public boolean isInstalled(String versionId) {
        try {
            VersionResolution resolution = localResolution(versionId);
            return resolution.clientJar() != null && Files.isRegularFile(resolution.clientJar());
        } catch (IOException exception) {
            return false;
        }
    }

    /// Parses the locally installed version JSON, without touching the network.
    ///
    /// @param versionId installed version id
    /// @return parsed (unmerged) details
    /// @throws IOException when the local metadata is missing or unreadable
    public VersionDetails localDetails(String versionId) throws IOException {
        return VersionDetails.parse(Files.readString(paths().versionJson(versionId), StandardCharsets.UTF_8));
    }

    /// Resolves a version and all of its parents from local files only.
    ///
    /// @param versionId installed version id
    /// @return resolved metadata
    /// @throws IOException when any document of the chain is missing
    public VersionResolution localResolution(String versionId) throws IOException {
        GamePaths paths = paths();
        List<VersionDetails> chain = new ArrayList<>();
        String current = versionId;
        int depth = 0;
        while (current != null && depth++ < MAX_INHERIT_DEPTH) {
            Path json = paths.versionJson(current);
            if (!Files.isRegularFile(json)) {
                throw new IOException("缺少版本信息 " + json.getFileName());
            }
            VersionDetails parsed = VersionDetails.parse(Files.readString(json, StandardCharsets.UTF_8));
            chain.add(parsed);
            current = parsed.inheritsFrom();
        }
        if (current != null) {
            throw new IOException("版本继承层级过深: " + versionId);
        }
        VersionDetails merged = chain.get(chain.size() - 1);
        for (int index = chain.size() - 2; index >= 0; index--) {
            merged = VersionDetails.merge(chain.get(index), merged);
        }
        String rootVersionId = chain.get(chain.size() - 1).id();
        Path patched = paths.clientJar(versionId);
        Path rootJar = paths.clientJar(rootVersionId);
        if (!Files.isRegularFile(patched) && isBootstrapLauncher(merged.mainClass())
                && Files.isRegularFile(rootJar)) {
            // Forge/NeoForge pass `-DignoreList=client-extra,${version_name}.jar`, so the
            // installed version needs its own copy of the vanilla client jar ("client-extra").
            Files.createDirectories(patched.getParent());
            Files.copy(rootJar, patched, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        Path clientJar = Files.isRegularFile(patched) ? patched : rootJar;
        return new VersionResolution(versionId, rootVersionId, merged, clientJar);
    }

    /// Whether the main class is a Forge/NeoForge bootstraplauncher.
    private static boolean isBootstrapLauncher(String mainClass) {
        return mainClass != null && mainClass.contains("bootstraplauncher");
    }

    /// Resolves a version, downloading missing version documents of the chain.
    ///
    /// @param versionId version to resolve
    /// @param listener progress receiver
    /// @param cancelled polled to support cancellation
    /// @return resolved metadata
    /// @throws Exception when metadata cannot be obtained
    public VersionResolution prepareResolution(String versionId, ProgressListener listener, BooleanSupplier cancelled)
            throws Exception {
        VersionManifest versions = manifest(false);
        GamePaths paths = paths();
        String current = versionId;
        int depth = 0;
        while (current != null && depth++ < MAX_INHERIT_DEPTH) {
            Path json = paths.versionJson(current);
            if (!Files.isRegularFile(json)) {
                VersionSummary summary = versions.find(current);
                if (summary == null) {
                    throw new IllegalArgumentException("未知版本: " + current);
                }
                newDownloader().execute("下载版本信息", List.of(jsonTask(summary)), listener, cancelled);
            }
            current = VersionDetails.parse(Files.readString(json, StandardCharsets.UTF_8)).inheritsFrom();
        }
        if (current != null) {
            throw new IOException("版本继承层级过深: " + versionId);
        }
        return localResolution(versionId);
    }

    /// Parses the local asset index of a resolved version, or returns `null` when absent.
    ///
    /// @param versionId installed version id
    /// @return parsed asset index, or `null`
    /// @throws IOException when the index exists but cannot be read
    public AssetIndex localAssetIndex(String versionId) throws IOException {
        VersionResolution resolution = localResolution(versionId);
        VersionDetails details = resolution.details();
        if (details.assetIndexId() == null) {
            return null;
        }
        Path index = paths().assetIndex(details.assetIndexId());
        if (!Files.isRegularFile(index)) {
            return null;
        }
        return AssetIndexParser.parseIndex(Files.readString(index, StandardCharsets.UTF_8));
    }

    /// Installs a version: metadata chain, client jar, libraries, log config and assets.
    ///
    /// @param versionId version to install
    /// @param listener progress receiver
    /// @param cancelled polled to support cancellation
    /// @return installation summary
    /// @throws Exception when metadata or any file cannot be obtained
    public InstallReport install(String versionId, ProgressListener listener, BooleanSupplier cancelled)
            throws Exception {
        VersionResolution resolution = prepareResolution(versionId, listener, cancelled);
        List<FileTask> files = filesOf(resolution);
        DownloadResult result = newDownloader().execute("下载游戏文件", files, listener, cancelled);
        return new InstallReport(versionId, files.size(), result.downloaded());
    }

    /// Checks an installed version without downloading anything.
    ///
    /// @param versionId version to check
    /// @param listener progress receiver
    /// @param cancelled polled to support cancellation
    /// @return verification report
    /// @throws Exception when the local metadata cannot be read
    public VerifyReport verify(String versionId, ProgressListener listener, BooleanSupplier cancelled) throws Exception {
        VersionResolution resolution;
        try {
            resolution = localResolution(versionId);
        } catch (IOException exception) {
            return new VerifyReport(versionId, 0, 1, 0, List.of(exception.getMessage()));
        }
        return check(versionId, expectedFiles(resolution), listener, cancelled);
    }

    /// Repairs an installation: fetches metadata, then only missing or corrupt files.
    ///
    /// @param versionId version to repair
    /// @param listener progress receiver
    /// @param cancelled polled to support cancellation
    /// @return report describing what was still missing before the repair
    /// @throws Exception when metadata or files cannot be obtained
    public VerifyReport repair(String versionId, ProgressListener listener, BooleanSupplier cancelled) throws Exception {
        VersionResolution resolution = prepareResolution(versionId, listener, cancelled);
        List<FileTask> expected = expectedFiles(resolution);
        VerifyReport before = check(versionId, expected, listener, cancelled);
        if (!before.healthy()) {
            newDownloader().execute("补全游戏文件", expected, listener, cancelled);
        }
        return before;
    }

    /// Builds a task list for every file a resolved version needs, including metadata.
    private List<FileTask> expectedFiles(VersionResolution resolution) throws Exception {
        List<FileTask> tasks = new ArrayList<>(filesOf(resolution));
        VersionDetails details = resolution.details();
        if (details.assetIndex() != null && details.assetIndexId() != null) {
            tasks.add(new FileTask(paths().assetIndex(details.assetIndexId()), details.assetIndex().url(),
                    details.assetIndex().sha1(), details.assetIndex().size(),
                    details.assetIndexId() + ".json"));
        }
        return tasks;
    }

    /// Builds the download task for the version JSON itself.
    private FileTask jsonTask(VersionSummary summary) {
        return new FileTask(paths().versionJson(summary.id()), summary.url(),
                summary.sha1(), summary.size(), summary.id() + ".json");
    }

    /// Builds tasks for the client jar, libraries, log config and assets.
    private List<FileTask> filesOf(VersionResolution resolution) throws Exception {
        GamePaths paths = paths();
        VersionDetails details = resolution.details();
        List<FileTask> tasks = new ArrayList<>();
        Path rootJar = paths.clientJar(resolution.rootVersionId());
        if (details.client() != null) {
            tasks.add(new FileTask(rootJar, details.client().url(),
                    details.client().sha1(), details.client().size(), resolution.rootVersionId() + ".jar"));
        }
        Path clientJar = resolution.clientJar();
        if (clientJar != null && !clientJar.equals(rootJar) && Files.isRegularFile(clientJar)) {
            // Loader versions that patch the client jar (OptiFine) keep their own copy.
            tasks.add(new FileTask(clientJar, clientJar.toUri().toString(), null, -1,
                    clientJar.getFileName().toString()));
        }
        for (LibraryArtifact library : details.libraries()) {
            tasks.add(new FileTask(paths.libraryFile(library.path()), library.url(),
                    library.sha1(), library.size(), library.path()));
        }
        for (NativeArtifact nativeArtifact : details.natives()) {
            tasks.add(new FileTask(paths.libraryFile(nativeArtifact.path()), nativeArtifact.url(),
                    nativeArtifact.sha1(), nativeArtifact.size(), nativeArtifact.path()));
        }
        if (details.loggingConfig() != null) {
            String fileName = fileNameOf(details.loggingConfig().url());
            tasks.add(new FileTask(paths.loggingConfig(fileName), details.loggingConfig().url(),
                    details.loggingConfig().sha1(), details.loggingConfig().size(), fileName));
        }
        tasks.addAll(assetTasks(details));
        return tasks;
    }

    /// Builds tasks for every asset object of a version.
    private List<FileTask> assetTasks(VersionDetails details) throws Exception {
        if (details.assetIndexId() == null || details.assetIndex() == null) {
            return List.of();
        }
        GamePaths paths = paths();
        Path index = paths.assetIndex(details.assetIndexId());
        if (!Files.isRegularFile(index)) {
            newDownloader().execute("下载资源索引", List.of(new FileTask(index,
                    details.assetIndex().url(), details.assetIndex().sha1(),
                    details.assetIndex().size(), details.assetIndexId() + ".json")),
                    progress -> { }, () -> false);
        }
        Map<String, AssetObject> objects = AssetIndexParser.parse(Files.readString(index, StandardCharsets.UTF_8));
        Map<String, AssetObject> unique = new LinkedHashMap<>();
        for (AssetObject object : objects.values()) {
            unique.putIfAbsent(object.hash(), object);
        }
        List<FileTask> tasks = new ArrayList<>(unique.size());
        for (AssetObject object : unique.values()) {
            String url = ASSET_BASE + object.hash().substring(0, 2) + "/" + object.hash();
            tasks.add(new FileTask(paths.assetObject(object.hash()), url, object.hash(),
                    object.size(), "assets/" + object.hash().substring(0, 8)));
        }
        return tasks;
    }

    /// Compares expected files against the filesystem.
    private VerifyReport check(String versionId, List<FileTask> expected,
                               ProgressListener listener, BooleanSupplier cancelled) {
        int missing = 0;
        long missingBytes = 0;
        List<String> problems = new ArrayList<>();
        int done = 0;
        for (FileTask task : expected) {
            if (cancelled.getAsBoolean()) {
                throw new java.util.concurrent.CancellationException("已取消");
            }
            done++;
            boolean valid = Sha1.matches(task.target(), task.sha1());
            if (!valid) {
                missing++;
                missingBytes += Math.max(0, task.size());
                if (problems.size() < PROBLEM_LIMIT) {
                    problems.add(task.label());
                }
            }
            if (done == expected.size() || done % 64 == 0) {
                listener.onProgress(new DownloadProgress("校验文件", done, expected.size(),
                        0, missingBytes, 0, task.label()));
            }
        }
        return new VerifyReport(versionId, expected.size(), missing, missingBytes,
                List.copyOf(problems));
    }

    /// Creates a downloader configured from the current state.
    private Downloader newDownloader() {
        return new Downloader(mirror(), state.downloadThreads.get());
    }

    /// Fetches a text document using the mirror fallback chain.
    private String fetchText(String officialUrl) throws IOException, InterruptedException {
        List<String> candidates = new ArrayList<>(2);
        String mirrored = mirror().resolve(officialUrl);
        if (mirrored != null && !mirrored.isBlank()) {
            candidates.add(mirrored);
        }
        if (!candidates.contains(officialUrl)) {
            candidates.add(officialUrl);
        }
        IOException last = null;
        for (String candidate : candidates) {
            try {
                return Http.getString(candidate);
            } catch (IOException exception) {
                last = exception;
            }
        }
        throw last == null ? new IOException("无法获取 " + officialUrl) : last;
    }

    /// Extracts the file name of a download URL.
    private static String fileNameOf(String url) {
        int slash = url.lastIndexOf('/');
        return slash >= 0 && slash + 1 < url.length() ? url.substring(slash + 1) : "config";
    }
}
