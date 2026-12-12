package com.craftlauncher.screen;

import com.craftlauncher.App;
import com.craftlauncher.core.ScreenId;
import com.craftlauncher.download.VersionResolution;
import com.craftlauncher.model.GameVersion;
import com.craftlauncher.mod.ModDependencies;
import com.craftlauncher.mod.ModEntry;
import com.craftlauncher.mod.ModFileInfo;
import com.craftlauncher.mod.ModProject;
import com.craftlauncher.mod.ModUpdates;
import com.craftlauncher.mod.ModrinthClient;
import com.craftlauncher.mod.Mods;
import com.craftlauncher.ui.MButton;
import com.craftlauncher.ui.MSwitch;
import com.craftlauncher.ui.Segmented;
import com.craftlauncher.ui.Ui;
import java.awt.Desktop;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

/// Mod management: local mods of one isolated instance plus Modrinth search.
///
/// Each instance keeps its own `<instanceDir>/mods` folder, so the screen always
/// works on the selected instance. The search tab downloads the newest file that
/// matches the selected instance's Minecraft version and loader, then installs the
/// required Modrinth dependencies automatically; disabled mods are shown with a
/// switch instead of being hidden so they can be re-enabled at any time.
public final class ModsScreen extends Screen {
    /// Maximum number of search results that are rendered at once.
    private static final int RESULT_LIMIT = 20;

    private final VBox listHost = new VBox(10);
    private final Label status = new Label();
    private final Segmented tabs = new Segmented("已安装", "下载模组").compact();
    private final ComboBox<String> instanceBox = new ComboBox<>();
    private final TextField searchField = new TextField();
    private final Map<String, String> mcVersionCache = new HashMap<>();
    private final ModrinthClient modrinth = new ModrinthClient();
    private final ModUpdates updates = new ModUpdates();
    private final ModDependencies dependencies = new ModDependencies();
    private final HBox searchTools;

    /// Creates the mod screen.
    ///
    /// @param app application shell
    public ModsScreen(App app) {
        super(app);
        this.searchTools = new HBox(10);
    }

    /// The destination this screen belongs to.
    @Override
    public ScreenId id() {
        return ScreenId.MODS;
    }

    /// Version id of the selected instance.
    ///
    /// @return instance id, or an empty string when nothing is selected
    private String instanceId() {
        String value = instanceBox.getValue();
        return value == null ? "" : value;
    }

    /// Mod service bound to the selected instance.
    ///
    /// @return instance scoped mod service
    private Mods mods() {
        return app.mods(instanceId());
    }

    /// Mods folder of the selected instance.
    ///
    /// @return `<instanceDir>/mods`
    private Path modsDirectory() {
        return app.instanceMods(instanceId());
    }

