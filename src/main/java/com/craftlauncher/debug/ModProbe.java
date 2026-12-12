package com.craftlauncher.debug;

import com.craftlauncher.mod.ModDependencies;
import com.craftlauncher.mod.ModEntry;
import com.craftlauncher.mod.ModFileInfo;
import com.craftlauncher.mod.ModProject;
import com.craftlauncher.mod.ModUpdates;
import com.craftlauncher.mod.ModVersionInfo;
import com.craftlauncher.mod.ModrinthClient;
import com.craftlauncher.mod.Mods;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/// Headless self tests for mod management, Modrinth download and dependency repair.
///
/// Enabled with `CRAFT_SELFTEST_MODS=1` (install/toggle/delete) and
/// `CRAFT_SELFTEST_MODDEPS=1` (dependency detection and automatic install). Both
/// probes work on throwaway instance directories under `build/` and print a single
/// `PASS`/`FAIL` line so they can be used from a script.
public final class ModProbe {
    /// Minecraft version used for the search facets.
    private static final String GAME_VERSION = "1.21.4";

    /// Loader category used for the search facets.
    private static final String LOADER = "fabric";

    /// Creates the probe.
    public ModProbe() {
    }

    /// Runs the probe.
    ///
    /// @return `0` on success, `1` on failure
    public int run() {
        Path base = Path.of("build", "selftest-mods");
        try {
            deleteRecursively(base);
            Files.createDirectories(base);
            Mods mods = new Mods(base);
            ModrinthClient client = new ModrinthClient();

            System.out.println("[mods] 搜索 Modrinth: sodium (" + GAME_VERSION + " / " + LOADER + ")");
            List<ModProject> projects = client.search("sodium", GAME_VERSION, LOADER);
            System.out.println("[mods] 结果数=" + projects.size());
            if (projects.isEmpty()) {
                return fail("没有搜索到任何项目");
            }
            ModProject project = projects.stream()
                    .filter(candidate -> "sodium".equalsIgnoreCase(candidate.slug()))
                    .findFirst()
                    .orElse(projects.get(0));
            System.out.println("[mods] 项目=" + project.slug() + " 下载量=" + project.downloads());

            List<ModFileInfo> files = client.files(project, GAME_VERSION, LOADER);
            ModFileInfo file = files.stream().filter(ModFileInfo::downloadable).findFirst().orElse(null);
            if (file == null) {
                return fail("没有找到可下载的文件");
            }
            System.out.println("[mods] 文件=" + file.fileName() + " 大小=" + file.size());

            Path target = mods.install(file.fileName(), file.downloadUrl());
            long bytes = Files.size(target);
            if (bytes <= 0) {
                return fail("下载的文件为空: " + target);
            }
            System.out.println("[mods] 已下载 " + target.getFileName() + " (" + bytes + " 字节)");
            checkMetadata(mods);

            ModEntry entry = mods.list().get(0);
            mods.setEnabled(entry, false);
            ModEntry disabled = mods.list().get(0);
            if (disabled.enabled() || !disabled.fileName().endsWith(Mods.DISABLED_SUFFIX)) {
                return fail("禁用没有重命名文件");
            }
            System.out.println("[mods] 已禁用 " + disabled.fileName());

            mods.setEnabled(disabled, true);
            ModEntry enabled = mods.list().get(0);
            if (!enabled.enabled()) {
                return fail("启用没有恢复文件");
            }
            System.out.println("[mods] 已启用 " + enabled.fileName());

            mods.delete(enabled);
            if (!mods.list().isEmpty()) {
                return fail("删除后列表不为空");
            }
            System.out.println("[mods] 已删除，目录已清空");
            System.out.println("[mods] PASS");
            return 0;
        } catch (Exception exception) {
            exception.printStackTrace();
            return fail(exception.getClass().getSimpleName() + ": " + exception.getMessage());
        }
    }

