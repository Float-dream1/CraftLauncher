package com.craftlauncher.launch;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/// A Java runtime that can start the game.
///
/// @param executable absolute path (or bare command name) of the `java` binary
/// @param major detected Java major version, or `0` when detection failed
public record JavaRuntime(Path executable, int major) {
    /// Cache of detected major versions, keyed by executable path.
    private static final Map<String, Integer> MAJOR_CACHE = new ConcurrentHashMap<>();

    /// Required major at or below this value must be matched exactly.
    ///
    /// Versions that ask for Java 8 or older are not runnable on newer runtimes
    /// (the bundled launchwrapper and old LWJGL break on modern class files), so
    /// such a version never silently falls back to a newer Java.
    private static final int LEGACY_MAX_MAJOR = 8;

    /// Pattern matching the `version "..."` part of `java -version` output.
    private static final Pattern VERSION_PATTERN = Pattern.compile("version \"(\\d+)(?:\\.(\\d+))?");

    /// Detects a runtime suitable for a version that requires `requiredMajor`.
    ///
    /// The configured path (or `CRAFT_JAVA`) is preferred when it matches the
    /// requirement; otherwise the standard JDK install folders are scanned for
    /// an exact match, then for the smallest runtime that is new enough. For a
    /// requirement of Java 8 or older only an exact match is accepted.
    ///
    /// @param configuredPath configured java home or executable; may be `null`
    /// @param requiredMajor Java major required by the version, or `0`
    /// @return the chosen runtime
    public static JavaRuntime resolve(String configuredPath, int requiredMajor) {
        List<Path> candidates = candidates(configuredPath);
        List<JavaRuntime> detected = new ArrayList<>();
        for (Path candidate : candidates) {
            int major = majorOf(candidate);
            if (major > 0) {
                detected.add(new JavaRuntime(candidate, major));
            }
        }
        if (detected.isEmpty()) {
            Path fallback = candidates.isEmpty() ? Path.of("java") : candidates.get(0);
            return new JavaRuntime(fallback, 0);
        }
        JavaRuntime preferred = detected.get(0);
        if (requiredMajor <= 0 || preferred.major() == requiredMajor) {
            return preferred;
        }
        for (JavaRuntime runtime : detected) {
            if (runtime.major() == requiredMajor) {
                return runtime;
            }
        }
        if (requiredMajor <= LEGACY_MAX_MAJOR) {
            // Old versions cannot run on a newer runtime; keep the preferred one
            // and let the launcher download the matching runtime instead.
            return preferred;
        }
        JavaRuntime smallestNewer = null;
        for (JavaRuntime runtime : detected) {
            if (runtime.major() >= requiredMajor
                    && (smallestNewer == null || runtime.major() < smallestNewer.major())) {
                smallestNewer = runtime;
            }
        }
        return smallestNewer == null ? preferred : smallestNewer;
    }

    /// Detects the Java major version of a binary.
    ///
    /// @param executable path to `java`
    /// @return detected major, or `0` when the binary cannot be queried
    public static int majorOf(Path executable) {
        String key = executable.toAbsolutePath().toString();
        Integer cached = MAJOR_CACHE.get(key);
        if (cached != null) {
            return cached;
        }
        int major = detectMajor(executable);
        if (major > 0) {
            MAJOR_CACHE.put(key, major);
        }
        return major;
    }

    /// Runs `java -version` and parses the major version.
    private static int detectMajor(Path executable) {
        Process process = null;
        try {
            process = new ProcessBuilder(executable.toString(), "-version")
                    .redirectErrorStream(true)
                    .start();
            if (!process.waitFor(6, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return 0;
            }
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    Matcher matcher = VERSION_PATTERN.matcher(line);
                    if (matcher.find()) {
                        if ("1".equals(matcher.group(1))) {
                            return matcher.group(2) == null ? 1 : Integer.parseInt(matcher.group(2));
                        }
                        return Integer.parseInt(matcher.group(1));
                    }
                }
            }
        } catch (IOException | InterruptedException exception) {
            if (exception instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
        } finally {
            if (process != null) {
                process.destroy();
            }
        }
        return 0;
    }

    /// Builds the ordered candidate list: explicit override, configured path,
    /// discovered JRE installs and finally `java` on the `PATH`.
    private static List<Path> candidates(String configuredPath) {
        Set<Path> candidates = new LinkedHashSet<>();
        addCandidate(candidates, System.getenv("CRAFT_JAVA"));
        addCandidate(candidates, configuredPath);
        if (configuredPath == null || configuredPath.isBlank()) {
            addCandidate(candidates, System.getProperty("java.home"));
        }
        for (Path discovered : discoveredHomes()) {
            candidates.add(executableIn(discovered));
        }
        candidates.add(Path.of("java"));
        return List.copyOf(candidates);
    }

    /// Adds a configured home or executable to the candidate list.
    private static void addCandidate(Set<Path> candidates, String rawPath) {
        if (rawPath == null || rawPath.isBlank()) {
            return;
        }
        Path path = Path.of(rawPath.trim());
        Path executable = executableIn(path);
        if (executable != null) {
            candidates.add(executable);
        }
    }

    /// Normalises a java home (or binary) to the platform java executable.
    private static Path executableIn(Path path) {
        if (path == null) {
            return null;
        }
        if (Files.isRegularFile(path)) {
            return path;
        }
        String fileName = isWindows() ? "java.exe" : "java";
        Path direct = path.resolve("bin").resolve(fileName);
        if (Files.isRegularFile(direct)) {
            return direct;
        }
        Path mac = path.resolve("Contents").resolve("Home").resolve("bin").resolve(fileName);
        return Files.isRegularFile(mac) ? mac : null;
    }

    /// Scans the usual JDK/JRE install roots for java homes.
    private static List<Path> discoveredHomes() {
        List<Path> roots = new ArrayList<>();
        String programFiles = System.getenv("ProgramFiles");
        String programFilesX86 = System.getenv("ProgramFiles(x86)");
        if (programFiles != null) {
            roots.add(Path.of(programFiles, "Eclipse Adoptium"));
            roots.add(Path.of(programFiles, "Java"));
            roots.add(Path.of(programFiles, "Zulu"));
            roots.add(Path.of(programFiles, "Microsoft"));
            roots.add(Path.of(programFiles, "BellSoft"));
        }
        if (programFilesX86 != null) {
            roots.add(Path.of(programFilesX86, "Java"));
        }
        roots.add(Path.of(System.getProperty("user.home"), ".jdks"));

        List<Path> homes = new ArrayList<>();
        for (Path root : roots) {
            if (!Files.isDirectory(root)) {
                continue;
            }
            try (DirectoryStream<Path> entries = Files.newDirectoryStream(root)) {
                for (Path entry : entries) {
                    if (!Files.isDirectory(entry)) {
                        continue;
                    }
                    if (executableIn(entry) != null) {
                        homes.add(entry);
                        continue;
                    }
                    try (DirectoryStream<Path> nested = Files.newDirectoryStream(entry)) {
                        for (Path child : nested) {
                            if (Files.isDirectory(child) && executableIn(child) != null) {
                                homes.add(child);
                            }
                        }
                    }
                }
            } catch (IOException ignored) {
                // A missing or locked install root is simply skipped.
            }
        }
        return homes;
    }

    /// Whether the current platform is Windows.
    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }
}
