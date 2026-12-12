package com.craftlauncher.mod;

import java.util.List;

/// One downloadable file of a mod project together with its dependency metadata.
///
/// The launcher needs the dependency list to install required companion mods
/// automatically, and the file name / URL to place the jar into the instance's
/// own `mods/` folder.
///
/// @param projectId    Modrinth project id
/// @param versionId    version id of this file
/// @param versionLabel human readable version number
/// @param fileName     file name as published by the author
/// @param downloadUrl  direct download URL
/// @param size         file size in bytes
/// @param dependencies declared dependencies of this version
public record ModVersionInfo(String projectId, String versionId, String versionLabel,
                             String fileName, String downloadUrl, long size,
                             List<ModDependency> dependencies) {

    /// Whether the file can be downloaded without opening a browser.
    ///
    /// @return `true` when a direct URL exists
    public boolean downloadable() {
        return downloadUrl != null && !downloadUrl.isBlank();
    }
}
