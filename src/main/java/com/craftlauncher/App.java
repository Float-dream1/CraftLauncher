package com.craftlauncher;

import com.craftlauncher.core.AppState;
import com.craftlauncher.core.ScreenId;
import com.craftlauncher.core.SettingsStore;
import com.craftlauncher.core.Theme;
import com.craftlauncher.download.AssetIndex;
import com.craftlauncher.download.DownloadProgress;
import com.craftlauncher.download.DownloadService;
import com.craftlauncher.download.GamePaths;
import com.craftlauncher.download.InstallReport;
import com.craftlauncher.download.ProgressListener;
import com.craftlauncher.download.VerifyReport;
import com.craftlauncher.download.VersionDetails;
import com.craftlauncher.download.VersionResolution;
import com.craftlauncher.launch.AssetMaterializer;
import com.craftlauncher.launch.GameProcess;
import com.craftlauncher.launch.JavaRuntime;
import com.craftlauncher.launch.LaunchCommand;
import com.craftlauncher.launch.NativeExtractor;
import com.craftlauncher.launch.RuntimeInstaller;
import com.craftlauncher.loader.InstallerJarInstaller;
import com.craftlauncher.loader.LiteLoaderInstaller;
import com.craftlauncher.loader.LoaderInstaller;
import com.craftlauncher.loader.LoaderVersion;
import com.craftlauncher.loader.MetaProfileInstaller;
import com.craftlauncher.loader.OptiFineInstaller;
import com.craftlauncher.model.GameVersion;
import com.craftlauncher.mod.Mods;
import com.craftlauncher.overlay.TaskDialog;
import com.craftlauncher.overlay.VerifyDialog;
import com.craftlauncher.screen.AccountsScreen;
import com.craftlauncher.screen.DownloadsScreen;
import com.craftlauncher.screen.HomeScreen;
import com.craftlauncher.screen.ModsScreen;
import com.craftlauncher.screen.Screen;
import com.craftlauncher.screen.SettingsScreen;
import com.craftlauncher.screen.VersionsScreen;
import com.craftlauncher.ui.ModalHost;
import com.craftlauncher.ui.NavRail;
import com.craftlauncher.ui.Snackbar;
import com.craftlauncher.ui.TopBar;
import com.craftlauncher.ui.WindowChrome;
import javafx.animation.FadeTransition;
import javafx.animation.ParallelTransition;
import javafx.animation.PauseTransition;
import javafx.animation.TranslateTransition;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Duration;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

/// Application shell: the navigation rail, top bar, screen host and overlays.
public final class App extends Application {
    private final AppState state = AppState.demo();
    private final DownloadService downloads = new DownloadService(state);

    private Stage stage;
    private Scene scene;
    private TopBar topBar;
    private NavRail navRail;
    private StackPane contentHost;
    private Snackbar snackbar;
    private ModalHost modal;
    private ScreenId currentId = ScreenId.HOME;
    private volatile GameProcess runningGame;
    private PauseTransition saveTimer;

    @Override
    public void start(Stage primaryStage) {
        this.stage = primaryStage;
        boolean loaded = SettingsStore.load(state);
        if (!loaded || state.javaPath.get() == null || state.javaPath.get().isBlank()) {
            state.javaPath.set(defaultJavaPath());
        }
        state.syncInstalled();
        stage.initStyle(StageStyle.UNDECORATED);
        stage.setTitle("Craft Launcher");
        stage.setMinWidth(960);
        stage.setMinHeight(640);

        WindowChrome chrome = new WindowChrome(stage);
        navRail = new NavRail(this);
        topBar = new TopBar(this, chrome);
        chrome.attachDrag(topBar.node());

        BorderPane shell = new BorderPane();
        shell.getStyleClass().add("shell");
        shell.setLeft(navRail.node());

        contentHost = new StackPane();
        contentHost.getStyleClass().add("content-host");

        VBox main = new VBox(topBar.node(), contentHost);
        VBox.setVgrow(contentHost, Priority.ALWAYS);
        shell.setCenter(main);

        snackbar = new Snackbar();
        modal = new ModalHost();

        StackPane root = new StackPane(shell, snackbar.node(), modal);
        root.getStyleClass().add("root-pane");
        root.setStyle("-fx-font-family: '" + pickFont() + "';");

        scene = new Scene(root, 1180, 760);
        scene.getStylesheets().add(stylesheet("/com/craftlauncher/styles/base.css"));
        applyThemeStylesheet(state.theme.get());
        chrome.installResize(scene);

        stage.setScene(scene);
        stage.centerOnScreen();
        stage.show();

        navigate(ScreenId.HOME);
        applyStartupOverrides();
        installPersistence();
    }

