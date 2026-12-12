package com.craftlauncher.download;

/// Summary of an installation pass.
///
/// @param versionId installed version
/// @param total number of files that had to be verified or fetched
/// @param downloaded number of files actually transferred
public record InstallReport(String versionId, int total, int downloaded) {
}
