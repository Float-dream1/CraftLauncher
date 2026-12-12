package com.craftlauncher.mod;

/// A downloadable file of a mod project.
///
/// @param fileName     name the file should be stored as
/// @param versionLabel repository version label, may be blank
/// @param downloadUrl  direct download URL, blank when the repository requires a manual download
/// @param size         file size in bytes, `0` when unknown
/// @param pageUrl      fallback page shown when no direct URL is available
public record ModFileInfo(String fileName, String versionLabel, String downloadUrl, long size, String pageUrl) {

    /// Whether the launcher can download the file directly.
    ///
    /// @return `true` when a direct URL is available
    public boolean downloadable() {
        return downloadUrl != null && !downloadUrl.isBlank();
    }
}
