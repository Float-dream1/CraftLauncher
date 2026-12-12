package com.craftlauncher.core;

/// Color theme of the launcher.
public enum Theme {
    /// Dark Material 3 palette (the default).
    DARK("深色", "dark_mode", "theme-dark.css"),
    /// Light Material 3 palette.
    LIGHT("浅色", "light_mode", "theme-light.css");

    private final String label;
    private final String icon;
    private final String stylesheet;

    Theme(String label, String icon, String stylesheet) {
        this.label = label;
        this.icon = icon;
        this.stylesheet = stylesheet;
    }

    /// Human readable theme name.
    public String label() {
        return label;
    }

    /// Material Symbols icon that represents the theme.
    public String icon() {
        return icon;
    }

    /// File name of the theme stylesheet inside `com/craftlauncher/styles`.
    public String stylesheet() {
        return stylesheet;
    }

    /// The opposite theme.
    public Theme toggled() {
        return this == DARK ? LIGHT : DARK;
    }
}
