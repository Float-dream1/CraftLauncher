package com.craftlauncher;

import com.craftlauncher.debug.LaunchProbe;
import com.craftlauncher.debug.LoaderProbe;
import com.craftlauncher.debug.ModProbe;
import com.craftlauncher.debug.OptionsProbe;
import com.craftlauncher.debug.RuntimeProbe;
import com.craftlauncher.debug.Selftest;
import com.craftlauncher.debug.SettingsProbe;
import javafx.application.Application;
import java.nio.file.Path;

/// Process entry point.
///
/// The class intentionally does **not** extend `Application`: keeping the entry
/// point separate from the JavaFX application class allows the launcher to be
/// started from a plain classpath or module path without extra JVM flags.
public final class Launcher {
    private Launcher() {
    }

    /// Starts the JavaFX application, or one of the headless self tests.
    ///
    /// @param args unused
    public static void main(String[] args) {
        configureProxy();
        if ("1".equals(System.getenv("CRAFT_SELFTEST"))) {
            System.exit(new Selftest().run());
        }
        String launchTarget = System.getenv("CRAFT_SELFTEST_LAUNCH");
        if (launchTarget != null && !launchTarget.isBlank()) {
            System.exit(new LaunchProbe().run(launchTarget.trim()));
        }
        String runtimeTarget = System.getenv("CRAFT_SELFTEST_RUNTIME");
        if (runtimeTarget != null && !runtimeTarget.isBlank()) {
            System.exit(new RuntimeProbe().run(runtimeTarget.trim()));
        }
        String loaderTarget = System.getenv("CRAFT_SELFTEST_LOADER");
        if (loaderTarget != null && !loaderTarget.isBlank()) {
            System.exit(new LoaderProbe().run(loaderTarget.trim()));
        }
        if ("1".equals(System.getenv("CRAFT_SELFTEST_SETTINGS"))) {
            System.exit(SettingsProbe.run());
        }
        if ("1".equals(System.getenv("CRAFT_SELFTEST_MODS"))) {
            System.exit(new ModProbe().run());
        }
        if ("1".equals(System.getenv("CRAFT_SELFTEST_MODDEPS"))) {
            System.exit(new ModProbe().runDependencies());
        }
        if ("1".equals(System.getenv("CRAFT_SELFTEST_MODUPDATES"))) {
            System.exit(new ModProbe().runUpdates());
        }
        if ("1".equals(System.getenv("CRAFT_SELFTEST_OPTIONS"))) {
            System.exit(OptionsProbe.run());
        }
        String modsInstall = System.getenv("CRAFT_MODS_INSTALL");
        if (modsInstall != null && !modsInstall.isBlank()) {
            // Mods live inside isolated instances, so the probe needs an instance id.
            Path gameDirectory = Path.of(System.getProperty("user.home"), ".craftlauncher", "games");
            String instanceId = System.getenv("CRAFT_MODS_INSTANCE");
            Path instanceDirectory = instanceId == null || instanceId.isBlank()
                    ? gameDirectory.resolve("versions").resolve("preview-instance")
                    : gameDirectory.resolve("versions").resolve(instanceId.trim());
            System.exit(new ModProbe().installDemoMods(instanceDirectory, modsInstall.trim()));
        }
        Application.launch(App.class, args);
    }

    /// Makes the JVM read the operating system proxy settings.
    ///
    /// Some mirror hosts are only reachable through a local proxy; on Windows
    /// `java.net.useSystemProxies=true` makes `ProxySelector.getDefault()` read
    /// the WinINet configuration. Setting `CRAFT_NO_PROXY=1` keeps direct
    /// connections for troubleshooting.
    private static void configureProxy() {
        if ("1".equals(System.getenv("CRAFT_NO_PROXY"))) {
            return;
        }
        if (System.getProperty("java.net.useSystemProxies") == null) {
            System.setProperty("java.net.useSystemProxies", "true");
        }
    }
}
