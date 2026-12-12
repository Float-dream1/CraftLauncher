package com.craftlauncher.screen;

import com.craftlauncher.core.ScreenId;
import com.craftlauncher.core.Theme;
import com.craftlauncher.download.MirrorSource;
import com.craftlauncher.launch.MemoryAdvisor;
import com.craftlauncher.ui.MButton;
import com.craftlauncher.ui.MSlider;
import com.craftlauncher.ui.MSwitch;
import com.craftlauncher.ui.Segmented;
import com.craftlauncher.ui.Ui;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;

/// Settings: appearance, game directory, downloads, behavior and about.
public final class SettingsScreen extends Screen {

    /// Creates the settings screen.
    public SettingsScreen(com.craftlauncher.App app) {
        super(app);
    }

    @Override
    public ScreenId id() {
        return ScreenId.SETTINGS;
    }

    @Override
    public Node build() {
        VBox content = page();
        content.getChildren().addAll(
                section("外观"),
                appearanceCard(),
                section("游戏"),
                gameCard(),
                section("下载"),
                downloadCard(),
                section("启动"),
                launchCard(),
                section("启动器"),
                launcherCard(),
                section("关于"),
                aboutCard());
        javafx.scene.control.ScrollPane scroll = Ui.page(content);
        if ("1".equals(System.getenv("CRAFT_SCROLL_BOTTOM"))) {
            // Layout happens on a later pulse; scroll after it so previews can show the
            // launch options card that is otherwise below the fold.
            javafx.animation.PauseTransition wait =
                    new javafx.animation.PauseTransition(javafx.util.Duration.millis(700));
            wait.setOnFinished(event -> {
                scroll.applyCss();
                scroll.layout();
                scroll.setVvalue(1.0);
                System.out.println("[scroll-debug] vvalue=" + scroll.getVvalue()
                        + " contentHeight=" + scroll.getContent().getBoundsInLocal().getHeight()
                        + " viewport=" + scroll.getViewportBounds().getHeight());
            });
            wait.play();
        }
        return scroll;
    }

    /// Theme selection live preview.
    private Node appearanceCard() {
        Segmented theme = new Segmented("深色", "浅色");
        theme.compact();
        theme.select(app.state().theme.get().label());
        theme.onChange(label -> {
            Theme next = label.equals(Theme.LIGHT.label()) ? Theme.LIGHT : Theme.DARK;
            app.setTheme(next);
        });

        MSwitch followSystem = new MSwitch(false);
        followSystem.onChange(value -> app.toast("跟随系统主题将在正式版中支持"));

        VBox card = card(0,
                settingRow("主题", "切换启动器配色，立即生效", theme),
                Ui.divider(),
                settingRow("跟随系统", "根据 Windows 主题自动切换（占位）", followSystem));
        return card;
    }

    /// Game directory and memory allocation.
    private Node gameCard() {
        Label path = new Label(app.state().gameDirectory.get());
        path.getStyleClass().addAll("caption", "path-text");
        path.setMaxWidth(420);

        MButton browse = MButton.outlined("更改", "folder_open").onAction(() -> {
            DirectoryChooser chooser = new DirectoryChooser();
            chooser.setTitle("选择游戏目录");
            File initial = new File(app.state().gameDirectory.get());
            if (initial.isDirectory()) {
                chooser.setInitialDirectory(initial);
            }
            File selected = chooser.showDialog(app.window());
            if (selected != null) {
                app.state().gameDirectory.set(selected.getAbsolutePath());
                app.refreshAll();
                app.toast("游戏目录已更新");
            }
        });

        HBox directoryRow = new HBox(12, new VBox(3,
                styled("游戏目录", "row-title"), path), Ui.hSpacer(), browse);
        directoryRow.setAlignment(Pos.CENTER_LEFT);
        directoryRow.setPadding(new Insets(10, 0, 10, 0));

        Label javaPath = new Label(app.state().javaPath.get());
        javaPath.getStyleClass().addAll("caption", "path-text");
        javaPath.setMaxWidth(420);
        MButton browseJava = MButton.outlined("更改", "settings_suggest").onAction(this::chooseJava);
        HBox javaRow = new HBox(12, new VBox(3,
                styled("Java 运行环境", "row-title"), javaPath), Ui.hSpacer(), browseJava);
        javaRow.setAlignment(Pos.CENTER_LEFT);
        javaRow.setPadding(new Insets(10, 0, 10, 0));

        Label javaHint = new Label("启动时会核对版本要求，所选 Java 版本不匹配时会自动选择可用的运行时");
        javaHint.getStyleClass().add("caption");

        MSlider memory = new MSlider(1024, 16384, 512, app.state().memoryMb.get());
        memory.setPrefWidth(220);

        Label memoryValue = new Label(gigabytes(app.state().memoryMb.get()));
        memoryValue.getStyleClass().add("value-text");

        memory.onChange(selected -> {
            int mb = (int) Math.round(selected / 512.0) * 512;
            app.state().memoryMb.set(mb);
            memoryValue.setText(gigabytes(mb));
        });

        HBox memoryRow = new HBox(14, memory, memoryValue);
        memoryRow.setAlignment(Pos.CENTER_RIGHT);

        VBox card = card(0,
                directoryRow,
                Ui.divider(),
                javaRow,
                Ui.divider(),
                settingRow("内存分配", "为游戏进程预留的最大堆内存", memoryRow),
                javaHint);
        return card;
    }

