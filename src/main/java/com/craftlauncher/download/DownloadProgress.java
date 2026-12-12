package com.craftlauncher.download;

/// Immutable snapshot of a running download task, safe to hand to the UI thread.
///
/// @param stage current stage description, e.g. `下载文件`
/// @param done files finished so far
/// @param total files that have to be produced
/// @param bytesDone bytes written so far
/// @param bytesTotal expected bytes, or a negative value when unknown
/// @param bytesPerSecond estimated download speed
/// @param current label of the file being written, possibly `null`
public record DownloadProgress(String stage, int done, int total,
                               long bytesDone, long bytesTotal,
                               long bytesPerSecond, String current) {

    /// Completion ratio in the range `0..1`.
    public double fraction() {
        if (total > 0) {
            return Math.min(1.0, done / (double) total);
        }
        return 0;
    }
}
