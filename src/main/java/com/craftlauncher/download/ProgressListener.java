package com.craftlauncher.download;

/// Receives download progress notifications.
///
/// Implementations are called from worker threads and must not block.
@FunctionalInterface
public interface ProgressListener {
    /// Signals new progress.
    ///
    /// @param progress latest snapshot
    void onProgress(DownloadProgress progress);
}
