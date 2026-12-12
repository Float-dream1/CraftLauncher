package com.craftlauncher.mod;

/// One declared dependency of a mod version.
///
/// Modrinth returns dependencies as objects with the target project, an optional
/// pinned version and a dependency type (`required`, `optional`, `incompatible`,
/// `embedded`). Only `required` entries without a pinned version are resolved to
/// the newest compatible release by the launcher.
///
/// @param projectId      Modrinth project id of the dependency
/// @param versionId      pinned version id, or an empty string when not pinned
/// @param dependencyType `required`, `optional`, `incompatible` or `embedded`
public record ModDependency(String projectId, String versionId, String dependencyType) {

    /// Whether the game cannot load the mod without this dependency.
    ///
    /// @return `true` for `required` dependencies
    public boolean required() {
        return "required".equalsIgnoreCase(dependencyType);
    }
}
