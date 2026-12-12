package com.craftlauncher.debug;

import com.craftlauncher.core.AppState;
import com.craftlauncher.core.SettingsStore;
import com.craftlauncher.download.DownloadService;
import com.craftlauncher.download.VersionResolution;
import com.craftlauncher.launch.JavaRuntime;
import com.craftlauncher.launch.LaunchCommand;
import com.craftlauncher.launch.MemoryAdvisor;
import com.craftlauncher.launch.RuntimeInstaller;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/// Headless check for the custom launch options.
///
/// Verifies the memory recommendation helper, the JVM argument tokenizer and, when
/// `CRAFT_OPTIONS_INSTANCE` names an installed instance, the assembled command line
/// (window size, fullscreen flag and extra JVM arguments).
public final class OptionsProbe {

    private OptionsProbe() {
    }

    /// Runs the launch option self test.
    ///
    /// @return `0` when every check passes
    public static int run() {
        System.out.println("[options] os=" + System.getProperty("os.name")
                + " arch=" + System.getProperty("os.arch"));
        long physical = MemoryAdvisor.totalPhysicalMb();
        int recommended = MemoryAdvisor.recommendedMb(4096);
        System.out.println("[options] physicalMb=" + physical
                + " recommendedMb=" + recommended
                + " describe=" + MemoryAdvisor.describe(4096));

        List<String> tokens = LaunchCommand.tokenizeArguments("-Xmx4G \"-Dfoo=bar baz\" -XX:+UseG1GC");
        System.out.println("[options] tokens=" + tokens);
        boolean tokenizerOk = tokens.size() == 3
                && "-Xmx4G".equals(tokens.get(0))
                && "-Dfoo=bar baz".equals(tokens.get(1))
                && "-XX:+UseG1GC".equals(tokens.get(2));
        if (!tokenizerOk) {
            System.out.println("[options] FAIL tokenizer");
            return 1;
        }

        String instance = System.getenv("CRAFT_OPTIONS_INSTANCE");
        if (instance == null || instance.isBlank()) {
            System.out.println("[options] PASS (tokenizer only, set CRAFT_OPTIONS_INSTANCE for command check)");
            return 0;
        }

        AppState state = AppState.demo();
        SettingsStore.load(state);
        state.gameDirectory.set(Path.of(System.getProperty("user.home"), ".craftlauncher", "games").toString());
        try {
            DownloadService downloads = new DownloadService(state);
            VersionResolution resolution = downloads.prepareResolution(instance.trim(), progress -> { }, () -> false);
            var details = resolution.details();
            JavaRuntime runtime = new RuntimeInstaller(state)
                    .ensure(details.javaComponent(), details.javaMajor(), progress -> { }, () -> false);
            Path natives = downloads.paths().instanceDir(instance.trim()).resolve("natives");
            LaunchCommand command = LaunchCommand.build(state, downloads.paths(), resolution,
                    downloads.paths().assets(), natives, runtime);
            List<String> args = command.command();
            System.out.println("[options] instance=" + resolution.id() + " java=" + runtime.executable());
            System.out.println("[options] command=" + LaunchProbe.mask(args));

            List<String> extra = LaunchCommand.tokenizeArguments(state.jvmArgs.get());
            boolean ok = containsPair(args, "--width", String.valueOf(state.windowWidth.get()))
                    && containsPair(args, "--height", String.valueOf(state.windowHeight.get()))
                    && args.containsAll(extra)
                    && state.fullscreen.get() == args.stream().anyMatch("--fullscreen"::equals);
            System.out.println("[options] width=" + state.windowWidth.get()
                    + " height=" + state.windowHeight.get()
                    + " fullscreen=" + state.fullscreen.get()
                    + " jvmArgs=" + state.jvmArgs.get());
            System.out.println(ok ? "[options] PASS" : "[options] FAIL command");
            return ok ? 0 : 1;
        } catch (Exception exception) {
            exception.printStackTrace();
            return 1;
        }
    }

    /// Checks whether `flag value` appears as a consecutive pair.
    ///
    /// @param args  command line tokens
    /// @param flag  flag name
    /// @param value expected value
    /// @return `true` when the pair exists
    private static boolean containsPair(List<String> args, String flag, String value) {
        for (int index = 0; index + 1 < args.size(); index++) {
            if (flag.equals(args.get(index)) && value.equals(args.get(index + 1))) {
                return true;
            }
        }
        return false;
    }
}
