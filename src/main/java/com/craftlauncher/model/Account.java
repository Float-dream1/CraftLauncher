package com.craftlauncher.model;

/// A launcher account.
///
/// The template only implements offline accounts; [AccountType#MICROSOFT] is
/// present so the UI and the data model are ready for a real OAuth flow.
///
/// @param name the display name of the player
/// @param type how the account authenticates
/// @param lastUsed human-readable "last used" label
/// @param accent style suffix used for the generated avatar (`a`–`e`)
public record Account(String name, AccountType type, String lastUsed, String accent) {

    /// Authentication source of an account.
    public enum AccountType {
        /// A local, unauthenticated profile.
        OFFLINE("离线"),
        /// A Microsoft/Xbox Live account.
        MICROSOFT("Microsoft");

        private final String label;

        AccountType(String label) {
            this.label = label;
        }

        /// Human readable label shown in the UI.
        public String label() {
            return label;
        }
    }

    /// First character used for the generated avatar.
    public String initial() {
        return name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase();
    }
}
