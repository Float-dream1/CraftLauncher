package com.craftlauncher.download;

import java.nio.file.Path;

/// A single file the installer has to produce locally.
///
/// @param target destination inside the game directory
/// @param officialUrl official download URL (before mirror rewriting)
/// @param sha1 expected SHA-1, `null` when the metadata does not publish one
/// @param size expected size in bytes, or a negative value when unknown
/// @param label short user-facing description, e.g. `1.21.4.jar`
public record FileTask(Path target, String officialUrl, String sha1, long size, String label) {
    /// Builds a task whose size is unknown.
    public FileTask(Path target, String officialUrl, String sha1, String label) {
        this(target, officialUrl, sha1, -1, label);
    }
}
