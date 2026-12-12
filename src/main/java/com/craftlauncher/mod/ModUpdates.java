package com.craftlauncher.mod;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/// Detects and applies Modrinth updates for the mods of one instance.
///
/// The service maps every local jar back to its Modrinth version through the
/// SHA-1 endpoint, asks for the newest file that matches the instance's game
/// version and loader, and reports the difference. Updating replaces the old
/// file and keeps a disabled mod disabled, so the toggle state survives.
public final class ModUpdates {
    private final ModrinthClient client = new ModrinthClient();

    /// One available update.
    ///
    /// @param entry   local file descriptor
    /// @param current Modrinth version the local file matches
    /// @param latest  newest compatible version returned by Modrinth
    public record Update(ModEntry entry, ModVersionInfo current, ModVersionInfo latest) {
        /// Display name of the local mod.
        ///
        /// @return mod name as parsed from its metadata
        public String name() {
            return entry.displayName();
        }

        /// Version label currently installed.
        ///
        /// @return version label or `-`
        public String currentLabel() {
            return current.versionLabel().isBlank() ? "-" : current.versionLabel();
        }

        /// Version label of the update.
        ///
        /// @return version label or `-`
        public String latestLabel() {
            return latest.versionLabel().isBlank() ? "-" : latest.versionLabel();
        }

        /// File name of the update.
        ///
        /// @return download file name
        public String latestFileName() {
            return latest.fileName();
        }
    }

    /// Result of one update check.
    ///
    /// @param updates    mods that have a newer compatible file
    /// @param totalFiles number of local jar files inspected
    /// @param checked    number of files that could be matched to Modrinth
    public record Report(List<Update> updates, int totalFiles, int checked) {
        /// Whether every recognised mod is up to date.
        ///
        /// @return `true` when no update is available
        public boolean upToDate() {
            return updates.isEmpty();
        }

        /// Number of available updates.
        ///
        /// @return update count
        public int count() {
            return updates.size();
        }
    }

    /// Checks the instance mods for newer compatible files.
    ///
    /// @param mods        mod service of the instance
    /// @param gameVersion Minecraft version of the instance
    /// @param loaderKey   loader category such as `fabric`, may be blank
    /// @return update report; never `null`
    /// @throws IOException          when the Modrinth request fails
    /// @throws InterruptedException when the worker is interrupted
    public Report check(Mods mods, String gameVersion, String loaderKey)
            throws IOException, InterruptedException {
        List<ModEntry> entries = mods.list();
        Map<String, ModEntry> byHash = new LinkedHashMap<>();
        List<String> hashes = new ArrayList<>();
        for (ModEntry entry : entries) {
            try {
                String hash = mods.sha1(entry);
                byHash.put(hash, entry);
                hashes.add(hash);
            } catch (IOException ignored) {
                // Unreadable files simply stay unknown for this check.
            }
        }
        Map<String, ModVersionInfo> known = client.versionsByHashes(hashes);
        List<Update> updates = new ArrayList<>();
        int checked = 0;
        for (Map.Entry<String, ModVersionInfo> entry : known.entrySet()) {
            ModEntry local = byHash.get(entry.getKey());
            ModVersionInfo current = entry.getValue();
            if (local == null || current.projectId().isBlank()) {
                continue;
            }
            checked++;
            ModVersionInfo latest = client.latestCompatible(current.projectId(), gameVersion, loaderKey);
            if (latest == null || latest.versionId().equals(current.versionId()) || !latest.downloadable()) {
                continue;
            }
            updates.add(new Update(local, current, latest));
        }
        return new Report(List.copyOf(updates), entries.size(), checked);
    }

    /// Downloads every reported update and removes the replaced file.
    ///
    /// @param mods   mod service of the instance
    /// @param report report produced by {@link #check(Mods, String, String)}
    /// @return number of files that were replaced
    /// @throws IOException          when a download or rename fails
    /// @throws InterruptedException when the worker is interrupted
    public int updateAll(Mods mods, Report report) throws IOException, InterruptedException {
        int updated = 0;
        for (Update update : report.updates()) {
            Path installed = mods.install(update.latestFileName(), update.latest().downloadUrl());
            if (!update.entry().enabled()) {
                disable(mods, installed);
            }
            mods.delete(update.entry());
            updated++;
        }
        return updated;
    }

    /// Disables a freshly installed file when the replaced one was disabled.
    private static void disable(Mods mods, Path installed) throws IOException {
        for (ModEntry entry : mods.list()) {
            if (entry.path().equals(installed)) {
                mods.setEnabled(entry, false);
                return;
            }
        }
    }
}
