package com.craftlauncher.screen;

import com.craftlauncher.core.ScreenId;
import com.craftlauncher.model.GameVersion;
import com.craftlauncher.ui.MButton;
import com.craftlauncher.ui.Segmented;
import com.craftlauncher.ui.Ui;
import java.util.List;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/// Instance manager: search, filter and launch installed versions.
public final class VersionsScreen extends Screen {
    private final VBox list = new VBox(10);
    private final TextField search = new TextField();
    private final Segmented filter = new Segmented("全部", "正式版", "带模组");

    /// Creates the version screen.
    public VersionsScreen(com.craftlauncher.App app) {
        super(app);
    }

    @Override
    public ScreenId id() {
        return ScreenId.VERSIONS;
    }

    @Override
    public Node build() {
        VBox content = page();

        search.setPromptText("搜索实例");
        search.getStyleClass().add("search-input");
        search.setPrefWidth(300);
        search.setMaxWidth(300);

        Pane searchIcon = Ui.icon("search", 18);
        searchIcon.setMouseTransparent(true);
        StackPane searchBox = new StackPane(search, searchIcon);
        searchBox.getStyleClass().add("search-box");
        searchBox.setPrefWidth(300);
        searchBox.setMaxWidth(300);
        StackPane.setAlignment(searchIcon, Pos.CENTER_LEFT);
        StackPane.setMargin(searchIcon, new Insets(0, 0, 0, 16));

        MButton create = MButton.filled("新建实例", "add").onAction(this::openCreateDialog);
        HBox toolbar = new HBox(12, searchBox, Ui.hSpacer(), create);
        toolbar.setAlignment(Pos.CENTER_LEFT);

        filter.compact();
        filter.onChange(option -> refresh());

        list.getStyleClass().add("version-list");

        HBox header = new HBox(12, filter, Ui.hSpacer());
        header.setAlignment(Pos.CENTER_LEFT);

        content.getChildren().addAll(toolbar, header, list);
        search.textProperty().addListener((observable, oldValue, newValue) -> refresh());
        refresh();
        return Ui.page(content);
    }

    /// Opens the create-instance wizard.
    private void openCreateDialog() {
        app.openCreateInstance();
    }

    /// Rebuilds the list for the active search text and filter.
    private void refresh() {
        list.getChildren().clear();
        List<GameVersion> versions = app.state().versions;
        String query = search.getText() == null ? "" : search.getText().trim().toLowerCase();
        String mode = filter.selected();

        int shown = 0;
        for (GameVersion version : versions) {
            boolean matchesQuery = query.isEmpty()
                    || version.name().toLowerCase().contains(query)
                    || version.loader().toLowerCase().contains(query);
            boolean matchesFilter = switch (mode) {
                case "正式版" -> version.mods() == 0 && !"快照".equals(version.loader());
                case "带模组" -> version.mods() > 0;
                default -> true;
            };
            if (matchesQuery && matchesFilter) {
                list.getChildren().add(versionRow(version));
                shown++;
            }
        }

        if (shown == 0) {
            Label emptyTitle = new Label("没有匹配的实例");
            emptyTitle.getStyleClass().add("row-title");
            Label emptyHint = new Label("换个关键词，或从下载页安装一个新版本");
            emptyHint.getStyleClass().add("caption");
            VBox empty = new VBox(6, Ui.icon("sports_esports", 36), emptyTitle, emptyHint);
            empty.setAlignment(Pos.CENTER);
            empty.setPadding(new Insets(48));
            empty.getStyleClass().add("empty-state");
            list.getChildren().add(empty);
        }
    }

    /// One selectable instance row.
    private Node versionRow(GameVersion version) {
        StackPane avatar = accentTile(version.badge(), version.accent(), 48, "version-avatar");

        Label name = new Label(version.name());
        name.getStyleClass().add("row-title");
        Label meta = new Label(version.loader() + " · " + version.mods() + " 个模组 · 上次 "
                + version.lastPlayed());
        meta.getStyleClass().add("caption");
        VBox text = new VBox(4, name, meta);

        boolean running = app.isRunning(version);
        MButton play = (running ? MButton.tonal("停止", "close") : MButton.tonal("启动", "play_arrow"))
                .onAction(() -> {
                    if (running) {
                        app.stopGame();
                    } else {
                        app.launch(version);
                    }
                });
        MButton more = MButton.icon("more_vert", MButton.Variant.TEXT)
                .styleClass("row-more")
                .onAction(() -> showOptions(version));
        more.setMinSize(38, 38);

        HBox row = new HBox(16, avatar, text, Ui.hSpacer(), play, more);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(12, 16, 12, 16));

