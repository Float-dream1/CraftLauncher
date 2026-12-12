package com.craftlauncher.overlay;

import com.craftlauncher.App;
import com.craftlauncher.download.VersionManifest;
import com.craftlauncher.download.VersionSummary;
import com.craftlauncher.loader.LoaderCatalog;
import com.craftlauncher.loader.LoaderVersion;
import com.craftlauncher.loader.ModLoader;
import com.craftlauncher.model.GameVersion;
import com.craftlauncher.ui.MButton;
import com.craftlauncher.ui.Ui;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/// Modal wizard that creates a new instance: a Minecraft version plus an optional
/// mod loader build, using the same download pipeline as the rest of the launcher.
public final class CreateInstanceDialog {
    /// Loader families offered in the dialog.
    private static final List<ModLoader> LOADERS = List.of(
            ModLoader.FABRIC, ModLoader.QUILT, ModLoader.FORGE, ModLoader.NEOFORGE,
            ModLoader.OPTIFINE, ModLoader.LITELOADER);

    private final App app;
    private final Runnable close;
    private final ComboBox<String> versionBox = new ComboBox<>();
    private final ComboBox<String> loaderVersionBox = new ComboBox<>();
    private final FlowPane loaderChips = new FlowPane(8, 8);
    private final Label status = new Label();
    private final MButton install;
    private final Label loaderVersionLabel = new Label("加载器版本");
    private final VBox loaderVersionRow;

    /// Currently selected loader family, or `null` for vanilla.
    private ModLoader selectedLoader;
    /// Game version to select once the combo is populated.
    private final String presetVersion;
    /// Guard so the async loaders cannot enable the button before a version exists.
    private boolean busy;
    /// Monotonic id of the latest loader-list request; stale responses are ignored.
    private long loaderRequest;

    /// Builds the dialog for the given application.
    ///
    /// @param app running application
    /// @param close callback that closes the modal
    public CreateInstanceDialog(App app, Runnable close) {
        this(app, null, close);
    }

    /// Builds the dialog for the given application, preselecting a game version.
    ///
    /// @param app running application
    /// @param presetVersion game version to preselect, or `null` for the newest one
    /// @param close callback that closes the modal
    public CreateInstanceDialog(App app, String presetVersion, Runnable close) {
        this.app = app;
        this.close = close;
        this.presetVersion = presetVersion;
        this.install = MButton.filled("安装", "download").onAction(this::submit);
        this.install.setDisable(true);

        Label title = new Label("新建实例");
        title.getStyleClass().add("modal-title");
        Label subtitle = new Label("选择游戏版本，按需安装模组加载器");
        subtitle.getStyleClass().add("caption");

        versionBox.setPrefWidth(460);
        versionBox.setMaxWidth(460);
        versionBox.getSelectionModel().selectedItemProperty().addListener((observable, oldValue, newValue) -> {
            refreshLoaderVersions();
            updateInstallState();
        });

        loaderChips.setPrefWrapLength(460);
        loaderChips.getStyleClass().add("loader-chip-row");

        loaderVersionBox.setPrefWidth(460);
        loaderVersionBox.setMaxWidth(460);
        loaderVersionBox.getSelectionModel().selectedItemProperty().addListener((observable, oldValue, newValue) -> updateInstallState());

        status.getStyleClass().add("create-hint");
        status.setWrapText(true);
        status.setMinHeight(18);

        loaderVersionRow = new VBox(6, loaderVersionLabel, loaderVersionBox, status);
        loaderVersionRow.setVisible(false);
        loaderVersionRow.setManaged(false);
        loaderVersionRow.setSpacing(6);

        Label versionLabel = new Label("游戏版本");
        versionLabel.getStyleClass().add("field-label");
        Label loaderLabel = new Label("模组加载器");
        loaderLabel.getStyleClass().add("field-label");

        HBox footer = new HBox(10, Ui.hSpacer(),
                MButton.text("取消", null).onAction(() -> {
                    close.run();
                }), install);
        footer.setAlignment(Pos.CENTER_RIGHT);

        VBox card = new VBox(14,
                new VBox(4, title, subtitle),
                new VBox(6, versionLabel, versionBox),
                new VBox(8, loaderLabel, loaderChips),
                loaderVersionRow,
                footer);
        card.getStyleClass().addAll("modal-card", "create-card");
        card.setPadding(new Insets(24));
        card.setPrefWidth(540);
        card.setMaxWidth(540);

        this.card = card;
        rebuildChips();
        populateVersions();
    }

