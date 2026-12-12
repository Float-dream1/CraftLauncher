package com.craftlauncher.loader;

/// One installable loader build for a Minecraft version.
///
/// @param loader loader family
/// @param mcVersion base Minecraft version
/// @param loaderVersion loader build identifier (Fabric/Quilt loader version,
///                      Forge full version like `1.20.1-47.4.28`, NeoForge version,
///                      OptiFine edition like `HD_U_I5`, LiteLoader version)
/// @param downloadUrl direct jar URL when the loader uses an installer or patcher
/// @param note optional extra information shown in the picker (e.g. snapshot stream)
public record LoaderVersion(ModLoader loader, String mcVersion, String loaderVersion,
                            String downloadUrl, String note) {

    /// Creates a version entry without extra notes.
    ///
    /// @param loader loader family
    /// @param mcVersion base Minecraft version
    /// @param loaderVersion loader build identifier
    /// @param downloadUrl direct jar URL, may be `null`
    public LoaderVersion(ModLoader loader, String mcVersion, String loaderVersion, String downloadUrl) {
        this(loader, mcVersion, loaderVersion, downloadUrl, "");
    }

    /// Creates a version entry without a direct download URL or note.
    ///
    /// @param loader loader family
    /// @param mcVersion base Minecraft version
    /// @param loaderVersion loader build identifier
    public LoaderVersion(ModLoader loader, String mcVersion, String loaderVersion) {
        this(loader, mcVersion, loaderVersion, null, "");
    }

    /// Text shown next to a picker entry.
    public String display() {
        return note == null || note.isBlank() ? loaderVersion : loaderVersion + " · " + note;
    }
}
