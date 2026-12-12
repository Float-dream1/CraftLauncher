package com.craftlauncher.launch;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/// A running Minecraft process started by the launcher.
public final class GameProcess {

    /// Number of log lines returned by [#tail(int)].
    private static final int DEFAULT_TAIL_LINES = 24;

    private final String versionId;
    private final Process process;
    private final Path logFile;

    /// Creates a wrapper around a started process.
    ///
    /// @param versionId version the process belongs to
    /// @param process started child process
    /// @param logFile file collecting the process output
    public GameProcess(String versionId, Process process, Path logFile) {
        this.versionId = versionId;
        this.process = process;
        this.logFile = logFile;
    }

    /// Version id of the running game.
    ///
    /// @return version id
    public String versionId() {
        return versionId;
    }

    /// Underlying child process.
    ///
    /// @return child process
    public Process process() {
        return process;
    }

    /// Log file the game output is written to.
    ///
    /// @return log file path
    public Path logFile() {
        return logFile;
    }

    /// Whether the game is still running.
    ///
    /// @return `true` while the process is alive
    public boolean isAlive() {
        return process.isAlive();
    }

    /// Exit code of a finished process, or `-1` while it is running.
    ///
    /// @return exit code
    public int exitCode() {
        return process.isAlive() ? -1 : process.exitValue();
    }

    /// Stops the game, escalating to a forced kill after five seconds.
    public void stop() {
        if (!process.isAlive()) {
            return;
        }
        process.destroy();
        try {
            if (!process.waitFor(5, TimeUnit.SECONDS)) {
                process.destroyForcibly();
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
        }
    }

    /// Last lines of the log file, used for error reporting.
    ///
    /// @return the log tail, or an empty list when the file is unavailable
    public List<String> tail() {
        return tail(DEFAULT_TAIL_LINES);
    }

    /// Reads the last `count` lines of the log file.
    ///
    /// @param count maximum lines to return
    /// @return the log tail
    public List<String> tail(int count) {
        if (!Files.isRegularFile(logFile)) {
            return List.of();
        }
        List<String> lines = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(Files.newInputStream(logFile), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                lines.add(line);
                if (lines.size() > count) {
                    lines.remove(0);
                }
            }
        } catch (IOException ignored) {
            return List.of();
        }
        return List.copyOf(lines);
    }
}
