package com.craftlauncher.download;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.LinkedHashMap;
import java.util.Map;

/// Parses asset index documents (`assets/indexes/<id>.json`).
public final class AssetIndexParser {

    private AssetIndexParser() {
    }

    /// Parses a complete asset index document.
    ///
    /// @param json raw asset index body
    /// @return parsed index with its legacy layout flags
    /// @throws IllegalArgumentException when the document is malformed
    public static AssetIndex parseIndex(String json) {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        Map<String, AssetObject> objects = new LinkedHashMap<>();
        if (root.has("objects") && root.get("objects").isJsonObject()) {
            for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject("objects").entrySet()) {
                JsonObject object = entry.getValue().getAsJsonObject();
                String hash = VersionManifest.optionalString(object, "hash");
                if (hash == null) {
                    continue;
                }
                long size = object.has("size") ? object.get("size").getAsLong() : -1;
                objects.put(entry.getKey(), new AssetObject(hash, size));
            }
        }
        return new AssetIndex(objects, bool(root, "virtual"), bool(root, "map_to_resources"));
    }

    /// Extracts every asset object entry from an index document.
    ///
    /// @param json raw asset index body
    /// @return asset name to object mapping, empty when the document has no objects
    /// @throws IllegalArgumentException when the document is malformed
    public static Map<String, AssetObject> parse(String json) {
        return parseIndex(json).objects();
    }

    /// Reads a boolean flag, treating a missing field as `false`.
    private static boolean bool(JsonObject root, String key) {
        return root.has(key) && !root.get(key).isJsonNull() && root.get(key).getAsBoolean();
    }
}