    /// Card node placed inside the modal host.
    private final VBox card;

    /// The dialog root node.
    ///
    /// @return card node
    public Node node() {
        return card;
    }

    /// Preselects a loader family, used by the `CRAFT_CREATE_LOADER` dev hook so
    /// screenshots can show the build list.
    ///
    /// @param loader loader to select, `null` selects vanilla
    public void preset(ModLoader loader) {
        this.selectedLoader = loader;
        rebuildChips();
        refreshLoaderVersions();
        updateInstallState();
    }

    /// Populates the version combo with local instances first, then the remote
    /// releases (loaded in the background so the dialog opens instantly).
    private void populateVersions() {
        List<String> installed = new ArrayList<>();
        for (GameVersion version : app.state().versions) {
            String id = version.gameVersion();
            if ("Vanilla".equals(version.loader()) && app.downloads().isInstalled(id)) {
                installed.add(id);
            }
        }
        installed.sort(CreateInstanceDialog::compareVersionsDesc);
        versionBox.getItems().setAll(installed);
        selectPreferred();
        Thread worker = new Thread(() -> {
            try {
                VersionManifest manifest = app.downloads().manifest(false);
                List<String> releases = new ArrayList<>();
                for (VersionSummary summary : manifest.versions()) {
                    if (summary.isRelease()) {
                        releases.add(summary.id());
                    }
                }
                Platform.runLater(() -> {
                    Set<String> merged = new LinkedHashSet<>(versionBox.getItems());
                    merged.addAll(releases);
                    String selected = versionBox.getSelectionModel().getSelectedItem();
                    versionBox.getItems().setAll(merged);
                    if (presetVersion != null && versionBox.getItems().contains(presetVersion)) {
                        versionBox.getSelectionModel().select(presetVersion);
                    } else if (selected != null) {
                        versionBox.getSelectionModel().select(selected);
                    } else {
                        selectPreferred();
                    }
                });
            } catch (Exception exception) {
                Platform.runLater(() -> {
                    status.getStyleClass().add("error-text");
                    status.setText("获取版本列表失败：" + exception.getMessage());
                });
            }
        }, "craft-create-versions");
        worker.setDaemon(true);
        worker.start();
    }

    /// Selects the preset version when present, otherwise the newest entry.
    private void selectPreferred() {
        if (versionBox.getItems().isEmpty()) {
            return;
        }
        if (presetVersion != null && versionBox.getItems().contains(presetVersion)) {
            versionBox.getSelectionModel().select(presetVersion);
            return;
        }
        versionBox.getSelectionModel().selectFirst();
    }

    /// Compares two Minecraft version ids newest first.
    ///
    /// @param left first version id
    /// @param right second version id
    /// @return negative when `left` is newer
    private static int compareVersionsDesc(String left, String right) {
        String[] leftParts = left.split("[.\\-_]");
        String[] rightParts = right.split("[.\\-_]");
        // Numeric ids (1.21.4, 26.3) sort before names like rd-132211 or a1.2.6.
        boolean leftNumeric = leftParts.length > 0 && leadingNumber(leftParts[0]) >= 0;
        boolean rightNumeric = rightParts.length > 0 && leadingNumber(rightParts[0]) >= 0;
        if (leftNumeric != rightNumeric) {
            return leftNumeric ? -1 : 1;
        }
        for (int index = 0; index < Math.max(leftParts.length, rightParts.length); index++) {
            String leftPart = index < leftParts.length ? leftParts[index] : "";
            String rightPart = index < rightParts.length ? rightParts[index] : "";
            long leftNumber = leadingNumber(leftPart);
            long rightNumber = leadingNumber(rightPart);
            int comparison;
            if (leftNumber >= 0 && rightNumber >= 0) {
                comparison = Long.compare(rightNumber, leftNumber);
            } else {
                comparison = rightPart.compareTo(leftPart);
            }
            if (comparison != 0) {
                return comparison;
            }
        }
        return 0;
    }

