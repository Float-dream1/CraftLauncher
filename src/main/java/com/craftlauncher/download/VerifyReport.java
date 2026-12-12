package com.craftlauncher.download;

import java.util.List;

/// Summary of an integrity check.
///
/// @param versionId checked version
/// @param total number of files the version is expected to have
/// @param missing number of missing or corrupt files
/// @param missingBytes approximate number of bytes needed to repair
/// @param problems short descriptions of the first problems found, at most 20 entries
public record VerifyReport(String versionId, int total, int missing, long missingBytes, List<String> problems) {

    /// Whether the installation is complete and intact.
    public boolean healthy() {
        return missing == 0;
    }
}
