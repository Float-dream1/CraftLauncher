package com.craftlauncher.download;

/// One object of a version's asset index.
///
/// @param hash SHA-1 hash, also used as the relative storage path
/// @param size size in bytes
public record AssetObject(String hash, long size) {
}
