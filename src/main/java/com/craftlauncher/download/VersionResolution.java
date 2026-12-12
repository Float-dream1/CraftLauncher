package com.craftlauncher.download;

import java.nio.file.Path;

/// A fully resolved version: the requested document merged onto its parents.
///
/// @param id requested version id (the loader instance, e.g. `1.20.1-forge-47.4.28`)
/// @param rootVersionId id of the topmost parent (usually the vanilla version)
/// @param details merged metadata
/// @param clientJar client jar to put on the classpath; loader versions that patch
///                  the jar (e.g. OptiFine) keep their own copy, others reuse the root jar
public record VersionResolution(String id, String rootVersionId, VersionDetails details, Path clientJar) {
}
