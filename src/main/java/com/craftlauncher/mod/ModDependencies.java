package com.craftlauncher.mod;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/// Checks and repairs the required dependencies of an instance's mod folder.
///
/// Installed jars are mapped back to their Modrinth project through their SHA-1
/// hash. For every installed project the declared `required` dependencies are
/// compared with the mods that are already present. Missing projects are resolved
/// either to the pinned version or, when the author left it open, to the newest
/// release that matches the instance's game version and loader.
///
/// The launcher only downloads from Modrinth, so dependency resolution relies
/// exclusively on Modrinth's project metadata and hash lookup.
public final class ModDependencies {
    /// Maximum dependency rounds, guarding against cyclic dependency chains.
    private static final int MAX_ROUNDS = 8;

    /// Dependencies required by the installed mods.
    ///
    /// @param totalFiles    number of mod files in the folder
    /// @param identified    number of files that matched a Modrinth project
    /// @param unknownFiles  files Modrinth does not know (local or third-party mods)
    /// @param missing       required dependencies that are not installed yet
    public record Report(int totalFiles, int identified, int unknownFiles, List<Missing> missing) {
        /// Whether every required dependency is present.
        ///
        /// @return `true` when nothing is missing
        public boolean healthy() {
            return missing.isEmpty();
        }
    }

    /// One required dependency that is not installed.
    ///
    /// @param dependency declared dependency
    /// @param project    resolved project, or `null` when it could not be resolved
    /// @param version    resolved file, or `null` when nothing compatible exists
    public record Missing(ModDependency dependency, ModProject project, ModVersionInfo version) {
        /// Human readable project name.
        ///
        /// @return project title, falling back to its id
        public String displayName() {
            if (project != null && !project.name().isBlank()) {
                return project.name();
            }
            return dependency.projectId();
        }

        /// Human readable target version.
        ///
        /// @return version label, or `-` when unresolved
        public String displayVersion() {
            return version == null ? "-" : version.versionLabel();
        }
    }

    private final ModrinthClient client = new ModrinthClient();

    /// Checks the required dependencies of an instance's mod folder.
    ///
    /// @param mods        mod service bound to the instance directory
    /// @param gameVersion Minecraft version of the instance
    /// @param loaderKey   loader key such as `fabric`, may be blank
    /// @return dependency report
    /// @throws IOException          when a network request fails
    /// @throws InterruptedException when the worker is interrupted
    public Report check(Mods mods, String gameVersion, String loaderKey)
            throws IOException, InterruptedException {
        List<ModVersionInfo> versions = installedVersions(mods);
        Set<String> installedProjects = new LinkedHashSet<>();
        for (ModVersionInfo version : versions) {
            if (!version.projectId().isBlank()) {
                installedProjects.add(version.projectId());
            }
        }

        Map<String, Missing> missing = new LinkedHashMap<>();
        for (ModVersionInfo version : versions) {
            for (ModDependency dependency : version.dependencies()) {
                String projectId = dependency.projectId();
                if (!dependency.required() || projectId.isBlank()
                        || installedProjects.contains(projectId)
                        || missing.containsKey(projectId)) {
                    continue;
                }
                missing.put(projectId, resolve(dependency, gameVersion, loaderKey));
            }
        }

        int files = mods.files().size();
        List<Missing> missingList = new ArrayList<>(missing.values());
        missingList.sort((left, right) -> left.displayName()
                .compareToIgnoreCase(right.displayName()));
        return new Report(files, versions.size(), Math.max(0, files - versions.size()), missingList);
    }

    /// Installs the missing required dependencies.
    ///
    /// Newly installed dependencies may pull further dependencies, so the check is
    /// repeated until nothing is missing or no progress is made.
    ///
    /// @param mods        mod service bound to the instance directory
    /// @param gameVersion Minecraft version of the instance
    /// @param loaderKey   loader key such as `fabric`, may be blank
    /// @param status      receives one line per installed dependency
    /// @return number of installed dependencies
    /// @throws IOException          when a download fails
    /// @throws InterruptedException when the worker is interrupted
    public int installMissing(Mods mods, String gameVersion, String loaderKey, Consumer<String> status)
            throws IOException, InterruptedException {
        int installed = 0;
        for (int round = 0; round < MAX_ROUNDS; round++) {
            Report report = check(mods, gameVersion, loaderKey);
            int progress = 0;
            for (Missing missing : report.missing()) {
                ModVersionInfo version = missing.version();
                if (version == null || !version.downloadable()) {
                    continue;
                }
                mods.install(version.fileName(), version.downloadUrl());
                status.accept(missing.displayName() + " " + version.versionLabel());
                installed++;
                progress++;
            }
            if (progress == 0) {
                break;
            }
        }
        return installed;
    }

    /// Maps the jar files of the instance to known Modrinth versions.
    private List<ModVersionInfo> installedVersions(Mods mods) throws IOException, InterruptedException {
        List<String> hashes = new ArrayList<>();
        for (var entry : mods.list()) {
            try {
                hashes.add(mods.sha1(entry));
            } catch (IOException ignored) {
                // Unreadable files simply cannot be identified.
            }
        }
        if (hashes.isEmpty()) {
            return List.of();
        }
        return new ArrayList<>(client.versionsByHashes(hashes).values());
    }

    /// Resolves one dependency into a concrete downloadable version.
    private Missing resolve(ModDependency dependency, String gameVersion, String loaderKey)
            throws IOException, InterruptedException {
        ModProject project = null;
        try {
            project = client.project(dependency.projectId());
        } catch (IOException ignored) {
            // Keep the dependency visible even when the project lookup fails.
        }
        ModVersionInfo version = null;
        try {
            if (!dependency.versionId().isBlank()) {
                version = client.version(dependency.versionId());
            } else {
                version = client.latestCompatible(dependency.projectId(), gameVersion, loaderKey);
            }
        } catch (IOException ignored) {
            // Unresolvable dependencies are reported without a target version.
        }
        if (version != null && version.fileName().isBlank()) {
            version = null;
        }
        return new Missing(dependency, project, version);
    }
}