    /// Resolves the Java runtime used when no explicit path is configured.
    private static String defaultJavaPath() {
        try {
            return JavaRuntime.resolve("", 0).executable().toString();
        } catch (RuntimeException ignored) {
            return System.getProperty("java.home");
        }
    }

    /// Saves preferences whenever a persisted setting changes.
    private void installPersistence() {
        state.theme.addListener((observable, oldValue, newValue) -> scheduleSave());
        state.mirror.addListener((observable, oldValue, newValue) -> scheduleSave());
        state.memoryMb.addListener((observable, oldValue, newValue) -> scheduleSave());
        state.downloadThreads.addListener((observable, oldValue, newValue) -> scheduleSave());
        state.gameDirectory.addListener((observable, oldValue, newValue) -> scheduleSave());
        state.javaPath.addListener((observable, oldValue, newValue) -> scheduleSave());
        state.language.addListener((observable, oldValue, newValue) -> scheduleSave());
        state.windowWidth.addListener((observable, oldValue, newValue) -> scheduleSave());
        state.windowHeight.addListener((observable, oldValue, newValue) -> scheduleSave());
        state.fullscreen.addListener((observable, oldValue, newValue) -> scheduleSave());
        state.autoMemory.addListener((observable, oldValue, newValue) -> scheduleSave());
        state.jvmArgs.addListener((observable, oldValue, newValue) -> scheduleSave());
        stage.setOnCloseRequest(event -> SettingsStore.save(state));
    }

    /// Debounces configuration writes so slider drags do not spam the disk.
    private void scheduleSave() {
        if (saveTimer == null) {
            saveTimer = new PauseTransition(Duration.millis(400));
            saveTimer.setOnFinished(event -> SettingsStore.save(state));
        }
        saveTimer.playFromStart();
    }