    /// Downloads demo mods into an instance directory for previews.
    ///
    /// Used by `CRAFT_MODS_INSTALL=<slug,slug,…>` so screenshots can show a
    /// populated mod list; it reuses the production search and install path.
    ///
    /// @param instanceDirectory instance directory that owns the `mods/` folder
    /// @param queries           comma separated project slugs
    /// @return `0` when at least one mod was installed
    public int installDemoMods(Path instanceDirectory, String queries) {
        Mods mods = new Mods(instanceDirectory);
        ModrinthClient client = new ModrinthClient();
        int installed = 0;
        for (String query : queries.split(",")) {
            String slug = query.trim();
            if (slug.isEmpty()) {
                continue;
            }
            try {
                List<ModProject> projects = client.search(slug, GAME_VERSION, LOADER);
                ModProject project = projects.stream()
                        .filter(candidate -> slug.equalsIgnoreCase(candidate.slug()))
                        .findFirst()
                        .orElse(projects.isEmpty() ? null : projects.get(0));
                if (project == null) {
                    System.out.println("[mods] 跳过 " + slug + "（无结果）");
                    continue;
                }
                List<ModFileInfo> files = client.files(project, GAME_VERSION, LOADER);
                ModFileInfo file = files.stream().filter(ModFileInfo::downloadable).findFirst().orElse(null);
                if (file == null) {
                    System.out.println("[mods] 跳过 " + slug + "（无兼容文件）");
                    continue;
                }
                Path target = mods.install(file.fileName(), file.downloadUrl());
                System.out.println("[mods] 已安装 " + target.getFileName());
                installed++;
            } catch (Exception exception) {
                System.out.println("[mods] 安装 " + slug + " 失败: " + exception.getMessage());
            }
        }
        System.out.println("[mods] 预览模组安装完成，共 " + installed + " 个 → " + mods.modsDir());
        return installed > 0 ? 0 : 1;
    }

    /// Runs the dependency probe.
    ///
    /// Installs a mod that requires a companion mod (Iris needs Sodium), checks that
    /// the launcher detects the missing dependency and then lets it auto-install.
    ///
    /// @return `0` on success, `1` on failure
    public int runDependencies() {
        Path instance = Path.of("build", "selftest-deps");
        try {
            deleteRecursively(instance);
            Files.createDirectories(instance);
            Mods mods = new Mods(instance);
            ModrinthClient client = new ModrinthClient();
            ModDependencies dependencies = new ModDependencies();

            System.out.println("[deps] 搜索 iris (" + GAME_VERSION + " / " + LOADER + ")");
            ModProject project = client.search("iris", GAME_VERSION, LOADER).stream()
                    .filter(candidate -> "iris".equalsIgnoreCase(candidate.slug()))
                    .findFirst()
                    .orElse(null);
            if (project == null) {
                return fail("没有找到 iris 项目");
            }
            List<ModFileInfo> files = client.files(project, GAME_VERSION, LOADER);
            ModFileInfo file = files.stream().filter(ModFileInfo::downloadable).findFirst().orElse(null);
            if (file == null) {
                return fail("iris 没有可下载的文件");
            }
            mods.install(file.fileName(), file.downloadUrl());
            System.out.println("[deps] 已安装 " + file.fileName());

            ModDependencies.Report report = dependencies.check(mods, GAME_VERSION, LOADER);
            System.out.println("[deps] 检查结果: 已识别=" + report.identified() + " 未知=" + report.unknownFiles()
                    + " 缺失=" + report.missing().size());
            for (ModDependencies.Missing missing : report.missing()) {
                System.out.println("[deps] 缺失 " + missing.displayName() + " " + missing.displayVersion());
            }
            if (report.healthy()) {
                return fail("Iris 的 Sodium 依赖没有被检测出来");
            }

            int installed = dependencies.installMissing(mods, GAME_VERSION, LOADER,
                    line -> System.out.println("[deps] 自动安装 " + line));
            System.out.println("[deps] 自动补装数量=" + installed);
            ModDependencies.Report after = dependencies.check(mods, GAME_VERSION, LOADER);
            System.out.println("[deps] 补装后缺失=" + after.missing().size() + " 模组数=" + after.totalFiles());
            if (!after.healthy() || installed == 0) {
                return fail("依赖补装后仍未满足");
            }
            System.out.println("[deps] PASS");
            return 0;
        } catch (Exception exception) {
            exception.printStackTrace();
            return fail(exception.getClass().getSimpleName() + ": " + exception.getMessage());
        }
    }

