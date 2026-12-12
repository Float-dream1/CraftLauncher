package com.craftlauncher.mod;

import java.nio.file.Path;

/// A mod file that already lives in the game's `mods` directory.
///
/// Disabled mods are stored with a `.disabled` suffix; the descriptor keeps the
/// file name it was discovered with so a toggle can rename it in place.
///
/// @param path        current file path
/// @param fileName    current file name including the disabled suffix
/// @param enabled     whether the file currently has the `.jar` extension
/// @param size        file size in bytes
/// @param displayName human readable name from the mod metadata, fallback is the file name
/// @param version     mod version from the metadata, may be blank
/// @param loaderHint  detected loader, `未知` when no metadata was found
/// @param accent      accent letter used by the avatar tile
public record ModEntry(Path path, String fileName, boolean enabled, long size,
                       String displayName, String version, String loaderHint, String accent) {
}
