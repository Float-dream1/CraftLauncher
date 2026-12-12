package com.craftlauncher.download;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.List;

/// Parsed `version_manifest_v2.json`.
///
/// @param latestRelease id of the newest release
/// @param latestSnapshot id of the newest snapshot
/// @param versions every known version, newest first
public record VersionManifest(String latestRelease, String latestSnapshot, List<VersionSummary> versions) {

    /// Parses the manifest JSON document.
    ///
    /// @param json raw manifest body
    /// @return parsed manifest
    /// @throws IllegalArgumentException when the document is malformed
    public static VersionManifest parse(String json) {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        String latestRelease = "";
        String latestSnapshot = "";
        if (root.has("latest") && root.get("latest").isJsonObject()) {
            JsonObject latest = root.getAsJsonObject("latest");
            latestRelease = string(latest, "release", "");
            latestSnapshot = string(latest, "snapshot", "");
        }
        List<VersionSummary> versions = new ArrayList<>();
        JsonArray array = root.getAsJsonArray("versions");
        if (array != null) {
            for (JsonElement element : array) {
                JsonObject entry = element.getAsJsonObject();
                versions.add(new VersionSummary(
                        string(entry, "id", ""),
                        string(entry, "type", "release"),
                        string(entry, "url", ""),
                        optionalString(entry, "sha1"),
                        entry.has("size") ? entry.get("size").getAsLong() : -1,
                        string(entry, "releaseTime", "")));
            }
        }
        return new VersionManifest(latestRelease, latestSnapshot, List.copyOf(versions));
    }

    /// Finds a version by id.
    ///
    /// @param id version id
    /// @return the summary, or `null` when unknown
    public VersionSummary find(String id) {
        for (VersionSummary summary : versions) {
            if (summary.id().equals(id)) {
                return summary;
            }
        }
        return null;
    }

    /// Reads a required string field.
    static String string(JsonObject object, String key, String fallback) {
        return object.has(key) && !object.get(key).isJsonNull()
                ? object.get(key).getAsString()
                : fallback;
    }

    /// Reads an optional string field.
    static String optionalString(JsonObject object, String key) {
        return object.has(key) && !object.get(key).isJsonNull()
                ? object.get(key).getAsString()
                : null;
    }
}
