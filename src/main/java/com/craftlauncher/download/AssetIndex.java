package com.craftlauncher.download;

import java.util.Map;

/// Parsed asset index document.
///
/// @param objects asset name to object mapping
/// @param virtual whether the objects have to be materialised as loose files under `assets/virtual/<id>`
/// @param mapToResources whether the objects have to be copied into the game directory's `resources` folder
public record AssetIndex(Map<String, AssetObject> objects, boolean virtual, boolean mapToResources) {
}
