package com.craftlauncher.debug;

import com.craftlauncher.core.AppState;
import com.craftlauncher.core.SettingsStore;
import com.craftlauncher.core.Theme;
import com.craftlauncher.download.MirrorSource;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/// Headless check for the settings store: saves a configuration, reloads it and
/// restores whatever file existed before.
public final class SettingsProbe {

    private SettingsProbe() {
    }

    /// Runs the persistence self test.
    ///
    /// @return `0` when the round trip succeeds
    public static int run() {
        Path file = SettingsStore.configFile();
        byte[] backup = null;
        try {
            if (Files.isRegularFile(file)) {
                backup = Files.readAllBytes(file);
            }
            Files.deleteIfExists(file);

            AppState saved = AppState.demo();
            saved.theme.set(Theme.LIGHT);
            saved.memoryMb.set(6144);
            saved.gameDirectory.set("C:\\tmp\\craft-game");
            saved.javaPath.set("C:\\Program Files\\Eclipse Adoptium\\jdk-21.0.13.10002-hotspot\\bin\\java.exe");
            saved.language.set("简体中文");
            saved.mirror.set(MirrorSource.OFFICIAL);
            saved.downloadThreads.set(8);
            saved.windowWidth.set(1600);
            saved.windowHeight.set(900);
            saved.fullscreen.set(true);
            saved.autoMemory.set(true);
            saved.jvmArgs.set("-XX:+UseG1GC -Dfoo=bar");
            SettingsStore.save(saved);
            System.out.println("[settings] file " + file);
            if (!Files.isRegularFile(file)) {
                System.out.println("[settings] FAIL 配置文件未生成");
                return 1;
            }
            System.out.println("[settings] json:");
            System.out.print(Files.readString(file, StandardCharsets.UTF_8));

            AppState loaded = AppState.demo();
            boolean read = SettingsStore.load(loaded);
            boolean pass = read
                    && loaded.theme.get() == Theme.LIGHT
                    && loaded.memoryMb.get() == 6144
                    && "C:\\tmp\\craft-game".equals(loaded.gameDirectory.get())
                    && saved.javaPath.get().equals(loaded.javaPath.get())
                    && loaded.mirror.get() == MirrorSource.OFFICIAL
                    && loaded.downloadThreads.get() == 8
                    && loaded.windowWidth.get() == 1600
                    && loaded.windowHeight.get() == 900
                    && loaded.fullscreen.get()
                    && loaded.autoMemory.get()
                    && "-XX:+UseG1GC -Dfoo=bar".equals(loaded.jvmArgs.get());
            System.out.println("[settings] loaded=" + read
                    + " theme=" + loaded.theme.get()
                    + " memoryMb=" + loaded.memoryMb.get()
                    + " gameDirectory=" + loaded.gameDirectory.get()
                    + " javaPath=" + loaded.javaPath.get()
                    + " mirror=" + loaded.mirror.get()
                    + " threads=" + loaded.downloadThreads.get());
            System.out.println(pass ? "[settings] PASS" : "[settings] FAIL");
            return pass ? 0 : 1;
        } catch (Exception exception) {
            exception.printStackTrace();
            return 1;
        } finally {
            try {
                Files.deleteIfExists(file);
                if (backup != null) {
                    Files.createDirectories(file.getParent());
                    Files.write(file, backup);
                }
            } catch (Exception ignored) {
                // Restoring is best effort only.
            }
        }
    }
}
