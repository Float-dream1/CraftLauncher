package com.craftlauncher.screen;

import com.craftlauncher.core.ScreenId;
import com.craftlauncher.model.Account;
import com.craftlauncher.model.GameVersion;
import com.craftlauncher.ui.CraftCube;
import com.craftlauncher.ui.MButton;
import com.craftlauncher.ui.Ui;
import java.time.LocalTime;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;

/// Landing page with a greeting, the selected instance hero and announcements.
public final class HomeScreen extends Screen {

    /// Creates the home screen.
    public HomeScreen(com.craftlauncher.App app) {
        super(app);
    }

    @Override
    public ScreenId id() {
        return ScreenId.HOME;
    }

    @Override
    public Node build() {
        VBox content = page();
        content.getChildren().addAll(greeting(), hero(), recentSection(), announcementSection());
        return Ui.page(content);
    }

    /// Greets the active account with a time-aware message.
    private Node greeting() {
        Account account = app.state().activeAccount.get();
        String player = account == null ? "玩家" : account.name();
        int hour = LocalTime.now().getHour();
        String timeGreeting;
        if (hour < 6) {
            timeGreeting = "凌晨好";
        } else if (hour < 12) {
            timeGreeting = "早上好";
        } else if (hour < 18) {
            timeGreeting = "下午好";
        } else {
            timeGreeting = "晚上好";
        }
        Label title = new Label(timeGreeting + "，" + player);
        title.getStyleClass().add("headline");
        Label subtitle = new Label("今天想打开哪个世界？");
        subtitle.getStyleClass().add("muted");
        VBox block = new VBox(4, title, subtitle);
        block.setPadding(new Insets(4, 0, 0, 2));
        return block;
    }

    /// Hero card for the selected instance with the isometric block decoration.
    private Node hero() {
        GameVersion version = app.state().selectedVersion.get();

        StackPane hero = new StackPane();
        hero.getStyleClass().add("hero-card");
        hero.setPadding(new Insets(28));
        hero.setMinHeight(236);

        Region blobOne = new Region();
        blobOne.getStyleClass().add("hero-blob");
        blobOne.setMinSize(260, 260);
        blobOne.setPrefSize(260, 260);
        blobOne.setMaxSize(260, 260);
        StackPane.setAlignment(blobOne, Pos.TOP_RIGHT);
        blobOne.setTranslateX(70);
        blobOne.setTranslateY(-120);

        Region blobTwo = new Region();
        blobTwo.getStyleClass().add("hero-blob-soft");
        blobTwo.setMinSize(150, 150);
        blobTwo.setPrefSize(150, 150);
        blobTwo.setMaxSize(150, 150);
        StackPane.setAlignment(blobTwo, Pos.BOTTOM_RIGHT);
        blobTwo.setTranslateX(-60);
        blobTwo.setTranslateY(70);

        Label kicker = new Label(version != null && app.isRunning(version) ? "游戏运行中" : "正在游玩");
        kicker.getStyleClass().add("hero-kicker");

        Label name = new Label(version == null ? "还没有实例" : version.name());
        name.getStyleClass().add("hero-title");

        HBox chips = new HBox(8);
        if (version != null) {
            chips.getChildren().addAll(
                    Ui.chip(version.loader(), "hero-chip"),
                    Ui.chip(version.mods() + " 个模组", "hero-chip"),
                    Ui.chip("上次 " + version.lastPlayed(), "hero-chip"));
        }

        Label hint = new Label(version == null
                ? "前往版本管理创建一个实例，或从下载页安装原版"
                : app.isRunning(version)
                        ? "游戏正在运行，可在版本管理中停止，或直接关闭游戏窗口"
                        : "启动前会自动校验文件，缺失的部分会从镜像源补全");
        hint.getStyleClass().add("hero-sub");

        boolean running = version != null && app.isRunning(version);
        MButton play = running
                ? MButton.tonal("停止游戏", "close").big().styleClass("hero-play")
                : MButton.filled("开始游戏", "play_arrow").big().styleClass("hero-play");
        play.onAction(() -> {
            if (version == null) {
                return;
            }
            if (app.isRunning(version)) {
                app.stopGame();
            } else {
                app.launch(version);
            }
        });
        play.setEnabled(version != null);

        MButton manage = MButton.outlined("版本管理", "tune").styleClass("hero-secondary");
        manage.onAction(() -> app.navigate(ScreenId.VERSIONS));

        HBox actions = new HBox(12, play, manage);
        actions.setAlignment(Pos.CENTER_LEFT);

        VBox info = new VBox(10, kicker, name, chips, hint, Ui.vSpacer(), actions);
        info.setAlignment(Pos.TOP_LEFT);
        info.setMaxHeight(Double.MAX_VALUE);

        StackPane cube = new StackPane(CraftCube.create(168));
        cube.setMinWidth(230);
        StackPane.setAlignment(cube, Pos.CENTER_RIGHT);
        cube.setTranslateY(6);

        HBox row = new HBox(18, info, Ui.hSpacer(), cube);
        row.setAlignment(Pos.CENTER_LEFT);
        hero.getChildren().addAll(blobOne, blobTwo, row);

        // Round the hero card on its own so decorative blobs never spill outside.
        Rectangle clip = new Rectangle();
        clip.setArcWidth(56);
        clip.setArcHeight(56);
        clip.widthProperty().bind(hero.widthProperty());
        clip.heightProperty().bind(hero.heightProperty());
        hero.setClip(clip);
        return hero;
    }