    /// Applies optional developer overrides (`CRAFT_SCREEN`, `CRAFT_THEME`) for previews.
    private void applyStartupOverrides() {
        if ("1".equals(System.getenv("CRAFT_SNAPSHOT_TALL"))) {
            // Tall snapshots capture long settings pages that are otherwise below the fold.
            stage.setHeight(1400);
        }
        String screen = System.getenv("CRAFT_SCREEN");
        if (screen != null && !screen.isBlank()) {
            try {
                navigate(ScreenId.valueOf(screen.trim().toUpperCase(java.util.Locale.ROOT)));
            } catch (IllegalArgumentException ignored) {
                // Unknown screen names simply keep the home screen.
            }
        }
        String theme = System.getenv("CRAFT_THEME");
        if (theme != null && theme.equalsIgnoreCase("LIGHT")) {
            setTheme(Theme.LIGHT);
        }
        String launchTarget = System.getenv("CRAFT_LAUNCH");
        if (launchTarget != null && !launchTarget.isBlank()) {
            Platform.runLater(() -> {
                GameVersion version = "1".equals(launchTarget.trim())
                        ? state.selectedVersion.get()
                        : findVersion(launchTarget.trim());
                System.out.println("[launch-hook] target=" + launchTarget.trim()
                        + " resolved=" + (version == null ? "null" : version.gameVersion()));
                if (version != null) {
                    launch(version);
                } else {
                    toast("找不到版本: " + launchTarget.trim());
                }
            });
        }
        if ("1".equals(System.getenv("CRAFT_DIALOG"))) {
            javafx.application.Platform.runLater(() -> showModal(
                    com.craftlauncher.overlay.AccountDialog.create(this, this::closeModal), false));
        }
        if ("1".equals(System.getenv("CRAFT_CREATE"))) {
            Platform.runLater(this::openCreateInstance);
        }
        String installTarget = System.getenv("CRAFT_INSTALL");
        if (installTarget != null && !installTarget.isBlank()) {
            Platform.runLater(() -> installVersion(installTarget.trim()));
        }
        String verifyTarget = System.getenv("CRAFT_VERIFY");
        if (verifyTarget != null && !verifyTarget.isBlank()) {
            Platform.runLater(() -> verifyVersion(verifyTarget.trim()));
        }
        if ("1".equals(System.getenv("CRAFT_DEBUG"))) {
            javafx.application.Platform.runLater(() -> navRail.node().lookupAll(".nav-item").forEach(node -> {
                var bounds = node.localToScreen(node.getBoundsInLocal());
                System.out.println("[nav-bounds] " + node.getUserData() + " " + bounds);
            }));
        }
        String snapshotPath = System.getenv("CRAFT_SNAPSHOT");
        if (snapshotPath != null && !snapshotPath.isBlank()) {
            long delay = 1500;
            String rawDelay = System.getenv("CRAFT_SNAPSHOT_DELAY");
            if (rawDelay != null) {
                try {
                    delay = Long.parseLong(rawDelay.trim());
                } catch (NumberFormatException ignored) {
                    // Keep the default delay.
                }
            }
            javafx.animation.PauseTransition pause = new javafx.animation.PauseTransition(Duration.millis(delay));
            pause.setOnFinished(event -> {
                try {
                    com.craftlauncher.debug.SnapshotWriter.write(
                            scene.snapshot(null), java.nio.file.Path.of(snapshotPath.trim()));
                    System.out.println("[snapshot] saved " + snapshotPath.trim());
                } catch (java.io.IOException exception) {
                    exception.printStackTrace();
                }
            });
            pause.play();
        }
    }

    /// Returns the mutable application state.
    public AppState state() {
        return state;
    }

    /// Returns the download service used for install, verify and repair tasks.
    public DownloadService downloads() {
        return downloads;
    }

    /// Returns a mod manager bound to one isolated instance.
    ///
    /// @param versionId version id of the instance
    /// @return stateless mod service reading `<instanceDir>/mods`
    public Mods mods(String versionId) {
        return new Mods(downloads.paths().instanceDir(versionId));
    }

    /// Mods directory of one instance.
    ///
    /// @param versionId version id of the instance
    /// @return `<instanceDir>/mods`
    public Path instanceMods(String versionId) {
        return downloads.paths().instanceMods(versionId);
    }

    /// Returns the primary window, used by file choosers.
    public javafx.stage.Window window() {
        return stage;
    }

    /// Switches the destination with a short entry animation.
    public void navigate(ScreenId id) {
        Screen screen = switch (id) {
            case HOME -> new HomeScreen(this);
            case VERSIONS -> new VersionsScreen(this);
            case MODS -> new ModsScreen(this);
            case DOWNLOAD -> new DownloadsScreen(this);
            case ACCOUNTS -> new AccountsScreen(this);
            case SETTINGS -> new SettingsScreen(this);
        };
        Node view = screen.build();
        contentHost.getChildren().setAll(view);

        currentId = id;
        navRail.select(id);
        topBar.setTitle(id == ScreenId.HOME ? "Craft Launcher" : id.title());

        view.setOpacity(0);
        view.setTranslateY(10);
        FadeTransition fade = new FadeTransition(Duration.millis(180), view);
        fade.setToValue(1);
        TranslateTransition slide = new TranslateTransition(Duration.millis(200), view);
        slide.setToY(0);
        new ParallelTransition(fade, slide).play();
    }

