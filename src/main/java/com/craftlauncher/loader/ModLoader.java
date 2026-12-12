package com.craftlauncher.loader;

/// Supported mod loader families.
public enum ModLoader {
    /// Fabric loader.
    FABRIC("Fabric"),
    /// Quilt loader.
    QUILT("Quilt"),
    /// Minecraft Forge (legacy and modern).
    FORGE("Forge"),
    /// NeoForge.
    NEOFORGE("NeoForge"),
    /// OptiFine (client patches, no mod loader API).
    OPTIFINE("OptiFine"),
    /// Legacy LiteLoader.
    LITELOADER("LiteLoader");

    private final String label;

    ModLoader(String label) {
        this.label = label;
    }

    /// Human readable loader name.
    public String label() {
        return label;
    }
}