    /// Recently played instances.
    private Node recentSection() {
        MButton all = MButton.text("查看全部", "chevron_right").onAction(() -> app.navigate(ScreenId.VERSIONS));
        VBox block = new VBox(12, section("最近游玩", all));
        FlowPaneHolder holder = new FlowPaneHolder();
        int count = 0;
        for (GameVersion version : app.state().versions) {
            holder.add(recentCard(version));
            count++;
            if (count == 3) {
                break;
            }
        }
        block.getChildren().add(holder.pane);
        return block;
    }

    /// One recent instance card.
    private Node recentCard(GameVersion version) {
        StackPane tile = accentTile(version.badge(), version.accent(), 46, "version-avatar");

        Label name = new Label(version.name());
        name.getStyleClass().add("row-title");
        Label meta = new Label(version.loader() + " · " + version.mods() + " 个模组");
        meta.getStyleClass().add("caption");

        VBox text = new VBox(3, name, meta);
        HBox content = new HBox(14, tile, text);
        content.setAlignment(Pos.CENTER_LEFT);

        StackPane card = MButton.surface(content, () -> app.launch(version), 18);
        card.getStyleClass().addAll("card", "recent-card");
        card.setPadding(new Insets(16));
        card.setPrefWidth(286);
        card.setMaxWidth(286);
        return card;
    }

    /// Announcement list.
    private Node announcementSection() {
        VBox card = card(0);
        card.getStyleClass().add("announcement");
        card.getChildren().addAll(
                announcementRow("auto_awesome", "整合包 1.21.4 已上线",
                        "Fabric 42 个模组，含光影与汉化补全 · 一键安装", "推荐"),
                Ui.divider(),
                announcementRow("info", "模板体验版发布",
                        "Craft Launcher 0.1.0 交互模板 · 欢迎反馈视觉细节", "公告"));
        return new VBox(12, section("公告"), card);
    }

    /// A single announcement row with an icon tile.
    private Node announcementRow(String icon, String title, String body, String badge) {
        StackPane iconTile = new StackPane(Ui.icon(icon, 20));
        iconTile.getStyleClass().add("icon-tile");
        iconTile.setMinSize(42, 42);
        iconTile.setPrefSize(42, 42);
        iconTile.setMaxSize(42, 42);

        Label titleLabel = new Label(title);
        titleLabel.getStyleClass().add("row-title");
        Label bodyLabel = new Label(body);
        bodyLabel.getStyleClass().add("caption");
        bodyLabel.setWrapText(true);
        VBox text = new VBox(3, titleLabel, bodyLabel);

        HBox row = new HBox(14, iconTile, text, Ui.hSpacer(), Ui.chip(badge));
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(14, 4, 14, 4));
        return row;
    }

    /// Tiny holder that avoids importing FlowPane twice.
    private static final class FlowPaneHolder {
        private final javafx.scene.layout.FlowPane pane = new javafx.scene.layout.FlowPane(14, 14);

        private FlowPaneHolder() {
            pane.setPrefWrapLength(920);
        }

        private void add(Node node) {
            pane.getChildren().add(node);
        }
    }
}
