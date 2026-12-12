package com.craftlauncher.core;

/// Every top-level destination of the application.
public enum ScreenId {
    /// Dashboard with the selected instance and recent activity.
    HOME("首页", "home"),
    /// Installed game instances.
    VERSIONS("版本管理", "apps"),
    /// Installed and downloadable mods.
    MODS("模组", "extension"),
    /// Version catalog.
    DOWNLOAD("下载", "download"),
    /// Account management.
    ACCOUNTS("账户", "person"),
    /// Launcher preferences.
    SETTINGS("设置", "settings");

    private final String title;
    private final String icon;

    ScreenId(String title, String icon) {
        this.title = title;
        this.icon = icon;
    }

    /// Title displayed in the top app bar.
    public String title() {
        return title;
    }

    /// Material Symbols icon name.
    public String icon() {
        return icon;
    }

    /// Whether the screen appears in the main rail section.
    public boolean inPrimaryNavigation() {
        return this != SETTINGS;
    }
}
