package com.craftlauncher.download;

/// One entry of the launcher version manifest.
///
/// @param id version id, e.g. `1.21.4` or `26w01a`
/// @param type release type reported by Mojang (`release`, `snapshot`, `old_beta`, `old_alpha`)
/// @param url official URL of the version JSON
/// @param sha1 expected SHA-1 of the version JSON, `null` when unknown
/// @param size expected size of the version JSON, or a negative value when unknown
/// @param releaseTime ISO-8601 release timestamp
public record VersionSummary(String id, String type, String url, String sha1, long size, String releaseTime) {

    /// Whether this version is a full release.
    public boolean isRelease() {
        return "release".equals(type);
    }

    /// Whether this version is a development snapshot.
    public boolean isSnapshot() {
        return "snapshot".equals(type);
    }
}