    /// Rebuilds the current screen and refreshes global chrome.
    public void refreshAll() {
        topBar.refreshAvatar();
        navigate(currentId);
    }

    /// Applies a theme and updates the stylesheet plus chrome icons.
    public void setTheme(Theme theme) {
        state.theme.set(theme);
        applyThemeStylesheet(theme);
        topBar.refreshThemeButton();
    }

    /// Shows a transient message at the bottom of the window.
    public void toast(String message) {
        snackbar.show(message);
    }

    /// Shows a modal card over the whole window.
    public void showModal(Node card, boolean dismissible) {
        modal.show(card, dismissible);
    }

    /// Closes the modal layer, if open.
    public void closeModal() {
        modal.close();
    }

    /// Starts a version: prepares files, extracts natives, builds the command and
    /// launches the game process.
    ///
    /// @param version instance to start
    public void launch(GameVersion version) {
        if (isGameRunning()) {
            toast("已有游戏在运行，请先停止");
            return;
        }
        state.selectedVersion.set(version);
        String versionId = version.gameVersion();
        String accountName = state.activeAccount.get() == null ? "玩家" : state.activeAccount.get().name();
        String subtitle = (version.name().equals(versionId) ? versionId : version.name() + "  ·  " + versionId)
                + "  ·  " + accountName;
        TaskDialog dialog = new TaskDialog("正在启动", subtitle, this::closeModal);
        AtomicBoolean cancelled = cancelHandler(dialog);
        showModal(dialog.node(), false);
        Thread worker = new Thread(() -> {
            try {
                GamePaths paths = downloads.paths();
                dialog.update(new DownloadProgress("检查游戏文件", 0, 1, 0, -1, 0, versionId));
                VersionResolution resolution = downloads.prepareResolution(versionId,
                        progress(dialog), cancelled::get);
                VerifyReport verify = downloads.verify(versionId, progress(dialog), cancelled::get);
                if (!verify.healthy()) {
                    downloads.repair(versionId, progress(dialog), cancelled::get);
                }
                VersionDetails details = resolution.details();
                JavaRuntime runtime = new RuntimeInstaller(state)
                        .ensure(details.javaComponent(), details.javaMajor(), progress(dialog), cancelled::get);
                assertRuntime(runtime, details);
                Path instanceDirectory = paths.instanceDir(resolution.id());
                Path natives = NativeExtractor.extract(paths, details, progress(dialog), cancelled::get);
                AssetIndex index = downloads.localAssetIndex(versionId);
                Path assetsRoot = index == null
                        ? paths.assets()
                        : AssetMaterializer.prepare(paths, instanceDirectory, details.assetIndexId(), index,
                                progress(dialog), cancelled::get);
                if (cancelled.get()) {
                    throw new CancellationException("已取消");
                }
                LaunchCommand command = LaunchCommand.build(state, paths, resolution, assetsRoot, natives, runtime);
                java.time.LocalDateTime startedAt = java.time.LocalDateTime.now();
                Process process = new ProcessBuilder(command.command())
                        .directory(instanceDirectory.toFile())
                        .redirectErrorStream(true)
                        .redirectOutput(ProcessBuilder.Redirect.appendTo(command.logFile().toFile()))
                        .start();
                GameProcess game = new GameProcess(versionId, process, command.logFile());
                runningGame = game;
                watchGame(game, instanceDirectory, startedAt);
                Platform.runLater(() -> {
                    closeModal();
                    refreshAll();
                    toast("游戏已启动 · 日志 " + command.logFile().getFileName());
                });
            } catch (CancellationException exception) {
                Platform.runLater(() -> {
                    closeModal();
                    toast("已取消启动");
                });
            } catch (Exception exception) {
                fail(exception, "启动失败");
            }
        }, "craft-launch");
        worker.setDaemon(true);
        worker.start();
    }