        StackPane container = new StackPane(row);
        container.getStyleClass().add("version-row");
        container.setCursor(javafx.scene.Cursor.HAND);
        if (version == app.state().selectedVersion.get()) {
            container.getStyleClass().add("selected");
        }

        container.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_CLICKED, event -> {
            if (event.getButton() != MouseButton.PRIMARY) {
                return;
            }
            if (event.getClickCount() == 2) {
                if (app.isRunning(version)) {
                    app.stopGame();
                } else {
                    app.launch(version);
                }
                return;
            }
            app.state().selectedVersion.set(version);
            for (Node node : list.getChildren()) {
                node.getStyleClass().remove("selected");
            }
            container.getStyleClass().add("selected");
        });
        return container;
    }

    /// Shows the action sheet for one instance.
    private void showOptions(GameVersion version) {
        Label title = new Label(version.name());
        title.getStyleClass().add("modal-title");
        Label subtitle = new Label(version.loader() + " · " + version.mods() + " 个模组");
        subtitle.getStyleClass().add("caption");

        boolean running = app.isRunning(version);
        MButton play = (running ? MButton.tonal("停止游戏", "close") : MButton.tonal("启动游戏", "play_arrow"))
                .onAction(() -> {
                    app.closeModal();
                    if (running) {
                        app.stopGame();
                    } else {
                        app.launch(version);
                    }
                });
        play.setMaxWidth(Double.MAX_VALUE);
        play.setAlignment(Pos.CENTER_LEFT);

        MButton browse = MButton.text("打开所在文件夹", "folder_open")
                .onAction(() -> {
                    app.closeModal();
                    app.openVersionFolder(version);
                });
        browse.setMaxWidth(Double.MAX_VALUE);
        browse.setAlignment(Pos.CENTER_LEFT);

        MButton verify = MButton.text("验证完整性", "verified")
                .onAction(() -> {
                    app.closeModal();
                    app.verifyVersion(version.gameVersion());
                });
        verify.setMaxWidth(Double.MAX_VALUE);
        verify.setAlignment(Pos.CENTER_LEFT);

        MButton repair = MButton.text("补全缺失文件", "file_download")
                .onAction(() -> {
                    app.closeModal();
                    app.repairVersion(version.gameVersion());
                });
        repair.setMaxWidth(Double.MAX_VALUE);
        repair.setAlignment(Pos.CENTER_LEFT);

        MButton delete = MButton.text("删除实例", "delete")
                .styleClass("danger-text")
                .onAction(() -> {
                    app.closeModal();
                    deleteInstance(version);
                });
        delete.setMaxWidth(Double.MAX_VALUE);
        delete.setAlignment(Pos.CENTER_LEFT);

        VBox card = new VBox(10, new VBox(4, title, subtitle), play, browse, verify, repair,
                Ui.divider(), delete);
        card.getStyleClass().addAll("modal-card", "action-sheet");
        card.setPadding(new Insets(22));
        card.setMinWidth(380);
        app.showModal(card, true);
    }

    /// Removes an instance from the state and deletes its local directory.
    private void deleteInstance(GameVersion version) {
        java.nio.file.Path directory = app.downloads().paths().versionDir(version.gameVersion());
        if (java.nio.file.Files.isDirectory(directory)) {
            try (java.util.stream.Stream<java.nio.file.Path> walk = java.nio.file.Files.walk(directory)) {
                walk.sorted(java.util.Comparator.reverseOrder()).forEach(path -> {
                    try {
                        java.nio.file.Files.deleteIfExists(path);
                    } catch (java.io.IOException ignored) {
                        // Leave files that cannot be removed; the instance entry is still dropped.
                    }
                });
            } catch (java.io.IOException ignored) {
                // The directory stays on disk; only the launcher entry is removed.
            }
        }
        app.state().versions.remove(version);
        if (app.state().selectedVersion.get() == version) {
            app.state().selectedVersion.set(
                    app.state().versions.isEmpty() ? null : app.state().versions.get(0));
        }
        app.refreshAll();
        app.toast("已删除实例 " + version.name());
    }
}
