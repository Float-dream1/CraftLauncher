package com.craftlauncher.loader;

import com.craftlauncher.download.Http;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/// Fetches the list of installable loader builds for a Minecraft version.
///
/// Every list is fetched from the loader's own metadata endpoint and cached in
/// memory; the newest build is placed first.
public final class LoaderCatalog {
    /// Fabric loader list endpoint.
    private static final String FABRIC_LOADERS = "https://meta.fabricmc.net/v2/versions/loader/";

    /// Fabric loader profile endpoint.
    private static final String FABRIC_PROFILE = "https://meta.fabricmc.net/v2/versions/loader/";

    /// Quilt loader list endpoint.
    private static final String QUILT_LOADERS = "https://meta.quiltmc.org/v3/versions/loader/";

    /// Quilt loader profile endpoint.
    private static final String QUILT_PROFILE = "https://meta.quiltmc.org/v3/versions/loader/";

    /// Forge maven metadata.
    private static final String FORGE_METADATA =
            "https://maven.minecraftforge.net/net/minecraftforge/forge/maven-metadata.xml";

    /// NeoForge maven metadata.
    private static final String NEOFORGE_METADATA =
            "https://maven.neoforged.net/releases/net/neoforged/neoforge/maven-metadata.xml";

    /// BMCLAPI OptiFine catalogue.
    private static final String OPTIFINE_LIST = "https://bmclapi2.bangbang93.com/optifine/versionlist";

    /// LiteLoader version catalogue.
    private static final String LITELOADER_VERSIONS = "https://dl.liteloader.com/versions/versions.json";

    /// OptiFine download base.
    private static final String OPTIFINE_BASE = "https://bmclapi2.bangbang93.com/optifine/";

    /// LiteLoader public download base.
    private static final String LITELOADER_BASE = "https://dl.liteloader.com/versions/";

    /// Element matcher for maven metadata documents.
    private static final Pattern XML_VERSION = Pattern.compile("<version>([^<]+)</version>");

    /// Cache of loader lists, keyed by `loader|minecraftVersion`.
    private static final Map<String, List<LoaderVersion>> CACHE = new ConcurrentHashMap<>();

    private LoaderCatalog() {
    }

    /// Returns installable loader builds for a Minecraft version, newest first.
    ///
    /// @param loader loader family
    /// @param mcVersion base Minecraft version
    /// @return immutable list, possibly empty
    /// @throws IOException when the loader metadata cannot be fetched
    public static List<LoaderVersion> list(ModLoader loader, String mcVersion)
            throws IOException, InterruptedException {
        String key = loader.name() + "|" + mcVersion;
        List<LoaderVersion> cached = CACHE.get(key);
        if (cached != null) {
            return cached;
        }
        List<LoaderVersion> result = switch (loader) {
            case FABRIC -> fabric(mcVersion);
            case QUILT -> quilt(mcVersion);
            case FORGE -> forge(mcVersion);
            case NEOFORGE -> neoforge(mcVersion);
            case OPTIFINE -> optifine(mcVersion);
            case LITELOADER -> liteloader(mcVersion);
        };
        CACHE.put(key, result);
        return result;
    }

    /// Whether the loader family is available for a Minecraft version.
    ///
    /// @param loader loader family
    /// @param mcVersion base Minecraft version
    public static boolean supports(ModLoader loader, String mcVersion) {
        try {
            return !list(loader, mcVersion).isEmpty();
        } catch (IOException | InterruptedException exception) {
            return false;
        }
    }

    /// JSON profile URL for metadata driven loaders (Fabric, Quilt).
    ///
    /// @param loader loader family
    /// @param mcVersion base Minecraft version
    /// @param loaderVersion loader build
    /// @return URL, or `null` for loaders that are installed by a jar
    public static String profileUrl(ModLoader loader, String mcVersion, String loaderVersion) {
        return switch (loader) {
            case FABRIC -> FABRIC_PROFILE + mcVersion + "/" + loaderVersion + "/profile/json";
            case QUILT -> QUILT_PROFILE + mcVersion + "/" + loaderVersion + "/profile/json";
            default -> null;
        };
    }

