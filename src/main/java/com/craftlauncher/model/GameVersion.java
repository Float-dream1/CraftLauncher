package com.craftlauncher.model;

/// An installed game instance shown in the version list.
///
/// The fields are deliberately display-oriented: a real launcher would keep the
/// resolved JSON manifest and the file layout instead of pre-formatted labels.
///
/// @param name the instance name, e.g. `1.20.1 Forge`
/// @param gameVersion the Minecraft version, e.g. `1.20.1`
/// @param loader the mod loader, e.g. `Forge`, `Fabric`, `Vanilla`
/// @param mods number of installed mods
/// @param lastPlayed human-readable "last played" label
/// @param accent style suffix used for the instance avatar (`a`–`e`)
public record GameVersion(
        String name,
        String gameVersion,
        String loader,
        int mods,
        String lastPlayed,
        String accent
) {

    /// Short badge shown inside the generated instance avatar.
    ///
    /// Release versions collapse to their minor number (`1.21.4` becomes `21`,
    /// `1.8.9` becomes `8`) so different families stay distinguishable, while
    /// snapshots keep their leading pair (`26w01a` becomes `26`).
    public String badge() {
        return badgeOf(gameVersion);
    }

    /// Computes the avatar badge for a raw Minecraft version string.
    ///
    /// @param version the raw version, e.g. `1.21.4` or `26w01a`
    /// @return a short badge such as `21`
    public static String badgeOf(String version) {
        if (version == null || version.isEmpty()) {
            return "?";
        }
        String[] parts = version.split("[.]");
        if (parts.length >= 2 && "1".equals(parts[0])) {
            return parts[1];
        }
        return version.length() > 2 ? version.substring(0, 2) : version;
    }

    /// Short description such as `Forge · 32 个模组`.
    public String summary() {
        String modText = mods <= 0 ? "无模组" : mods + " 个模组";
        return loader + " · " + modText;
    }
}