    /// Whether a game process started by this launcher is still running.
    ///
    /// @return `true` while the game runs
    public boolean isGameRunning() {
        GameProcess game = runningGame;
        return game != null && game.isAlive();
    }

    /// Version id of the running game, or `null`.
    ///
    /// @return running version id
    public String runningVersionId() {
        GameProcess game = runningGame;
        return game == null || !game.isAlive() ? null : game.versionId();
    }

    /// Whether the given instance is the one currently running.
    ///
    /// @param version instance to test
    /// @return `true` when the game of this instance runs
    public boolean isRunning(GameVersion version) {
        String running = runningVersionId();
        return running != null && running.equals(version.gameVersion());
    }

    /// Stops the running game and reports the state transition.
    public void stopGame() {
        GameProcess game = runningGame;
        if (game == null || !game.isAlive()) {
            toast("没有正在运行的游戏");
            return;
        }
        toast("正在停止游戏…");
        Thread stopper = new Thread(() -> {
            game.stop();
            Platform.runLater(this::refreshAll);
        }, "craft-stop");
        stopper.setDaemon(true);
        stopper.start();
    }

    /// Watches the game process and reports its exit code.
    ///
    /// A non-zero exit also archives the newest crash report the game wrote into
    /// the shared `<gameDir>/crash-reports/` folder, so it survives later cleanup.
    ///
    /// @param game              running game
    /// @param instanceDirectory isolated game directory of the instance
    /// @param startedAt         launch time used to find new crash reports
    private void watchGame(GameProcess game, java.nio.file.Path instanceDirectory,
                           java.time.LocalDateTime startedAt) {
        Thread watcher = new Thread(() -> {
            try {
                int exitCode = game.process().waitFor();
                java.nio.file.Path archived = null;
                if (exitCode != 0) {
                    archived = com.craftlauncher.launch.CrashArchiver.archive(
                            downloads.paths(), game.versionId(), instanceDirectory, startedAt);
                }
                final java.nio.file.Path report = archived;
                Platform.runLater(() -> {
                    if (runningGame == game) {
                        runningGame = null;
                    }
                    refreshAll();
                    String base = exitCode == 0 ? "游戏已退出" : "游戏异常退出（退出码 " + exitCode + "）";
                    toast(report == null ? base : base + " · 崩溃报告已归档 " + report.getFileName());
                });
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
        }, "craft-watch");
        watcher.setDaemon(true);
        watcher.start();
    }

    /// Fails the launch when the selected runtime is older than required.
    private void assertRuntime(JavaRuntime runtime, VersionDetails details) {
        int required = details.javaMajor();
        if (required > 0 && runtime.major() > 0 && runtime.major() < required) {
            throw new IllegalStateException("需要 Java " + required + " 或更高版本，"
                    + "当前运行时为 Java " + runtime.major() + "（" + runtime.executable() + "）");
        }
    }

    /// Resolves an instance by version id or display name.
    ///
    /// @param idOrName version id or instance name
    /// @return the matching instance, or `null` when unknown
    public GameVersion findVersion(String idOrName) {
        for (GameVersion version : state.versions) {
            if (version.gameVersion().equals(idOrName) || version.name().equals(idOrName)) {
                return version;
            }
        }
        return null;
    }

    /// Downloads a version from the preferred mirror, including assets and libraries.
    ///
    /// @param versionId manifest version id, e.g. `1.21.4`
    public void installVersion(String versionId) {
        TaskDialog dialog = new TaskDialog("正在安装",
                versionId + "  ·  " + state.mirror.get().label() + "  ·  " + state.downloadThreads.get() + " 线程",
                this::closeModal);
        AtomicBoolean cancelled = cancelHandler(dialog);
        showModal(dialog.node(), false);
        Thread worker = new Thread(() -> {
            try {
                InstallReport report = downloads.install(versionId, progress(dialog), cancelled::get);
                Platform.runLater(() -> {
                    state.syncInstalled();
                    closeModal();
                    refreshAll();
                    toast("安装完成 · 共下载 " + report.downloaded() + " 个文件");
                });
            } catch (CancellationException exception) {
                Platform.runLater(() -> {
                    closeModal();
                    toast("已取消安装");
                });
            } catch (Exception exception) {
                fail(exception, "安装失败");
            }
        }, "craft-install");
        worker.setDaemon(true);
        worker.start();
    }

    /// Installs a mod loader for a Minecraft version.
    ///
    /// @param target loader build chosen in the create-instance dialog
    public void installLoader(LoaderVersion target) {
        TaskDialog dialog = new TaskDialog("正在安装 " + target.loader().label(),
                target.mcVersion() + "  ·  " + target.loaderVersion() + "  ·  "
                        + state.mirror.get().label() + "  ·  " + state.downloadThreads.get() + " 线程",
                this::closeModal);
        AtomicBoolean cancelled = cancelHandler(dialog);
        showModal(dialog.node(), false);
        Thread worker = new Thread(() -> {
            try {
                LoaderInstaller installer = installerFor(target);
                String installedId = installer.install(target, progress(dialog), cancelled::get);
                Platform.runLater(() -> {
                    state.syncInstalled();
                    closeModal();
                    refreshAll();
                    toast(target.loader().label() + " 安装完成 · " + installedId);
                });
            } catch (CancellationException exception) {
                Platform.runLater(() -> {
                    closeModal();
                    toast("已取消安装");
                });
            } catch (Exception exception) {
                fail(exception, target.loader().label() + " 安装失败");
            }
        }, "craft-loader-install");
        worker.setDaemon(true);
        worker.start();
    }

    /// Picks the installer implementation for a loader family.
    private LoaderInstaller installerFor(LoaderVersion target) {
        return switch (target.loader()) {
            case FABRIC, QUILT -> new MetaProfileInstaller(state, downloads);
            case FORGE, NEOFORGE -> new InstallerJarInstaller(state, downloads);
            case OPTIFINE -> new OptiFineInstaller(state, downloads);
            case LITELOADER -> new LiteLoaderInstaller(state, downloads);
        };
    }

    /// Opens the create-instance wizard (shared by the version screen and the
    /// `CRAFT_CREATE` dev hook).
    public void openCreateInstance() {
        String presetVersion = System.getenv("CRAFT_CREATE_MC");
        com.craftlauncher.overlay.CreateInstanceDialog dialog =
                new com.craftlauncher.overlay.CreateInstanceDialog(this,
                        presetVersion == null || presetVersion.isBlank() ? null : presetVersion.trim(),
                        this::closeModal);
        String preset = System.getenv("CRAFT_CREATE_LOADER");
        if (preset != null && !preset.isBlank()) {
            try {
                dialog.preset(com.craftlauncher.loader.ModLoader.valueOf(
                        preset.trim().toUpperCase(java.util.Locale.ROOT)));
            } catch (IllegalArgumentException ignored) {
                // Unknown loader id in the dev hook, keep the default selection.
            }
        }
        showModal(dialog.node(), true);
    }

    /// Checks an installed version without downloading anything.
    ///
    /// @param versionId installed version id
    public void verifyVersion(String versionId) {
        TaskDialog dialog = new TaskDialog("完整性校验", versionId + "  ·  只检查本地文件", this::closeModal);
        AtomicBoolean cancelled = cancelHandler(dialog);
        showModal(dialog.node(), false);
        Thread worker = new Thread(() -> {
            try {
                VerifyReport report = downloads.verify(versionId, progress(dialog), cancelled::get);
                Platform.runLater(() -> {
                    closeModal();
                    toast(report.healthy() ? "校验通过 · 文件完整"
                            : "发现 " + report.missing() + " 个缺失文件");
                    VerifyDialog verifyDialog = new VerifyDialog(report, this::closeModal,
                            () -> {
                                closeModal();
                                repairVersion(versionId);
                            });
                    showModal(verifyDialog.node(), true);
                });
            } catch (CancellationException exception) {
                Platform.runLater(() -> {
                    closeModal();
                    toast("已取消校验");
                });
            } catch (Exception exception) {
                fail(exception, "校验失败");
            }
        }, "craft-verify");
        worker.setDaemon(true);
        worker.start();
    }

    /// Downloads only the files that are missing or corrupt.
    ///
    /// @param versionId version to repair
    public void repairVersion(String versionId) {
        TaskDialog dialog = new TaskDialog("正在补全文件",
                versionId + "  ·  " + state.mirror.get().label() + "  ·  " + state.downloadThreads.get() + " 线程",
                this::closeModal);
        AtomicBoolean cancelled = cancelHandler(dialog);
        showModal(dialog.node(), false);
        Thread worker = new Thread(() -> {
            try {
                VerifyReport before = downloads.repair(versionId, progress(dialog), cancelled::get);
                Platform.runLater(() -> {
                    state.syncInstalled();
                    closeModal();
                    refreshAll();
                    toast(before.healthy() ? "文件已完整，无需补全"
                            : "补全完成 · 修复 " + before.missing() + " 个文件");
                });
            } catch (CancellationException exception) {
                Platform.runLater(() -> {
                    closeModal();
                    toast("已取消补全");
                });
            } catch (Exception exception) {
                fail(exception, "补全失败");
            }
        }, "craft-repair");
        worker.setDaemon(true);
        worker.start();
    }

    /// Opens the local folder of an instance in the system file explorer.
    ///
    /// @param version instance to reveal
    public void openVersionFolder(GameVersion version) {
        Path directory = downloads.paths().versionDir(version.gameVersion());
        if (!Files.isDirectory(directory)) {
            toast("本地目录不存在: " + version.gameVersion());
            return;
        }
        try {
            java.awt.Desktop.getDesktop().open(directory.toFile());
        } catch (Exception exception) {
            toast("无法打开目录: " + directory);
        }
    }

    /// Wraps a dialog update into a progress listener that hops to the FX thread.
    private ProgressListener progress(TaskDialog dialog) {
        return update -> Platform.runLater(() -> dialog.update(update));
    }

    /// Installs the cancel behaviour shared by every task dialog.
    private AtomicBoolean cancelHandler(TaskDialog dialog) {
        AtomicBoolean cancelled = new AtomicBoolean();
        dialog.onCancel(() -> {
            cancelled.set(true);
            closeModal();
            toast("已取消");
        });
        return cancelled;
    }

    /// Closes the dialog and reports a task failure.
    private void fail(Exception exception, String prefix) {
        exception.printStackTrace();
        String detail = exception.getMessage() == null ? exception.getClass().getSimpleName() : exception.getMessage();
        Platform.runLater(() -> {
            closeModal();
            toast(prefix + ": " + detail);
        });
    }

    /// Swaps the theme stylesheet while keeping `base.css` loaded.
    private void applyThemeStylesheet(Theme theme) {
        scene.getStylesheets().removeIf(url -> url.contains("/theme-"));
        scene.getStylesheets().add(stylesheet("/com/craftlauncher/styles/" + theme.stylesheet()));
    }

    /// Resolves a classpath resource to a stylesheet URL.
    private String stylesheet(String path) {
        var resource = App.class.getResource(path);
        if (resource == null) {
            throw new IllegalStateException("Missing stylesheet: " + path);
        }
        return resource.toExternalForm();
    }

    /// Picks the first CJK-capable UI font available on this system.
    private String pickFont() {
        String[] candidates = {"Microsoft YaHei UI", "Microsoft YaHei", "PingFang SC",
                "Noto Sans CJK SC", "Segoe UI"};
        for (String candidate : candidates) {
            if (Font.getFamilies().contains(candidate)) {
                return candidate;
            }
        }
        return "System";
    }

    @Override
    public void stop() {
        SettingsStore.save(state);
    }
}
