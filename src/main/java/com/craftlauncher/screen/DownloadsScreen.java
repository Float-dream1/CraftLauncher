package com.craftlauncher.screen;

import com.craftlauncher.core.ScreenId;
import com.craftlauncher.download.VersionManifest;
import com.craftlauncher.download.VersionSummary;
import com.craftlauncher.model.GameVersion;
import com.craftlauncher.ui.MButton;
import com.craftlauncher.ui.Segmented;
import com.craftlauncher.ui.Ui;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/// Version catalog backed by the Mojang manifest through the preferred mirror.
public final class DownloadsScreen extends Screen {
    /// Maximum number of cards rendered per channel.
    private static final int CARD_LIMIT = 30;

    private final FlowPane grid = new FlowPane(14, 14);
    private final Segmented channel = new Segmented("正式版", "快照");
    private final VBox statusHost = new VBox(12);
    private volatile VersionManifest manifest;
    private boolean loading;
    private String error;

    /// Creates the download screen.
    public DownloadsScreen(com.craftlauncher.App app) {
        super(app);
    }

    @Override
    public ScreenId id() {
        return ScreenId.DOWNLOAD;
    }

    @Override
    public Node build() {
        VBox content = page();
        grid.setPrefWrapLength(960);
        grid.getStyleClass().add("download-grid");
        statusHost.getStyleClass().add("status-host");

        channel.compact();
        channel.onChange(option -> rebuild());

        MButton refresh = MButton.icon("refresh", MButton.Variant.TEXT)
                .styleClass("round-icon")
                .onAction(() -> loadManifest(true));
        refresh.setMinSize(38, 38);

        HBox toolbar = new HBox(12, channel, Ui.hSpacer(), refresh);
        toolbar.setAlignment(Pos.CENTER_LEFT);

        Label hint = new Label("版本列表来自 " + app.state().mirror.get().label()
                + "，官方源自动作为备用；安装使用 " + app.state().downloadThreads.get() + " 线程并行下载");
        hint.getStyleClass().add("caption");

        content.getChildren().addAll(toolbar, statusHost, hint, grid);
        loadManifest(false);
        return Ui.page(content);
    }

    /// Loads or refreshes the manifest, then rebuilds the grid.
    ///
    /// @param force whether to bypass the service cache
    private void loadManifest(boolean force) {
        if (loading) {
            return;
        }
        loading = true;
        error = null;
        showStatus("正在获取版本列表…", false);
        Thread worker = new Thread(() -> {
            try {
                VersionManifest loaded = app.downloads().manifest(force);
                Platform.runLater(() -> {
                    manifest = loaded;
                    loading = false;
                    showStatus(null, false);
                    rebuild();
                });
            } catch (Exception exception) {
                Platform.runLater(() -> {
                    loading = false;
                    error = exception.getMessage() == null ? "网络不可用" : exception.getMessage();
                    showStatus("获取版本列表失败: " + error, true);
                });
            }
        }, "craft-manifest");
        worker.setDaemon(true);
        worker.start();
    }

    /// Shows a loading or error notice above the grid.
    private void showStatus(String message, boolean retry) {
        statusHost.getChildren().clear();
        statusHost.setVisible(message != null);
        statusHost.setManaged(message != null);
        if (message == null) {
            return;
        }
        Label label = new Label(message);
        label.getStyleClass().add("caption");
        label.setWrapText(true);
        statusHost.getChildren().add(label);
        if (retry) {
            statusHost.getChildren().add(MButton.text("重试", "refresh").onAction(() -> loadManifest(true)));
        }
    }

    /// Rebuilds the grid for the active channel.
    private void rebuild() {
        VersionManifest current = manifest;
        grid.getChildren().clear();
        if (current == null) {
            return;
        }
        boolean snapshots = "快照".equals(channel.selected());
        int shown = 0;
        for (VersionSummary summary : current.versions()) {
            boolean match = snapshots ? summary.isSnapshot() : summary.isRelease();
            if (!match) {
                continue;
            }
            grid.getChildren().add(versionCard(summary));
            if (++shown >= CARD_LIMIT) {
                break;
            }
        }
        if (grid.getChildren().isEmpty()) {
            Label empty = new Label("没有可显示的版本");
            empty.getStyleClass().add("empty-state");
            grid.getChildren().add(empty);
        }
    }

    /// One version card.
    private Node versionCard(VersionSummary summary) {
        String id = summary.id();
        Node tile = accentTile(GameVersion.badgeOf(id), accentFor(id), 44, "version-avatar");

        Label name = new Label(id);
        name.getStyleClass().add("row-title");
        String channelLabel = summary.isSnapshot() ? "快照" : "正式版";
        Label meta = new Label(channelLabel + " · " + releaseDate(summary.releaseTime()));
        meta.getStyleClass().add("caption");
        VBox text = new VBox(3, name, meta);
        HBox header = new HBox(12, tile, text);

        HBox actionRow = new HBox(10);
        actionRow.setAlignment(Pos.CENTER_LEFT);
        if (app.downloads().isInstalled(id)) {
            actionRow.getChildren().addAll(Ui.chip("已安装", "installed-chip"),
                    MButton.text("查看", "chevron_right").onAction(() -> app.navigate(ScreenId.VERSIONS)));
        } else {
            actionRow.getChildren().add(MButton.tonal("安装", "download")
                    .onAction(() -> app.installVersion(id)));
        }
        actionRow.getChildren().addAll(Ui.hSpacer(), Ui.chip(channelLabel));

        VBox card = new VBox(14, header, actionRow);
        card.getStyleClass().addAll("card", "download-card");
        card.setPadding(new Insets(18));
        card.setPrefWidth(300);
        card.setMaxWidth(300);
        return card;
    }

    /// Extracts the `yyyy-MM-dd` part of a release timestamp.
    private static String releaseDate(String releaseTime) {
        return releaseTime != null && releaseTime.length() >= 10 ? releaseTime.substring(0, 10) : "未知";
    }

    /// Deterministic accent per version id.
    private String accentFor(String text) {
        String[] accents = {"a", "b", "c", "d", "e"};
        return accents[Math.floorMod(text.hashCode(), accents.length)];
    }
}
