package com.craftlauncher.debug;

import com.craftlauncher.core.AppState;
import com.craftlauncher.launch.JavaRuntime;
import com.craftlauncher.launch.RuntimeInstaller;

/// Headless check of the Java runtime detection and download pipeline.
///
/// Invoked with `CRAFT_SELFTEST_RUNTIME=<component>` (e.g. `jre-legacy`).
public final class RuntimeProbe {

    /// Runs the probe and returns the process exit code.
    ///
    /// @param component Mojang runtime component to ensure
    /// @return 0 when a usable runtime is available, 1 on failure
    public int run(String component) {
        try {
            AppState state = AppState.demo();
            RuntimeInstaller installer = new RuntimeInstaller(state);
            long started = System.nanoTime();
            JavaRuntime runtime = installer.ensure(component, update -> {
                if (update.total() > 0 && (update.done() == 0 || update.done() == update.total()
                        || update.done() % 50 == 0)) {
                    System.out.println("[runtime] " + update.stage() + " " + update.done()
                            + "/" + update.total() + " " + update.current());
                }
            }, () -> false);
            long millis = (System.nanoTime() - started) / 1_000_000L;
            System.out.println("[runtime] component=" + component + " platform=" + RuntimeInstaller.platform());
            System.out.println("[runtime] java=" + runtime.executable() + " major=" + runtime.major()
                    + " elapsed=" + millis + " ms");
            if (runtime.major() <= 0) {
                System.out.println("[runtime] FAIL could not determine java major");
                return 1;
            }
            System.out.println("[runtime] PASS");
            return 0;
        } catch (Exception exception) {
            System.out.println("[runtime] FAIL " + exception);
            exception.printStackTrace();
            return 1;
        }
    }
}