    /// Installer jar URL for jar based loaders (Forge, NeoForge).
    ///
    /// @param loader loader family
    /// @param mcVersion base Minecraft version
    /// @param loaderVersion loader build
    /// @return URL, or `null` when the loader is not installed by an installer jar
    public static String installerJarUrl(ModLoader loader, String mcVersion, String loaderVersion) {
        return switch (loader) {
            case FORGE -> "https://maven.minecraftforge.net/net/minecraftforge/forge/" + loaderVersion
                    + "/forge-" + loaderVersion + "-installer.jar";
            case NEOFORGE -> "https://maven.neoforged.net/releases/net/neoforged/neoforge/" + loaderVersion
                    + "/neoforge-" + loaderVersion + "-installer.jar";
            default -> null;
        };
    }

    /// Loader lists from the Fabric meta API.
    private static List<LoaderVersion> fabric(String mcVersion) throws IOException, InterruptedException {
        JsonArray array = parser().parse(Http.getString(FABRIC_LOADERS + mcVersion)).getAsJsonArray();
        List<LoaderVersion> result = new ArrayList<>();
        for (JsonElement element : array) {
            JsonObject entry = element.getAsJsonObject();
            JsonObject loader = entry.getAsJsonObject("loader");
            String version = loader.has("version") ? loader.get("version").getAsString() : null;
            if (version != null) {
                result.add(new LoaderVersion(ModLoader.FABRIC, mcVersion, version, null));
            }
        }
        return List.copyOf(result);
    }

    /// Loader lists from the Quilt meta API.
    private static List<LoaderVersion> quilt(String mcVersion) throws IOException, InterruptedException {
        JsonArray array = parser().parse(Http.getString(QUILT_LOADERS + mcVersion)).getAsJsonArray();
        List<LoaderVersion> result = new ArrayList<>();
        for (JsonElement element : array) {
            JsonObject entry = element.getAsJsonObject();
            JsonObject loader = entry.getAsJsonObject("loader");
            String version = loader.has("version") ? loader.get("version").getAsString() : null;
            if (version != null) {
                result.add(new LoaderVersion(ModLoader.QUILT, mcVersion, version, null));
            }
        }
        return List.copyOf(result);
    }

    /// Forge builds for a Minecraft version from maven metadata.
    private static List<LoaderVersion> forge(String mcVersion) throws IOException, InterruptedException {
        String xml = Http.getString(FORGE_METADATA);
        String prefix = mcVersion + "-";
        List<String> versions = new ArrayList<>();
        Matcher matcher = XML_VERSION.matcher(xml);
        while (matcher.find()) {
            String version = matcher.group(1);
            if (version.startsWith(prefix) && version.indexOf('-', prefix.length()) < 0) {
                versions.add(version);
            }
        }
        versions.sort(LoaderCatalog::compareVersionDescending);
        List<LoaderVersion> result = new ArrayList<>(versions.size());
        for (String version : versions) {
            result.add(new LoaderVersion(ModLoader.FORGE, mcVersion, version,
                    installerJarUrl(ModLoader.FORGE, mcVersion, version)));
        }
        return List.copyOf(result);
    }

    /// NeoForge builds for a Minecraft version from maven metadata.
    private static List<LoaderVersion> neoforge(String mcVersion) throws IOException, InterruptedException {
        String xml = Http.getString(NEOFORGE_METADATA);
        String prefix = neoforgePrefix(mcVersion);
        List<String> versions = new ArrayList<>();
        Matcher matcher = XML_VERSION.matcher(xml);
        while (matcher.find()) {
            String version = matcher.group(1);
            if (version.startsWith(prefix)) {
                versions.add(version);
            }
        }
        versions.sort(LoaderCatalog::compareVersionDescending);
        List<LoaderVersion> result = new ArrayList<>(versions.size());
        for (String version : versions) {
            result.add(new LoaderVersion(ModLoader.NEOFORGE, mcVersion, version,
                    installerJarUrl(ModLoader.NEOFORGE, mcVersion, version)));
        }
        return List.copyOf(result);
    }

