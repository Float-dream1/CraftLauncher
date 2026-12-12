package com.craftlauncher.launch;

import com.craftlauncher.core.AppState;
import com.craftlauncher.download.Artifact;
import com.craftlauncher.download.GamePaths;
import com.craftlauncher.download.LibraryArtifact;
import com.craftlauncher.download.VersionDetails;
import com.craftlauncher.download.VersionResolution;
import com.craftlauncher.model.Account;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/// A ready-to-run command line for Minecraft.
///
/// @param command the full command line starting with the java executable
/// @param logFile file the game's standard output is written to
public record LaunchCommand(List<String> command, Path logFile) {

    /// Pattern matching `${placeholder}` substitutions in metadata arguments.
    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{([^}]+)}");

    /// Pattern used to split legacy argument strings.
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    /// Timestamp format used in log file names.
    private static final DateTimeFormatter LOG_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.ROOT);

    /// Builds the command line for a resolved version (including loader inheritance).
    ///
    /// @param state current launcher state (account, memory, game directory)
    /// @param paths filesystem layout of the game directory
    /// @param resolution resolved version metadata (parents merged)
    /// @param assetsRoot folder the game should use as `game_assets`
    /// @param nativesDirectory folder holding the extracted natives
    /// @param runtime java runtime that will run the game
    /// @return command line and log target
    /// @throws IOException when the log folder cannot be created
    public static LaunchCommand build(AppState state, GamePaths paths, VersionResolution resolution,
                                      Path assetsRoot, Path nativesDirectory, JavaRuntime runtime) throws IOException {
        VersionDetails details = resolution.details();
        Path instanceDirectory = paths.instanceDir(resolution.id());
        Files.createDirectories(instanceDirectory);
        String userType = state.activeAccount.get() != null
                && state.activeAccount.get().type() == Account.AccountType.MICROSOFT ? "msa" : "legacy";
        String authUuid = offlineUuid(state);
        String classpath = classpathOf(paths, resolution);

        java.util.Map<String, String> values = new java.util.LinkedHashMap<>();
        values.put("auth_player_name", playerName(state));
        values.put("auth_uuid", authUuid);
        values.put("auth_access_token", "0");
        values.put("auth_session", "token:0:" + authUuid);
        values.put("user_type", userType);
        values.put("user_properties", "{}");
        values.put("version_name", resolution.id());
        values.put("version_type", details.type() == null ? "release" : details.type());
        values.put("game_directory", instanceDirectory.toString());
        values.put("assets_root", assetsRoot.toString());
        values.put("game_assets", assetsRoot.toString());
        values.put("assets_index_name", details.assetIndexId() == null ? "legacy" : details.assetIndexId());
        values.put("natives_directory", nativesDirectory.toString());
        values.put("classpath", classpath);
        values.put("classpath_separator", File.pathSeparator);
        values.put("library_directory", paths.libraries().toString());
        values.put("launcher_name", "CraftLauncher");
        values.put("launcher_version", "0.8.1");
        values.put("resolution_width", String.valueOf(windowWidth(state)));
        values.put("resolution_height", String.valueOf(windowHeight(state)));
        values.put("clientid", "");
        values.put("auth_xuid", "");

        int heapMb = heapMb(state);
        List<String> command = new ArrayList<>();
        command.add(runtime.executable().toString());
        command.add("-Xmx" + heapMb + "M");
        command.add("-Xms" + Math.min(heapMb, 1024) + "M");
        command.add("-Dfile.encoding=UTF-8");
        command.add("-Dminecraft.launcher.brand=CraftLauncher");
        command.add("-Dminecraft.launcher.version=0.8.1");
        command.addAll(extraJvmArguments(state));

        if (details.structuredArguments()) {
            List<String> jvmArguments = new ArrayList<>();
            for (String argument : details.jvmArguments()) {
                jvmArguments.add(substitute(argument, values));
            }
            // Loader profiles generated locally may only carry the tweak arguments
            // and omit the classpath/natives flags, so make sure both are present.
            boolean hasLibraryPath = false;
            boolean hasClasspath = false;
            for (String argument : jvmArguments) {
                if (argument.startsWith("-Djava.library.path")) {
                    hasLibraryPath = true;
                }
                if (argument.equals("-cp") || argument.equals("-classpath")
                        || argument.startsWith("-cp=") || argument.startsWith("-classpath=")) {
                    hasClasspath = true;
                }
            }
            if (!hasLibraryPath) {
                jvmArguments.add("-Djava.library.path=" + nativesDirectory);
            }
            if (!hasClasspath) {
                jvmArguments.add("-cp");
                jvmArguments.add(classpath);
            }
            command.addAll(jvmArguments);
            String loggingArgument = details.loggingArgument();
            if (loggingArgument != null && !loggingArgument.isBlank()) {
                String localConfig = loggingPath(paths, details);
                command.add(substitute(loggingArgument, java.util.Map.of("path", localConfig)));
            }
        } else {
            command.add("-Djava.library.path=" + nativesDirectory);
            command.add("-cp");
            command.add(classpath);
        }
        command.add(details.mainClass());

        List<String> gameArguments;
        if (details.structuredArguments()) {
            gameArguments = details.gameArguments();
        } else {
            gameArguments = splitLegacy(details.legacyArguments());
        }
        List<String> resolvedArguments = new ArrayList<>();
        for (String argument : gameArguments) {
            resolvedArguments.add(substitute(argument, values));
        }
        if (state.fullscreen.get() && !resolvedArguments.contains("--fullscreen")) {
            resolvedArguments.add("--fullscreen");
        }
        // Vanilla metadata does not carry the window size; the official launcher passes
        // it from the profile options, so append it here unless the version already has it.
        if (!resolvedArguments.contains("--width") && windowWidth(state) > 0) {
            resolvedArguments.add("--width");
            resolvedArguments.add(String.valueOf(windowWidth(state)));
        }
        if (!resolvedArguments.contains("--height") && windowHeight(state) > 0) {
            resolvedArguments.add("--height");
            resolvedArguments.add(String.valueOf(windowHeight(state)));
        }
        for (int index = 0; index < resolvedArguments.size(); index++) {
            String argument = resolvedArguments.get(index);
            if (argument.isEmpty()) {
                continue;
            }
            // launchwrapper-based loaders (OptiFine, LiteLoader, Forge pre-1.13) rebuild
            // the argument map and lose the pairing when an option value is empty, so
            // drop optional options without a value entirely.
            if (argument.startsWith("--") && index + 1 < resolvedArguments.size()
                    && resolvedArguments.get(index + 1).isEmpty()) {
                index++;
                continue;
            }
            command.add(argument);
        }

        Path logs = pathOf(state).resolve("logs");
        Files.createDirectories(logs);
        String fileName = resolution.id() + "-" + LOG_TIME.format(LocalDateTime.now()) + ".log";
        return new LaunchCommand(List.copyOf(command), logs.resolve(fileName));
    }

    /// Substitutes every known placeholder, removing unknown ones.
    static String substitute(String argument, java.util.Map<String, String> values) {
        Matcher matcher = PLACEHOLDER.matcher(argument);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            String replacement = values.getOrDefault(matcher.group(1), "");
            matcher.appendReplacement(result, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    /// Splits a legacy `minecraftArguments` string into separate arguments.
    static List<String> splitLegacy(String legacyArguments) {
        if (legacyArguments == null || legacyArguments.isBlank()) {
            return List.of();
        }
        return List.of(WHITESPACE.split(legacyArguments.trim()));
    }

    /// Builds the classpath of the game: client jar followed by all libraries.
    ///
    /// Patched profiles (for example OptiFine) replace only some classes of the
    /// vanilla jar, so the original client jar has to stay on the classpath too.
    /// Loader profiles that ship a byte-identical "client-extra" copy (Forge and
    /// NeoForge) must not add the vanilla jar again, otherwise the game ends up
    /// with two copies of the minecraft module.
    private static String classpathOf(GamePaths paths, VersionResolution resolution) {
        List<String> entries = new ArrayList<>();
        Path clientJar = resolution.clientJar();
        Path rootJar = paths.clientJar(resolution.rootVersionId());
        entries.add(clientJar.toString());
        if (!clientJar.equals(rootJar) && Files.isRegularFile(clientJar) && Files.isRegularFile(rootJar)) {
            try {
                if (Files.size(clientJar) != Files.size(rootJar)) {
                    entries.add(rootJar.toString());
                }
            } catch (IOException ignored) {
                // keep the classpath as-is; a size probe failure is not fatal
            }
        }
        for (LibraryArtifact library : resolution.details().libraries()) {
            entries.add(paths.libraryFile(library.path()).toString());
        }
        return String.join(File.pathSeparator, entries);
    }

    /// Resolves the heap size, honouring the auto-memory option.
    ///
    /// @param state launcher state with the configured or automatic memory
    /// @return heap size in megabytes, at least 512
    private static int heapMb(AppState state) {
        int configured = Math.max(state.memoryMb.get(), 512);
        return state.autoMemory.get() ? Math.max(MemoryAdvisor.recommendedMb(configured), 512) : configured;
    }

    /// Effective window width from the state.
    private static int windowWidth(AppState state) {
        return Math.clamp(state.windowWidth.get(), 320, 7680);
    }

    /// Effective window height from the state.
    private static int windowHeight(AppState state) {
        return Math.clamp(state.windowHeight.get(), 240, 4320);
    }

    /// Splits the user supplied JVM arguments.
    ///
    /// @param state launcher state with the raw argument string
    /// @return individual arguments, quotes removed; empty when not configured
    private static List<String> extraJvmArguments(AppState state) {
        return tokenizeArguments(state.jvmArgs.get());
    }

    /// Splits a command line fragment into arguments, honouring double quotes.
    ///
    /// @param raw raw text such as `-XX:+UseG1GC -Dfoo="a b"`
    /// @return individual arguments; empty when the text is blank
    public static List<String> tokenizeArguments(String raw) {
        List<String> tokens = new ArrayList<>();
        if (raw == null || raw.isBlank()) {
            return tokens;
        }
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        boolean started = false;
        for (char character : raw.toCharArray()) {
            if (character == '"') {
                quoted = !quoted;
                started = true;
                continue;
            }
            if (!quoted && Character.isWhitespace(character)) {
                if (started) {
                    tokens.add(current.toString());
                    current.setLength(0);
                    started = false;
                }
                continue;
            }
            current.append(character);
            started = true;
        }
        if (started) {
            tokens.add(current.toString());
        }
        return tokens;
    }

    /// Local path of the version's log configuration.
    private static String loggingPath(GamePaths paths, VersionDetails details) {
        Artifact loggingConfig = details.loggingConfig();
        String name = fileNameOf(loggingConfig.url());
        return paths.loggingConfig(name).toString();
    }

    /// State game directory as a path.
    private static Path pathOf(AppState state) {
        return Path.of(state.gameDirectory.get());
    }

    /// Display name of the selected account.
    private static String playerName(AppState state) {
        Account account = state.activeAccount.get();
        if (account == null || account.name() == null || account.name().isBlank()) {
            return "玩家";
        }
        return account.name();
    }

    /// Offline UUID derived from the player name (deterministic).
    private static String offlineUuid(AppState state) {
        String seed = "OfflinePlayer:" + playerName(state);
        return UUID.nameUUIDFromBytes(seed.getBytes(StandardCharsets.UTF_8)).toString().replace("-", "");
    }

    /// Last path segment of a URL.
    private static String fileNameOf(String url) {
        int slash = url.lastIndexOf('/');
        return slash >= 0 ? url.substring(slash + 1) : url;
    }
}
