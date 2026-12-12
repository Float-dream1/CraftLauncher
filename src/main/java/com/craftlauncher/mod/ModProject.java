package com.craftlauncher.mod;

/// A mod project returned by a repository search.
///
/// @param source     repository that produced the hit
/// @param id         repository specific identifier
/// @param slug       URL friendly identifier, may be blank
/// @param name       display name
/// @param summary    one line description
/// @param author     first author name, may be blank
/// @param downloads  total download count
/// @param pageUrl    project page, may be blank
public record ModProject(ModSource source, String id, String slug, String name, String summary,
                         String author, long downloads, String pageUrl) {
}