    /// OptiFine builds for a Minecraft version from BMCLAPI.
    private static List<LoaderVersion> optifine(String mcVersion) throws IOException, InterruptedException {
        JsonArray array = parser().parse(Http.getString(OPTIFINE_LIST)).getAsJsonArray();
        List<LoaderVersion> result = new ArrayList<>();
        for (JsonElement element : array) {
            JsonObject entry = element.getAsJsonObject();
            if (!entry.has("mcversion") || !mcVersion.equals(entry.get("mcversion").getAsString())) {
                continue;
            }
            String type = entry.get("type").getAsString();
            String patch = entry.get("patch").getAsString();
            String edition = type + "_" + patch;
            String url = OPTIFINE_BASE + mcVersion + "/" + type + "/" + patch;
            String note = patch.toLowerCase(java.util.Locale.ROOT).contains("pre") ? "预览版" : "";
            result.add(new LoaderVersion(ModLoader.OPTIFINE, mcVersion, edition, url, note));
        }
        return List.copyOf(result);
    }

    /// LiteLoader builds for a Minecraft version.
    private static List<LoaderVersion> liteloader(String mcVersion) throws IOException, InterruptedException {
        JsonObject root = parser().parse(Http.getString(LITELOADER_VERSIONS)).getAsJsonObject();
        JsonObject versions = root.getAsJsonObject("versions");
        if (versions == null || !versions.has(mcVersion)) {
            return List.of();
        }
        JsonObject mcEntry = versions.getAsJsonObject(mcVersion);
        JsonObject container = null;
        if (mcEntry.has("artefacts")) {
            container = mcEntry.getAsJsonObject("artefacts");
        } else if (mcEntry.has("snapshots")) {
            container = mcEntry.getAsJsonObject("snapshots");
        }
        if (container == null || !container.has("com.mumfrey:liteloader")) {
            return List.of();
        }
        JsonObject build = container.getAsJsonObject("com.mumfrey:liteloader");
        JsonObject latest = build.has("latest") ? build.getAsJsonObject("latest") : null;
        if (latest == null) {
            return List.of();
        }
        String version = latest.get("version").getAsString();
        // The metadata `file` field is not a stable download name for every build
        // (1.7.10 advertises `liteloader-1.7.10.jar` while the bucket stores
        // `liteloader-1.7.10_04.jar`), so the versioned file name is rebuilt.
        String relative = "com/mumfrey/liteloader/" + version + "/liteloader-" + version + ".jar";
        String url = LITELOADER_BASE + relative;
        String note = latest.has("stream") ? latest.get("stream").getAsString() : "";
        return List.of(new LoaderVersion(ModLoader.LITELOADER, mcVersion, version, url, note));
    }

    /// Maven prefix used by NeoForge for a Minecraft version.
    private static String neoforgePrefix(String mcVersion) {
        if ("1.20.1".equals(mcVersion)) {
            return "47.1.";
        }
        if (mcVersion.startsWith("1.")) {
            return mcVersion.substring(2) + ".";
        }
        return mcVersion + ".";
    }

    /// Compares two version strings so that the newest sorts first.
    private static int compareVersionDescending(String left, String right) {
        String[] leftParts = left.split("[^0-9]+");
        String[] rightParts = right.split("[^0-9]+");
        int length = Math.max(leftParts.length, rightParts.length);
        for (int index = 0; index < length; index++) {
            int leftValue = index < leftParts.length && !leftParts[index].isEmpty()
                    ? Integer.parseInt(leftParts[index]) : 0;
            int rightValue = index < rightParts.length && !rightParts[index].isEmpty()
                    ? Integer.parseInt(rightParts[index]) : 0;
            if (leftValue != rightValue) {
                return Integer.compare(rightValue, leftValue);
            }
        }
        return right.compareTo(left);
    }

    /// Gson parser instance.
    private static JsonParser parser() {
        return new JsonParser();
    }

    /// Exposes the cache for tests.
    public static Map<String, List<LoaderVersion>> cache() {
        return new LinkedHashMap<>(CACHE);
    }
}