    /// Parses the leading digits of a version segment.
    ///
    /// @param part version segment
    /// @return numeric value, or `-1` when the segment starts with a letter
    private static long leadingNumber(String part) {
        int end = 0;
        while (end < part.length() && Character.isDigit(part.charAt(end))) {
            end++;
        }
        if (end == 0) {
            return -1;
        }
        try {
            return Long.parseLong(part.substring(0, end));
        } catch (NumberFormatException exception) {
            return -1;
        }
    }

    /// Rebuilds the loader chips, highlighting the selected family.
    private void rebuildChips() {
        loaderChips.getChildren().clear();
        loaderChips.getChildren().add(chip(null, "原版"));
        for (ModLoader loader : LOADERS) {
            loaderChips.getChildren().add(chip(loader, loader.label()));
        }
    }

    /// Creates one loader chip.
    private Node chip(ModLoader loader, String label) {
        boolean selected = loader == selectedLoader;
        MButton button = selected ? MButton.tonal(label, null) : MButton.text(label, null);
        button.styleClass("loader-chip");
        button.onAction(() -> {
            if (busy) {
                return;
            }
            selectedLoader = loader;
            rebuildChips();
            refreshLoaderVersions();
            updateInstallState();
        });
        return button;
    }

    /// Loads the build list for the selected loader (nothing for vanilla).
    private void refreshLoaderVersions() {
        String mcVersion = versionBox.getSelectionModel().getSelectedItem();
        boolean showLoader = selectedLoader != null;
        loaderVersionRow.setVisible(showLoader);
        loaderVersionRow.setManaged(showLoader);
        loaderVersionBox.getItems().clear();
        if (!showLoader || mcVersion == null || mcVersion.isBlank()) {
            updateInstallState();
            return;
        }
        long request = ++loaderRequest;
        busy = true;
        loaderVersionBox.setDisable(true);
        status.getStyleClass().remove("error-text");
        status.setText("正在获取 " + selectedLoader.label() + " 版本列表…");
        ModLoader loader = selectedLoader;
        Thread worker = new Thread(() -> {
            try {
                List<LoaderVersion> builds = LoaderCatalog.list(loader, mcVersion);
                List<String> versions = builds.stream().map(LoaderVersion::loaderVersion).toList();
                Platform.runLater(() -> {
                    if (request != loaderRequest) {
                        return;
                    }
                    loaderVersionBox.getItems().setAll(versions);
                    if (!versions.isEmpty()) {
                        loaderVersionBox.getSelectionModel().selectFirst();
                        status.setText(versions.size() + " 个可用版本");
                    } else {
                        status.setText("该游戏版本没有可用的 " + loader.label() + " 版本");
                    }
                    loaderVersionBox.setDisable(versions.isEmpty());
                    busy = false;
                    updateInstallState();
                });
            } catch (Exception exception) {
                Platform.runLater(() -> {
                    if (request != loaderRequest) {
                        return;
                    }
                    busy = false;
                    status.getStyleClass().add("error-text");
                    status.setText("获取失败：" + exception.getMessage());
                    updateInstallState();
                });
            }
        }, "craft-create-loaders");
        worker.setDaemon(true);
        worker.start();
    }

    /// Enables the install button only when a full selection exists.
    private void updateInstallState() {
        String mcVersion = versionBox.getSelectionModel().getSelectedItem();
        boolean hasVersion = mcVersion != null && !mcVersion.isBlank();
        boolean hasBuild = selectedLoader == null || loaderVersionBox.getSelectionModel().getSelectedItem() != null;
        install.setDisable(busy || !hasVersion || !hasBuild);
        loaderVersionLabel.setText("加载器版本");
    }

    /// Starts the vanilla install or the loader installation.
    private void submit() {
        String mcVersion = versionBox.getSelectionModel().getSelectedItem();
        if (mcVersion == null || mcVersion.isBlank()) {
            return;
        }
        close.run();
        if (selectedLoader == null) {
            app.installVersion(mcVersion);
            return;
        }
        String buildVersion = loaderVersionBox.getSelectionModel().getSelectedItem();
        if (buildVersion == null) {
            return;
        }
        app.installLoader(new LoaderVersion(selectedLoader, mcVersion, buildVersion));
    }
}