    /// Builds the screen content from the current state.
    @Override
    public Node build() {
        VBox page = page();

        instanceBox.getStyleClass().add("combo-box");
        instanceBox.setPrefWidth(260);
        instanceBox.setMaxWidth(260);
        List<String> instances = app.state().versions.stream()
                .map(GameVersion::gameVersion)
                .distinct()
                .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        instanceBox.getItems().setAll(instances);
        if (!instances.isEmpty()) {
            GameVersion selected = app.state().selectedVersion.get();
            if (selected != null && instances.contains(selected.gameVersion())) {
                instanceBox.setValue(selected.gameVersion());
            } else {
                instanceBox.setValue(instances.get(0));
            }
        }
        instanceBox.valueProperty().addListener((observable, oldValue, newValue) -> {
            // Instances are isolated: switching instance switches the mod folder too.
            mcVersionCache.clear();
            if ("下载模组".equals(tabs.selected())) {
                search();
            } else {
                rebuildInstalled();
            }
        });

        HBox instanceRow = new HBox(12,
                Ui.label("游戏实例", "field-label"),
                instanceBox,
                Ui.hSpacer(),
                MButton.outlined("检查更新", "update").onAction(this::checkUpdates),
                MButton.outlined("检查依赖", "verified").onAction(this::checkDependencies),
                MButton.outlined("导入本地模组", "upload").onAction(this::importLocal),
                MButton.outlined("打开模组文件夹", "folder_open").onAction(this::openFolder),
                MButton.icon("refresh", MButton.Variant.TEXT).onAction(this::refresh));
        instanceRow.setAlignment(Pos.CENTER_LEFT);

        StackPane searchBox = createSearchBox();
        searchTools.getChildren().setAll(searchBox,
                MButton.filled("搜索", "search").onAction(this::search));
        searchTools.setAlignment(Pos.CENTER_LEFT);

        tabs.onChange(label -> {
            boolean installed = "已安装".equals(label);
            searchTools.setVisible(!installed);
            searchTools.setManaged(!installed);
            refresh();
        });
        searchField.setOnAction(event -> search());

        HBox tabsRow = new HBox(12, tabs, searchTools);
        tabsRow.setAlignment(Pos.CENTER_LEFT);

        status.getStyleClass().add("caption");

        page.getChildren().addAll(instanceRow, tabsRow, listHost, status);

        String presetInstance = System.getenv("CRAFT_MODS_INSTANCE");
        if (presetInstance != null && !presetInstance.isBlank() && instances.contains(presetInstance.trim())) {
            instanceBox.setValue(presetInstance.trim());
        }

        String presetTab = System.getenv("CRAFT_MODS_TAB");
        String presetQuery = System.getenv("CRAFT_MODS_QUERY");
        if (presetTab != null && presetTab.equalsIgnoreCase("search")) {
            tabs.select("下载模组");
            searchTools.setVisible(true);
            searchTools.setManaged(true);
        }
        if (presetQuery != null && !presetQuery.isBlank()) {
            searchField.setText(presetQuery.trim());
            Platform.runLater(this::search);
        } else if ("下载模组".equals(tabs.selected())) {
            showSearchPrompt();
        } else {
            refresh();
        }
        if ("1".equals(System.getenv("CRAFT_MODS_DEPS"))) {
            Platform.runLater(this::checkDependencies);
        }
        if ("1".equals(System.getenv("CRAFT_MODS_UPDATE"))) {
            Platform.runLater(this::checkUpdates);
        }
        return Ui.page(page);
    }

    /// Builds the search field with the embedded magnifier icon.
    private StackPane createSearchBox() {
        searchField.getStyleClass().addAll("text-field", "search-input");
        searchField.setPromptText("搜索模组名称");
        StackPane box = new StackPane(Ui.icon("search", 18), searchField);
        box.getStyleClass().add("search-box");
        box.setPrefWidth(320);
        box.setMaxWidth(320);
        StackPane.setAlignment(box.getChildren().get(0), Pos.CENTER_LEFT);
        StackPane.setMargin(box.getChildren().get(0), new Insets(0, 0, 0, 16));
        return box;
    }

    /// Reloads the list of the currently selected tab.
    private void refresh() {
        if ("下载模组".equals(tabs.selected())) {
            if (listHost.getChildren().isEmpty()) {
                showSearchPrompt();
            }
        } else {
            rebuildInstalled();
        }
    }

    /// Renders the installed mods.
    private void rebuildInstalled() {
        listHost.getChildren().clear();
        List<ModEntry> entries = mods().list();
        Path directory = modsDirectory();
        if (entries.isEmpty()) {
            Label empty = Ui.label("还没有安装模组。可以在「下载模组」中搜索，或把 .jar 文件导入后重启游戏。", "empty-state");
            listHost.getChildren().add(empty);
        } else {
            for (ModEntry entry : entries) {
                listHost.getChildren().add(installedCard(entry));
            }
        }
        long enabled = entries.stream().filter(ModEntry::enabled).count();
        status.setText("共 " + entries.size() + " 个模组，已启用 " + enabled + " 个 · 目录 " + directory);
    }

