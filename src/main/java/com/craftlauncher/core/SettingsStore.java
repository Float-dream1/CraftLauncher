package com.craftlauncher.core;

import com.craftlauncher.download.MirrorSource;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/// Persists launcher preferences to `%USERPROFILE%\.craftlauncher\config.json`.
///
/// Loading is best effort: a missing or malformed file simply keeps the defaults.
public final class SettingsStore {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_FILE =
            Path.of(System.getProperty("user.home"), ".craftlauncher", "config.json");

    private SettingsStore() {
    }

    /// Location of the persisted preferences.
    ///
    /// @return the configuration file path
    public static Path configFile() {
        return CONFIG_FILE;
    }

    /// Loads persisted preferences into the state.
    ///
    /// @param state mutable application state to fill
    /// @return whether an existing configuration file was read
    public static boolean load(AppState state) {
        if (!Files.isRegularFile(CONFIG_FILE)) {
            return false;
        }
        try {
            String json = Files.readString(CONFIG_FILE, StandardCharsets.UTF_8);
            Data data = GSON.fromJson(json, Data.class);
            if (data == null) {
                return false;
            }
            apply(state, data);
            return true;
        } catch (IOException | JsonParseException exception) {
            System.err.println("[settings] 读取配置失败: " + exception.getMessage());
            return false;
        }
    }

    /// Writes the current preferences; failures are reported but never fatal.
    ///
    /// @param state state to serialize
    public static void save(AppState state) {
        Data data = new Data();
        data.theme = state.theme.get() == null ? Theme.LIGHT.name() : state.theme.get().name();
        data.memoryMb = state.memoryMb.get();
        data.gameDirectory = state.gameDirectory.get();
        data.javaPath = state.javaPath.get();
        data.language = state.language.get();
        data.mirror = state.mirror.get() == null ? MirrorSource.BMCLAPI.name() : state.mirror.get().name();
        data.downloadThreads = state.downloadThreads.get();
        data.windowWidth = state.windowWidth.get();
        data.windowHeight = state.windowHeight.get();
        data.fullscreen = state.fullscreen.get();
        data.autoMemory = state.autoMemory.get();
        data.jvmArgs = state.jvmArgs.get();
        try {
            Path parent = CONFIG_FILE.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Path temporary = CONFIG_FILE.resolveSibling("config.json.tmp");
            Files.writeString(temporary, GSON.toJson(data), StandardCharsets.UTF_8);
            try {
                Files.move(temporary, CONFIG_FILE,
                        StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, CONFIG_FILE, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException exception) {
            System.err.println("[settings] 保存配置失败: " + exception.getMessage());
        }
    }

    /// Applies parsed preferences, tolerating unknown or missing values.
    private static void apply(AppState state, Data data) {
        Theme theme = parseEnum(Theme.class, data.theme);
        if (theme != null) {
            state.theme.set(theme);
        }
        MirrorSource mirror = parseEnum(MirrorSource.class, data.mirror);
        if (mirror != null) {
            state.mirror.set(mirror);
        }
        if (data.memoryMb != null && data.memoryMb > 0) {
            state.memoryMb.set(Math.clamp(data.memoryMb, 512, 65536));
        }
        if (data.gameDirectory != null && !data.gameDirectory.isBlank()) {
            state.gameDirectory.set(data.gameDirectory);
        }
        if (data.javaPath != null) {
            state.javaPath.set(data.javaPath);
        }
        if (data.language != null && !data.language.isBlank()) {
            state.language.set(data.language);
        }
        if (data.downloadThreads != null && data.downloadThreads > 0) {
            state.downloadThreads.set(Math.clamp(data.downloadThreads, 1, 64));
        }
        if (data.windowWidth != null && data.windowWidth > 0) {
            state.windowWidth.set(Math.clamp(data.windowWidth, 320, 3840));
        }
        if (data.windowHeight != null && data.windowHeight > 0) {
            state.windowHeight.set(Math.clamp(data.windowHeight, 240, 2160));
        }
        if (data.fullscreen != null) {
            state.fullscreen.set(data.fullscreen);
        }
        if (data.autoMemory != null) {
            state.autoMemory.set(data.autoMemory);
        }
        if (data.jvmArgs != null) {
            state.jvmArgs.set(data.jvmArgs.trim());
        }
    }

    /// Parses an enum constant name, returning `null` for unknown values.
    private static <T extends Enum<T>> T parseEnum(Class<T> type, String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        try {
            return Enum.valueOf(type, name.trim());
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    /// Serialized representation of the persisted preferences.
    private static final class Data {
        String theme;
        Integer memoryMb;
        String gameDirectory;
        String javaPath;
        String language;
        String mirror;
        Integer downloadThreads;
        Integer windowWidth;
        Integer windowHeight;
        Boolean fullscreen;
        Boolean autoMemory;
        String jvmArgs;
    }
}