    /// Lets the user pick the Java executable used when launching.
    private void chooseJava() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("选择 java 可执行文件");
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("Java 可执行文件", "java.exe", "java", "javaw.exe"),
                new FileChooser.ExtensionFilter("所有文件", "*.*"));
        File current = new File(app.state().javaPath.get());
        File directory = current.isDirectory() ? current : current.getParentFile();
        if (directory != null && directory.isDirectory()) {
            chooser.setInitialDirectory(directory);
        }
        File selected = chooser.showOpenDialog(app.window());
        if (selected == null) {
            return;
        }
        String path = selected.getAbsolutePath();
        if (selected.isDirectory()) {
            File bin = new File(selected, "bin/java.exe");
            if (bin.isFile()) {
                path = bin.getAbsolutePath();
            }
        }
        app.state().javaPath.set(path);
        app.refreshAll();
        app.toast("Java 路径已更新");
    }

    /// Download source priority and worker count.
    private Node downloadCard() {
        List<String> labels = new ArrayList<>();
        for (MirrorSource source : MirrorSource.values()) {
            labels.add(source.label());
        }
        Segmented source = new Segmented(labels.toArray(String[]::new));
        source.compact();
        source.select(app.state().mirror.get().label());
        source.onChange(label -> {
            MirrorSource selected = MirrorSource.fromLabel(label);
            app.state().mirror.set(selected);
            app.toast("下载源已切换为 " + selected.label());
        });

        MSlider threads = new MSlider(1, 32, 1, app.state().downloadThreads.get());
        threads.setPrefWidth(220);
        Label threadValue = new Label(app.state().downloadThreads.get() + " 线程");
        threadValue.getStyleClass().add("value-text");
        threads.onChange(selected -> {
            int count = (int) Math.round(selected);
            app.state().downloadThreads.set(count);
            threadValue.setText(count + " 线程");
        });
        HBox threadRow = new HBox(14, threads, threadValue);
        threadRow.setAlignment(Pos.CENTER_RIGHT);

        Label hint = new Label("优先使用 BMCLAPI 加速，官方源自动作为备用；文件下载完成后会校验 SHA-1");
        hint.getStyleClass().add("caption");

        return card(0,
                settingRow("下载源", "版本元数据与游戏文件的首选镜像", source),
                Ui.divider(),
                settingRow("下载线程", "并行下载的线程数，默认 16", threadRow),
                hint);
    }

    /// Opens a URL in the default browser.
    private void openUrl(String url) {
        try {
            java.awt.Desktop.getDesktop().browse(java.net.URI.create(url));
        } catch (java.io.IOException | UnsupportedOperationException exception) {
            app.toast("无法打开网页: " + url);
        }
    }

    /// Window size, JVM arguments, memory recommendation and crash reports.
    private Node launchCard() {
        TextField width = resolutionField(app.state().windowWidth.get(), 320, 3840,
                app.state().windowWidth::set);
        TextField height = resolutionField(app.state().windowHeight.get(), 240, 2160,
                app.state().windowHeight::set);
        HBox resolution = new HBox(8, width, styled("×", "caption"), height);
        resolution.setAlignment(Pos.CENTER_RIGHT);

        MSwitch fullscreen = new MSwitch(app.state().fullscreen.get());
        fullscreen.onChange(value -> app.state().fullscreen.set(value));

        Label memoryHint = new Label(autoMemoryHint(app.state().autoMemory.get()));
        memoryHint.getStyleClass().add("caption");
        MSwitch autoMemory = new MSwitch(app.state().autoMemory.get());
        autoMemory.onChange(value -> {
            app.state().autoMemory.set(value);
            memoryHint.setText(autoMemoryHint(value));
        });

        TextField jvmArgs = new TextField(app.state().jvmArgs.get());
        jvmArgs.setPromptText("-XX:+UseG1GC -Dfile.encoding=UTF-8");
        jvmArgs.getStyleClass().add("text-field");
        jvmArgs.setPrefWidth(420);
        jvmArgs.setMaxWidth(420);
        jvmArgs.textProperty().addListener((observable, oldValue, newValue) ->
                app.state().jvmArgs.set(newValue == null ? "" : newValue.trim()));

        Label hint = new Label("分辨率以 --width/--height 传给游戏；全屏等价于追加 --fullscreen；"
                + "游戏异常退出时崩溃报告会归档到「游戏目录/crash-reports」");
        hint.getStyleClass().add("caption");

        return card(0,
                settingRow("窗口分辨率", "游戏窗口初始大小（像素）", resolution),
                Ui.divider(),
                settingRow("全屏启动", "启动后直接进入全屏", fullscreen),
                Ui.divider(),
                settingRow("自动内存", "按物理内存推荐堆大小，覆盖「游戏」中的手动分配", autoMemory),
                memoryHint,
                Ui.divider(),
                settingRow("JVM 参数", "追加到每次启动，空白分隔", jvmArgs),
                hint);
    }

    /// Describes the current memory recommendation.
    ///
    /// @param automatic whether the automatic recommendation is enabled
    /// @return hint text shown below the toggle
    private String autoMemoryHint(boolean automatic) {
        if (automatic) {
            return "自动推荐：" + MemoryAdvisor.describe(app.state().memoryMb.get());
        }
        return "手动分配 " + gigabytes(app.state().memoryMb.get()) + "，可在「游戏」中调整滑块";
    }

    /// Creates a small numeric field for a launch option.
    ///
    /// @param value initial value
    /// @param min   smallest accepted value
    /// @param max   largest accepted value
    /// @param sink  receiver for accepted values
    /// @return configured text field
    private TextField resolutionField(int value, int min, int max, java.util.function.IntConsumer sink) {
        TextField field = new TextField(String.valueOf(value));
        field.getStyleClass().add("text-field");
        field.setPrefWidth(92);
        field.setMaxWidth(92);
        field.textProperty().addListener((observable, oldValue, newValue) -> {
            if (newValue == null || newValue.isBlank()) {
                return;
            }
            if (!newValue.matches("\\d{1,4}")) {
                field.setText(oldValue);
                return;
            }
            int parsed = Integer.parseInt(newValue);
            if (parsed < min || parsed > max) {
                return;
            }
            sink.accept(parsed);
        });
        return field;
    }

    /// Launcher behavior toggles.
    private Node launcherCard() {
        MSwitch autoUpdate = new MSwitch(true);
        autoUpdate.onChange(value -> app.toast("自动检查更新：" + (value ? "开启" : "关闭")));

        MSwitch snapshots = new MSwitch(false);
        snapshots.onChange(value -> app.toast("快照版本：" + (value ? "在下载页显示" : "隐藏")));

        VBox card = card(0,
                settingRow("自动检查更新", "启动器启动时检查新版本", autoUpdate),
                Ui.divider(),
                settingRow("显示快照版本", "在下载页展示开发中版本", snapshots));
        return card;
    }

    /// Version and update information.
    private Node aboutCard() {
        MButton checkUpdate = MButton.outlined("检查更新", "update")
                .onAction(() -> app.toast("当前已是最新版本 v0.8.1"));
        MButton logs = MButton.text("打开日志目录", "folder_open")
                .onAction(() -> app.toast("演示模式：未关联真实日志目录"));

        VBox card = card(0,
                settingRow("Craft Launcher", "Material 风格模板 · v0.8.1", Ui.chip("模板版")),
                Ui.divider(),
                settingRow("界面语言", "简体中文", null),
                Ui.divider(),
                settingRow("日志", "排查启动问题", logs),
                Ui.divider(),
                settingRow("版本更新", "检查是否有新的启动器版本", checkUpdate));
        return card;
    }

    /// Formats megabytes as gigabytes.
    private String gigabytes(int mb) {
        return String.format("%.1f GB", mb / 1024.0);
    }

    /// Small helper for a styled label.
    private Label styled(String text, String styleClass) {
        Label label = new Label(text);
        label.getStyleClass().add(styleClass);
        return label;
    }
}
