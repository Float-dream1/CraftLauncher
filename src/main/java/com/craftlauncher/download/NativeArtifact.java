package com.craftlauncher.download;

import java.util.List;

/// A native library jar that has to be extracted before the game starts.
///
/// @param path path relative to the game directory's `libraries` folder
/// @param url official download URL (before mirror rewriting)
/// @param sha1 expected SHA-1 of the jar
/// @param size expected size in bytes, or a negative value when unknown
/// @param excludes path prefixes that must not be extracted
public record NativeArtifact(String path, String url, String sha1, long size, List<String> excludes) {
}