    /// Runs the update probe.
    ///
    /// Installs an old Sodium build, verifies that the launcher reports it as
    /// updatable and that the one-click update replaces it with the latest build.
    ///
    /// @return `0` on success, `1` on failure
    public int runUpdates() {
        Path instance = Path.of("build", "selftest-updates");
        try {
            deleteRecursively(instance);
            Files.createDirectories(instance);
            Mods mods = new Mods(instance);
            ModrinthClient client = new ModrinthClient();
            ModUpdates updates = new ModUpdates();

            ModProject project = client.search("sodium", GAME_VERSION, LOADER).stream()
                    .filter(candidate -> "sodium".equalsIgnoreCase(candidate.slug()))
                    .findFirst()
                    .orElse(null);
            if (project == null) {
                return fail("没有找到 sodium 项目");
            }
            List<ModVersionInfo> all = client.allVersions(project.id());
            ModVersionInfo old = all.stream()
                    .filter(info -> info.versionLabel().contains(GAME_VERSION))
                    .reduce((first, second) -> second)
                    .orElse(null);
            if (old == null) {
                return fail("没有找到包含 " + GAME_VERSION + " 的历史版本");
            }
            System.out.println("[updates] 候选版本数=" + all.size() + " 已安装旧版本=" + old.versionLabel());
            mods.install(old.fileName(), old.downloadUrl());

            ModUpdates.Report report = updates.check(mods, GAME_VERSION, LOADER);
            System.out.println("[updates] 检测到更新=" + report.count() + " 检查=" + report.checked());
            for (ModUpdates.Update update : report.updates()) {
                System.out.println("[updates] " + update.name() + ": "
                        + update.currentLabel() + " → " + update.latestLabel());
            }
            if (report.upToDate()) {
                return fail("没有检测到可用更新");
            }

            int updated = updates.updateAll(mods, report);
            System.out.println("[updates] 一键更新数量=" + updated + " 目录文件数=" + mods.list().size());
            ModUpdates.Report after = updates.check(mods, GAME_VERSION, LOADER);
            System.out.println("[updates] 更新后仍有更新=" + after.count());
            if (updated == 0 || !after.upToDate()) {
                return fail("更新后仍有可更新项");
            }
            System.out.println("[updates] PASS");
            return 0;
        } catch (Exception exception) {
            exception.printStackTrace();
            return fail(exception.getClass().getSimpleName() + ": " + exception.getMessage());
        }
    }

    /// Reads the downloaded jar and prints the parsed metadata.
    private static void checkMetadata(Mods mods) {
        List<ModEntry> entries = mods.list();
        if (entries.size() != 1) {
            System.out.println("[mods] 警告: 目录中有 " + entries.size() + " 个文件");
            return;
        }
        ModEntry entry = entries.get(0);
        System.out.println("[mods] 元数据 名称=" + entry.displayName() + " 版本=" + entry.version()
                + " 加载器=" + entry.loaderHint() + " 启用=" + entry.enabled());
    }

    /// Prints a failure message.
    private static int fail(String message) {
        System.out.println("[mods] FAIL " + message);
        return 1;
    }

    /// Removes a directory tree, ignoring missing entries.
    private static void deleteRecursively(Path root) throws java.io.IOException {
        if (!Files.exists(root)) {
            return;
        }
        try (Stream<Path> stream = Files.walk(root)) {
            for (Path path : stream.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        }
    }
}
