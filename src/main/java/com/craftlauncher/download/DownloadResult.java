package com.craftlauncher.download;

/// Result of a download pass.
///
/// @param downloaded number of files actually transferred
/// @param bytes number of bytes actually transferred
public record DownloadResult(int downloaded, long bytes) {
}
