package com.craftlauncher.mod;

/// Supported mod repositories.
///
/// The launcher only downloads from Modrinth: it exposes a public JSON API and
/// needs no credentials.
public enum ModSource {
    /// Open mod platform with a public JSON API.
    MODRINTH("Modrinth");

    private final String label;

    ModSource(String label) {
        this.label = label;
    }

    /// Human readable name shown in the segmented filter.
    public String label() {
        return label;
    }

    /// Resolves a label back to its source, defaulting to Modrinth.
    ///
    /// @param label segmented button label
    /// @return matching source or {@link #MODRINTH} when unknown
    public static ModSource fromLabel(String label) {
        for (ModSource source : values()) {
            if (source.label.equalsIgnoreCase(label)) {
                return source;
            }
        }
        return MODRINTH;
    }
}
