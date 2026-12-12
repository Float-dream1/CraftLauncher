package com.craftlauncher.download;

/// A library jar that applies to the current operating system.
///
/// @param path path relative to the game directory's `libraries` folder
/// @param url official download URL (before mirror rewriting)
/// @param sha1 expected SHA-1 of the jar
/// @param size expected size in bytes, or a negative value when unknown
public record LibraryArtifact(String path, String url, String sha1, long size) {
}