    /// Renders a single installed mod row.
    private Node installedCard(ModEntry entry) {
        StackPane tile = accentTile(initialOf(entry.displayName()), entry.accent(), 44, "version-avatar");
        HBox nameRow = new HBox(8, Ui.label(entry.displayName(), "row-title"));
        if (!entry.version().isBlank()) {
            nameRow.getChildren().add(Ui.chip(entry.version()));
        }
        nameRow.getChildren().add(Ui.chip(entry.loaderHint()));
        Label file = Ui.label(entry.fileName() + "  ·  " + formatBytes(entry.size()), "caption");
        VBox text = new VBox(4, nameRow, file);
        HBox.setHgrow(text, Priority.ALWAYS);

        MSwitch toggle = new MSwitch(entry.enabled()).onChange(enabled -> {
            try {
                mods().setEnabled(entry, enabled);
                app.toast(enabled ? "已启用 " + entry.displayName() : "已禁用 " + entry.displayName());
                rebuildInstalled();
            } catch (IOException exception) {
                app.toast("操作失败: " + exception.getMessage());
                rebuildInstalled();
            }
        });
        MButton delete = MButton.icon("delete", MButton.Variant.TEXT)
                .onAction(() -> confirmDelete(entry));

        HBox row = new HBox(14, tile, text, toggle, delete);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().addAll("card", "mod-row");
        row.setPadding(new Insets(12, 16, 12, 16));
        return row;
    }

    /// Shows a confirmation sheet before deleting a mod file.
    private void confirmDelete(ModEntry entry) {
        VBox dialog = card(16,
                Ui.label("删除模组", "modal-title"),
                Ui.label("确定删除 “" + entry.displayName() + "” 吗？文件会从磁盘移除。", "caption"));
        dialog.setMaxWidth(400);
        HBox footer = new HBox(10, Ui.hSpacer(),
                MButton.text("取消", null).onAction(app::closeModal),
                MButton.filled("删除", "delete").onAction(() -> {
                    try {
                        mods().delete(entry);
                        app.closeModal();
                        app.toast("已删除 " + entry.displayName());
                        rebuildInstalled();
                    } catch (IOException exception) {
                        app.toast("删除失败: " + exception.getMessage());
                    }
                }));
        footer.setAlignment(Pos.CENTER_RIGHT);
        dialog.getChildren().add(footer);
        app.showModal(dialog, true);
    }

    /// Opens the mods directory in the file explorer.
    private void openFolder() {
        try {
            Path directory = modsDirectory();
            Files.createDirectories(directory);
            Desktop.getDesktop().open(directory.toFile());
        } catch (IOException | UnsupportedOperationException exception) {
            app.toast("无法打开模组目录: " + exception.getMessage());
        }
    }

