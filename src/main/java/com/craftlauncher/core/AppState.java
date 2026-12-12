package com.craftlauncher.core;

import com.craftlauncher.download.GamePaths;
import com.craftlauncher.download.MirrorSource;
import com.craftlauncher.model.Account;
import com.craftlauncher.model.GameVersion;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/// Mutable application state shared by every screen.
///
/// The template keeps the state in memory and seeds it with demo data. Replace
/// the `demo` factory with real persistence (config file, JSON manifest scan,
/// Microsoft OAuth) when the launcher grows up.
public final class AppState {
    private static final String[] ACCENTS = {"a", "b", "c", "d", "e"};

    /// Currently applied color theme; light is the default for new installations.
    public final ObjectProperty<Theme> theme = new SimpleObjectProperty<>(Theme.LIGHT);

    /// All known accounts; the list is observed by the account screen.
    public final ObservableList<Account> accounts = FXCollections.observableArrayList();

    /// Account used for the next launch.
    public final ObjectProperty<Account> activeAccount = new SimpleObjectProperty<>();

    /// Installed game instances.
    public final ObservableList<GameVersion> versions = FXCollections.observableArrayList();

    /// Instance highlighted on the home screen and in the version list.
    public final ObjectProperty<GameVersion> selectedVersion = new SimpleObjectProperty<>();

    /// Preferred game directory.
    public final StringProperty gameDirectory = new SimpleStringProperty(
            System.getProperty("user.home") + "\\.craftlauncher\\games");

    /// Selected Java runtime.
    public final StringProperty javaPath = new SimpleStringProperty(
            System.getProperty("java.home"));

    /// Maximum heap size in megabytes.
    public final IntegerProperty memoryMb = new SimpleIntegerProperty(4096);

    /// Persisted launcher preferences.
    public final StringProperty language = new SimpleStringProperty("简体中文");

    /// Download mirror used for metadata and files; BMCLAPI is preferred by default.
    public final ObjectProperty<MirrorSource> mirror = new SimpleObjectProperty<>(MirrorSource.BMCLAPI);

    /// Number of parallel download workers.
    public final IntegerProperty downloadThreads = new SimpleIntegerProperty(16);

    /// Requested game window width in pixels.
    public final IntegerProperty windowWidth = new SimpleIntegerProperty(854);

    /// Requested game window height in pixels.
    public final IntegerProperty windowHeight = new SimpleIntegerProperty(480);

    /// Whether the game should start in fullscreen mode.
    public final BooleanProperty fullscreen = new SimpleBooleanProperty(false);

    /// Whether the heap size should be recommended from the physical memory.
    public final BooleanProperty autoMemory = new SimpleBooleanProperty(false);

    /// Extra JVM arguments appended to every launch (whitespace separated).
    public final StringProperty jvmArgs = new SimpleStringProperty("");

    /// Builds the demo state used by the template.
    public static AppState demo() {
        AppState state = new AppState();

        state.accounts.setAll(
                new Account("Steve", Account.AccountType.OFFLINE, "今天 20:14", "a"),
                new Account("Alex", Account.AccountType.MICROSOFT, "昨天 21:40", "b"),
                new Account("Rina", Account.AccountType.OFFLINE, "3 天前", "c"));
        state.activeAccount.set(state.accounts.get(0));

        state.versions.setAll(
                new GameVersion("1.21.4 Fabric", "1.21.4", "Fabric", 42, "今天 20:14", "a"),
                new GameVersion("1.20.1 Forge", "1.20.1", "Forge", 128, "昨天 22:03", "b"),
                new GameVersion("1.19.2 纯净", "1.19.2", "Vanilla", 0, "3 天前", "c"),
                new GameVersion("1.18.2 OptiFine", "1.18.2", "OptiFine", 12, "上周", "d"),
                new GameVersion("1.16.5 Forge", "1.16.5", "Forge", 76, "2 周前", "e"));
        state.selectedVersion.set(state.versions.get(0));

        return state;
    }

    /// Scans the game directory and appends versions that are installed on disk.
    ///
    /// Demo instances are kept so the template still looks populated; real
    /// instances are appended once and never duplicated. Loader instances are
    /// recognised from their version id so the version list can show the
    /// right loader label and a rough mod count. Instances are isolated, so the
    /// mod count is read from each instance's own `mods/` folder.
    public void syncInstalled() {
        GamePaths paths = new GamePaths(Path.of(gameDirectory.get()));
        if (!Files.isDirectory(paths.versions())) {
            return;
        }
        List<GameVersion> discovered = new ArrayList<>();
        try (DirectoryStream<Path> directories = Files.newDirectoryStream(paths.versions())) {
            for (Path directory : directories) {
                if (!Files.isDirectory(directory)) {
                    continue;
                }
                String id = directory.getFileName().toString();
                Path json = paths.versionJson(id);
                if (!Files.isRegularFile(json)) {
                    continue;
                }
                if (!Files.isRegularFile(paths.clientJar(id)) && !inheritsFrom(json)) {
                    continue;
                }
                boolean known = versions.stream().anyMatch(version -> version.gameVersion().equals(id));
                if (!known) {
                    int modCount = countJars(directory.resolve("mods"));
                    discovered.add(new GameVersion(id, id, loaderOf(id), modCount, "已安装", accentFor(id)));
                }
            }
        } catch (IOException ignored) {
            return;
        }
        discovered.sort((left, right) -> left.name().compareToIgnoreCase(right.name()));
        versions.addAll(discovered);
    }

    /// Whether a version document inherits its client jar from a parent version.
    ///
    /// Loader profiles (Fabric, Quilt, Forge, LiteLoader, …) only ship metadata
    /// and reuse the vanilla jar, so they have no jar of their own.
    ///
    /// @param json path to the version document
    /// @return `true` when the document declares `inheritsFrom`
    private static boolean inheritsFrom(Path json) {
        try {
            return java.nio.file.Files.readString(json, java.nio.charset.StandardCharsets.UTF_8)
                    .contains("\"inheritsFrom\"");
        } catch (IOException exception) {
            return false;
        }
    }

    /// Guesses the loader family from a version id.
    ///
    /// @param id installed version id
    /// @return loader label used by the version list
    private static String loaderOf(String id) {
        String lower = id.toLowerCase(java.util.Locale.ROOT);
        if (lower.contains("neoforge")) {
            return "NeoForge";
        }
        if (lower.contains("forge")) {
            return "Forge";
        }
        if (lower.contains("quilt")) {
            return "Quilt";
        }
        if (lower.contains("fabric")) {
            return "Fabric";
        }
        if (lower.contains("optifine")) {
            return "OptiFine";
        }
        if (lower.contains("liteloader")) {
            return "LiteLoader";
        }
        return "Vanilla";
    }

    /// Counts jars inside a directory (used for the mods column).
    private static int countJars(Path directory) {
        if (!Files.isDirectory(directory)) {
            return 0;
        }
        int count = 0;
        try (DirectoryStream<Path> files = Files.newDirectoryStream(directory, "*.jar")) {
            for (Path ignored : files) {
                count++;
            }
        } catch (IOException ignored) {
            return count;
        }
        return count;
    }

    /// Picks a stable accent for a version id.
    private static String accentFor(String id) {
        return ACCENTS[Math.abs(id.hashCode() % ACCENTS.length)];
    }
}
