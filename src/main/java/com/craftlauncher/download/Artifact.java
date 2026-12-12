package com.craftlauncher.download;

/// A downloadable file described by Mojang metadata.
///
/// @param url official download URL (before mirror rewriting)
/// @param sha1 expected SHA-1 of the file, possibly `null` for unofficial entries
/// @param size expected size in bytes, or a negative value when unknown
public record Artifact(String url, String sha1, long size) {
}