    /// Imports one or more local jar files through a file chooser.
    private void importLocal() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("选择模组文件");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("模组文件", "*.jar"));
        List<java.io.File> files = chooser.showOpenMultipleDialog(app.window());
        if (files == null || files.isEmpty()) {
            return;
        }
        int imported = 0;
        for (java.io.File file : files) {
            try {
                mods().importFile(file.toPath());
                imported++;
            } catch (IOException exception) {
                app.toast("导入失败 " + file.getName() + ": " + exception.getMessage());
            }
        }
        if (imported > 0) {
            app.toast("已导入 " + imported + " 个模组");
            rebuildInstalled();
        }
    }

    /// Shows the initial hint of the search tab.
    private void showSearchPrompt() {
        listHost.getChildren().clear();
        listHost.getChildren().add(Ui.label(
                "选择左侧实例后搜索；结果会按该实例的 Minecraft 版本与加载器过滤，下载后写入模组目录。",
                "empty-state"));
        status.setText("");
    }

    /// Searches Modrinth on a worker thread.
    private void search() {
        String query = searchField.getText() == null ? "" : searchField.getText().trim();
        String mcVersion = currentMcVersion();
        String loaderKey = loaderKey();
        listHost.getChildren().clear();
        status.setText("正在搜索 Modrinth" + (mcVersion.isBlank() ? "" : "（" + mcVersion + " · " + loaderLabel() + "）") + "…");
        Thread worker = new Thread(() -> {
            try {
                List<ModProject> projects = modrinth.search(query, mcVersion, loaderKey);
                Platform.runLater(() -> showResults(projects));
            } catch (Exception exception) {
                Platform.runLater(() -> {
                    listHost.getChildren().clear();
                    listHost.getChildren().add(Ui.label("搜索失败：" + describe(exception), "empty-state"));
                    status.setText("搜索失败");
                });
            }
        }, "craft-mod-search");
        worker.setDaemon(true);
        worker.start();
    }

    /// Renders the search results.
    private void showResults(List<ModProject> projects) {
        listHost.getChildren().clear();
        if (projects.isEmpty()) {
            listHost.getChildren().add(Ui.label("没有匹配的模组，换个关键词或检查实例的版本与加载器。", "empty-state"));
            status.setText("0 个结果");
            return;
        }
        int shown = 0;
        for (ModProject project : projects) {
            if (shown >= RESULT_LIMIT) {
                break;
            }
            listHost.getChildren().add(projectCard(project));
            shown++;
        }
        status.setText("共 " + projects.size() + " 个结果 · 来源 Modrinth");
    }

    /// Renders a single search result card.
    private Node projectCard(ModProject project) {
        HBox titleRow = new HBox(8, Ui.label(project.name(), "row-title"), Ui.hSpacer(),
                Ui.chip(project.source().label()));
        Label summary = Ui.label(project.summary().isBlank() ? "暂无简介" : project.summary(), "caption");
        summary.setWrapText(true);
        summary.setMaxWidth(820);
        String meta = (project.author().isBlank() ? "未知作者" : project.author())
                + "  ·  " + compactNumber(project.downloads()) + " 次下载";
        Label metaLabel = Ui.label(meta, "caption");
        VBox text = new VBox(5, titleRow, summary, metaLabel);
        HBox.setHgrow(text, Priority.ALWAYS);

        MButton download = MButton.tonal("下载", "download").onAction(() -> download(project));
        HBox row = new HBox(16, text, download);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().addAll("card", "mod-card");
        row.setPadding(new Insets(14, 18, 14, 18));
        return row;
    }

    /// Resolves a compatible file and downloads it into the mods directory.
    private void download(ModProject project) {
        String mcVersion = currentMcVersion();
        String loaderKey = loaderKey();
        status.setText("正在解析下载地址…");
        Thread worker = new Thread(() -> {
            try {
                List<ModFileInfo> files = modrinth.files(project, mcVersion, loaderKey);
                if (files.isEmpty()) {
                    Platform.runLater(() -> status.setText("没有找到与该实例兼容的文件"));
                    return;
                }
                ModFileInfo file = files.get(0);
                if (!file.downloadable()) {
                    Platform.runLater(() -> {
                        status.setText("该文件需要在网页中手动下载");
                        openPage(file.pageUrl());
                    });
                    return;
                }
                mods().install(file.fileName(), file.downloadUrl());
                int autoInstalled = 0;
                try {
                    autoInstalled = dependencies.installMissing(mods(), mcVersion, loaderKey, line -> {
                    });
                } catch (Exception ignored) {
                    // Dependency resolution is best effort; the mod itself is installed.
                }
                final int dependencyCount = autoInstalled;
                Platform.runLater(() -> {
                    String suffix = dependencyCount > 0
                            ? "，并自动补装 " + dependencyCount + " 个依赖" : "";
                    status.setText("已下载 " + file.fileName() + suffix + "，重启游戏后生效");
                    app.toast("已下载 " + project.name() + suffix);
                    rebuildInstalled();
                });
            } catch (Exception exception) {
                Platform.runLater(() -> status.setText("下载失败：" + describe(exception)));
            }
        }, "craft-mod-download");
        worker.setDaemon(true);
        worker.start();
    }

    /// Checks the required dependencies of the selected instance's mods.
    private void checkDependencies() {
        if (instanceId().isBlank()) {
            app.toast("请选择一个实例");
            return;
        }
        String mcVersion = currentMcVersion();
        String loaderKey = loaderKey();
        status.setText("正在检查模组依赖…");
        Thread worker = new Thread(() -> {
            try {
                ModDependencies.Report report = dependencies.check(mods(), mcVersion, loaderKey);
                Platform.runLater(() -> showDependencyReport(report));
            } catch (Exception exception) {
                Platform.runLater(() -> status.setText("依赖检查失败：" + describe(exception)));
            }
        }, "craft-mod-deps");
        worker.setDaemon(true);
        worker.start();
    }

    /// Shows the dependency report with an option to install what is missing.
    private void showDependencyReport(ModDependencies.Report report) {
        status.setText(report.healthy()
                ? "依赖检查通过：" + report.identified() + " 个模组全部满足"
                : "发现 " + report.missing().size() + " 个缺失依赖");

        VBox list = new VBox(6);
        if (report.healthy()) {
            list.getChildren().add(Ui.label(report.missing().isEmpty()
                    ? "已安装模组的必需依赖都已就绪。" : "", "body-text"));
        } else {
            for (ModDependencies.Missing missing : report.missing()) {
                HBox line = new HBox(8,
                        Ui.icon("extension", 16),
                        Ui.label(missing.displayName(), "row-title"),
                        Ui.chip(missing.displayVersion()),
                        Ui.hSpacer());
                line.setAlignment(Pos.CENTER_LEFT);
                list.getChildren().add(line);
            }
        }
        if (report.unknownFiles() > 0) {
            list.getChildren().add(Ui.label(report.unknownFiles()
                    + " 个本地模组无法识别（非 Modrinth 文件），不会自动解析依赖", "caption"));
        }

        VBox dialog = card(14,
                Ui.label("模组依赖", "modal-title"),
                Ui.label("已识别 " + report.identified() + " / " + report.totalFiles()
                        + " 个模组，缺失 " + report.missing().size() + " 个必需依赖", "caption"),
                list);
        dialog.setMaxWidth(460);

        HBox footer = new HBox(10, Ui.hSpacer());
        if (!report.healthy()) {
            footer.getChildren().add(MButton.filled("自动补装", "download")
                    .onAction(() -> installDependencies(report)));
        }
        footer.getChildren().add(MButton.text("关闭", null).onAction(app::closeModal));
        footer.setAlignment(Pos.CENTER_RIGHT);
        dialog.getChildren().add(footer);
        app.showModal(dialog, true);
    }

    /// Installs every missing required dependency of the current instance.
    private void installDependencies(ModDependencies.Report report) {
        String mcVersion = currentMcVersion();
        String loaderKey = loaderKey();
        app.closeModal();
        status.setText("正在补装依赖…");
        Thread worker = new Thread(() -> {
            try {
                int installed = dependencies.installMissing(mods(), mcVersion, loaderKey,
                        line -> Platform.runLater(() -> status.setText("已补装 " + line)));
                Platform.runLater(() -> {
                    if (installed > 0) {
                        app.toast("已补装 " + installed + " 个依赖");
                        rebuildInstalled();
                    } else {
                        app.toast("没有找到可自动安装的依赖，请打开网页查看");
                    }
                });
            } catch (Exception exception) {
                Platform.runLater(() -> status.setText("补装依赖失败：" + describe(exception)));
            }
        }, "craft-mod-deps-install");
        worker.setDaemon(true);
        worker.start();
    }

    /// Checks whether newer files exist for the installed mods.
    private void checkUpdates() {
        if (instanceId().isBlank()) {
            app.toast("请选择一个实例");
            return;
        }
        String mcVersion = currentMcVersion();
        String loaderKey = loaderKey();
        status.setText("正在检查模组更新…");
        Thread worker = new Thread(() -> {
            try {
                ModUpdates.Report report = updates.check(mods(), mcVersion, loaderKey);
                Platform.runLater(() -> showUpdateReport(report));
            } catch (Exception exception) {
                Platform.runLater(() -> status.setText("更新检查失败：" + describe(exception)));
            }
        }, "craft-mod-update-check");
        worker.setDaemon(true);
        worker.start();
    }

    /// Shows the update report with a one-click update action.
    ///
    /// @param report result produced by {@link ModUpdates#check(Mods, String, String)}
    private void showUpdateReport(ModUpdates.Report report) {
        status.setText(report.upToDate()
                ? "模组都已是最新版本（检查 " + report.checked() + " 个）"
                : "发现 " + report.count() + " 个模组可以更新");

        VBox list = new VBox(6);
        List<ModUpdates.Update> pending = report.updates();
        if (pending.isEmpty()) {
            list.getChildren().add(Ui.label("当前实例的模组都已是最新版本。", "body-text"));
        } else {
            for (ModUpdates.Update update : pending) {
                HBox line = new HBox(8,
                        Ui.icon("update", 16),
                        Ui.label(update.name(), "row-title"),
                        Ui.chip(update.currentLabel() + " → " + update.latestLabel()),
                        Ui.hSpacer());
                line.setAlignment(Pos.CENTER_LEFT);
                list.getChildren().add(line);
            }
        }

        VBox dialog = card(14,
                Ui.label("模组更新", "modal-title"),
                Ui.label("共检查 " + report.checked() + " 个模组，"
                        + (pending.isEmpty() ? "全部为最新版本" : report.count() + " 个有可用更新"), "caption"),
                list);
        dialog.setMaxWidth(520);

        HBox footer = new HBox(10, Ui.hSpacer());
        if (!pending.isEmpty()) {
            footer.getChildren().add(MButton.filled("一键更新", "update")
                    .onAction(() -> applyUpdates(report)));
        }
        footer.getChildren().add(MButton.text("关闭", null).onAction(app::closeModal));
        footer.setAlignment(Pos.CENTER_RIGHT);
        dialog.getChildren().add(footer);
        app.showModal(dialog, true);
    }

    /// Downloads and installs every pending mod update.
    ///
    /// @param report update report whose entries should be applied
    private void applyUpdates(ModUpdates.Report report) {
        app.closeModal();
        status.setText("正在更新模组…");
        Thread worker = new Thread(() -> {
            try {
                int updated = updates.updateAll(mods(), report);
                Platform.runLater(() -> {
                    status.setText(updated > 0 ? "已更新 " + updated + " 个模组，重启游戏后生效" : "没有可更新的模组");
                    if (updated > 0) {
                        app.toast("已更新 " + updated + " 个模组");
                    }
                    rebuildInstalled();
                });
            } catch (Exception exception) {
                Platform.runLater(() -> status.setText("更新失败：" + describe(exception)));
            }
        }, "craft-mod-update-apply");
        worker.setDaemon(true);
        worker.start();
    }

    /// Opens a project page in the default browser.
    private void openPage(String url) {
        if (url == null || url.isBlank()) {
            return;
        }
        try {
            Desktop.getDesktop().browse(java.net.URI.create(url));
        } catch (IOException | UnsupportedOperationException exception) {
            app.toast("无法打开网页: " + url);
        }
    }

    /// Returns the Minecraft version of the selected instance, cached per id.
    private String currentMcVersion() {
        String id = instanceBox.getValue();
        if (id == null || id.isBlank()) {
            return "";
        }
        return mcVersionCache.computeIfAbsent(id, key -> {
            try {
                VersionResolution resolution = app.downloads().localResolution(key);
                String inherits = resolution.details().inheritsFrom();
                if (inherits != null && !inherits.isBlank()) {
                    return inherits;
                }
                return resolution.rootVersionId() == null ? "" : resolution.rootVersionId();
            } catch (Exception exception) {
                return "";
            }
        });
    }

    /// Returns the loader name of the selected instance.
    private String loaderLabel() {
        String id = instanceBox.getValue();
        if (id == null) {
            return "";
        }
        for (GameVersion version : app.state().versions) {
            if (version.gameVersion().equals(id)) {
                return version.loader();
            }
        }
        return "";
    }

    /// Maps the loader to the Modrinth category value.
    private String loaderKey() {
        return switch (loaderLabel().toLowerCase(Locale.ROOT)) {
            case "fabric" -> "fabric";
            case "quilt" -> "quilt";
            case "forge" -> "forge";
            case "neoforge" -> "neoforge";
            default -> "";
        };
    }

    /// Formats a byte count for the file caption.
    private static String formatBytes(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        if (bytes < 1024 * 1024) {
            return String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0);
        }
        return String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0));
    }

    /// Formats a download count with Chinese units.
    private static String compactNumber(long value) {
        if (value >= 100_000_000L) {
            return String.format(Locale.ROOT, "%.1f 亿", value / 100_000_000.0);
        }
        if (value >= 10_000L) {
            return String.format(Locale.ROOT, "%.1f 万", value / 10_000.0);
        }
        return Long.toString(value);
    }

    /// Returns the first character of a display name for the avatar tile.
    private static String initialOf(String name) {
        if (name == null || name.isBlank()) {
            return "?";
        }
        return name.substring(0, 1).toUpperCase(Locale.ROOT);
    }

    /// Describes a failure in one line.
    private static String describe(Exception exception) {
        String message = exception.getMessage();
        return message == null || message.isBlank() ? exception.getClass().getSimpleName() : message;
    }
}
