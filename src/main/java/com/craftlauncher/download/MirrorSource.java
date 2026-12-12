package com.craftlauncher.download;

/// Download sources used for the game metadata and files.
///
/// The launcher prefers the BMCLAPI mirror because it is much faster inside
/// mainland China, and falls back to the official Mojang endpoints when a
/// mirrored request fails.
public enum MirrorSource {

    /// BMCLAPI mirror; every Mojang URL is rewritten to a mirror endpoint.
    BMCLAPI("BMCLAPI 优先") {
        @Override
        public String resolve(String officialUrl) {
            return mirrorUrl(officialUrl);
        }
    },

    /// Official Mojang endpoints, used as the fallback and as a manual choice.
    OFFICIAL("官方源") {
        @Override
        public String resolve(String officialUrl) {
            return officialUrl;
        }
    };

    /// Display name shown in the settings screen.
    private final String label;

    MirrorSource(String label) {
        this.label = label;
    }

    /// Returns the label shown in the user interface.
    public String label() {
        return label;
    }

    /// Rewrites an official URL so that it points at this source.
    ///
    /// @param officialUrl URL as found in Mojang metadata
    /// @return the URL to request from this source
    public abstract String resolve(String officialUrl);

    /// Rewrites the known Mojang hosts to their BMCLAPI counterparts.
    private static String mirrorUrl(String url) {
        String[][] mappings = {
                {"https://launchermeta.mojang.com", "https://bmclapi2.bangbang93.com"},
                {"https://launcher.mojang.com", "https://bmclapi2.bangbang93.com"},
                {"https://piston-meta.mojang.com", "https://bmclapi2.bangbang93.com"},
                {"https://piston-data.mojang.com", "https://bmclapi2.bangbang93.com"},
                {"https://libraries.minecraft.net", "https://bmclapi2.bangbang93.com/maven"},
                {"https://resources.download.minecraft.net", "https://bmclapi2.bangbang93.com/assets"},
        };
        for (String[] mapping : mappings) {
            if (url.startsWith(mapping[0])) {
                return mapping[1] + url.substring(mapping[0].length());
            }
        }
        return url;
    }

    /// Finds a source by its label.
    ///
    /// @param label display label
    /// @return the matching source, or [#BMCLAPI] when unknown
    public static MirrorSource fromLabel(String label) {
        for (MirrorSource source : values()) {
            if (source.label.equals(label)) {
                return source;
            }
        }
        return BMCLAPI;
    }
}
