package com.craftlauncher.download;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/// Parsed `<version>.json`, reduced to the data the installer and launcher need.
///
/// Loader profiles (`Fabric`, `Quilt`, `Forge`, ...) are partial documents that
/// declare `inheritsFrom`; [VersionResolution] merges them with their parent.
///
/// @param id version id
/// @param type release type
/// @param client the client jar artifact, or `null` when inherited from a parent
/// @param assetIndexId asset index id, or `null` when inherited from a parent
/// @param assetIndex the asset index artifact, or `null` when absent
/// @param loggingConfig the client log configuration artifact, or `null` when absent
/// @param loggingArgument the JVM logging argument template, or `null` when absent
/// @param libraries classpath libraries that apply to the current operating system
/// @param natives native jars that have to be extracted before launch
/// @param mainClass game main class, or `null` when inherited from a parent
/// @param jvmArguments JVM arguments with placeholders, empty for legacy versions
/// @param gameArguments game arguments with placeholders, empty for legacy versions
/// @param structuredArguments whether the version uses the modern `arguments` format
/// @param legacyArguments the legacy `minecraftArguments` template, or `null` when absent
/// @param javaMajor required Java major version, or `0` when unspecified
/// @param javaComponent Mojang java runtime component name (e.g. `java-runtime-delta`), or `null`
/// @param inheritsFrom parent version id, or `null` for a root document
public record VersionDetails(String id, String type, Artifact client, String assetIndexId,
                             Artifact assetIndex, Artifact loggingConfig, String loggingArgument,
                             List<LibraryArtifact> libraries, List<NativeArtifact> natives,
                             String mainClass, List<String> jvmArguments, List<String> gameArguments,
                             boolean structuredArguments, String legacyArguments, int javaMajor,
                             String javaComponent, String inheritsFrom) {

    /// Fallback path prefixes a native jar extraction has to skip.
    private static final List<String> DEFAULT_NATIVES_EXCLUDES = List.of("META-INF/");

    /// Parses a version JSON document for the current operating system.
    ///
    /// @param json raw version JSON
    /// @return parsed details
    /// @throws IllegalArgumentException when the document is malformed
    public static VersionDetails parse(String json) {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        return parse(root);
    }

    /// Parses a version JSON object for the current operating system.
    ///
    /// @param root parsed JSON object
    /// @return parsed details
    public static VersionDetails parse(JsonObject root) {
        String id = VersionManifest.string(root, "id", "");
        String type = VersionManifest.string(root, "type", "release");
        String mainClass = VersionManifest.optionalString(root, "mainClass");
        String inheritsFrom = VersionManifest.optionalString(root, "inheritsFrom");

        JsonObject downloads = object(root, "downloads");
        Artifact client = artifact(downloads, "client");

        String assetIndexId = null;
        Artifact assetIndex = null;
        if (root.has("assetIndex") && root.get("assetIndex").isJsonObject()) {
            JsonObject index = root.getAsJsonObject("assetIndex");
            assetIndexId = VersionManifest.optionalString(index, "id");
            assetIndex = artifactFrom(index);
        }
        if (assetIndexId == null) {
            assetIndexId = VersionManifest.optionalString(root, "assets");
        }

        Artifact logging = null;
        String loggingArgument = null;
        JsonObject loggingObject = object(root, "logging");
        if (loggingObject != null) {
            JsonObject clientLogging = object(loggingObject, "client");
            if (clientLogging != null) {
                logging = artifactFrom(object(clientLogging, "file"));
                loggingArgument = VersionManifest.optionalString(clientLogging, "argument");
            }
        }

        String osName = currentOsName();
        String arch = currentArchSuffix();
        List<LibraryArtifact> libraries = new ArrayList<>();
        List<NativeArtifact> natives = new ArrayList<>();
        Set<String> nativePaths = new LinkedHashSet<>();
        JsonArray libraryArray = root.getAsJsonArray("libraries");
        if (libraryArray != null) {
            for (JsonElement element : libraryArray) {
                JsonObject library = element.getAsJsonObject();
                if (!allowed(library, osName)) {
                    continue;
                }
                JsonObject libraryDownloads = object(library, "downloads");
                JsonObject artifactObject = libraryDownloads == null ? null : object(libraryDownloads, "artifact");
                String artifactPath = null;
                String artifactUrl = null;
                String artifactSha1 = null;
                long artifactSize = -1;
                if (artifactObject != null) {
                    artifactPath = VersionManifest.optionalString(artifactObject, "path");
                    artifactUrl = VersionManifest.optionalString(artifactObject, "url");
                    artifactSha1 = VersionManifest.optionalString(artifactObject, "sha1");
                    artifactSize = size(artifactObject);
                }
                if (artifactPath == null) {
                    // Loader profiles such as Fabric/Quilt specify a maven coordinate
                    // plus a repository instead of a `downloads.artifact` object. Only
                    // fall back for entries without any `downloads` block: legacy
                    // versions list natives-only libraries (for example
                    // lwjgl-platform) that must not be added to the classpath.
                    if (libraryDownloads == null && !library.has("natives")) {
                        MavenCoordinate coordinate = MavenCoordinate.parse(
                                VersionManifest.optionalString(library, "name"));
                        if (coordinate != null) {
                            String repository = VersionManifest.optionalString(library, "url");
                            String base = repository == null || repository.isBlank()
                                    ? "https://libraries.minecraft.net/" : repository;
                            artifactPath = coordinate.path();
                            artifactUrl = base.endsWith("/") ? base + artifactPath : base + "/" + artifactPath;
                            artifactSha1 = VersionManifest.optionalString(library, "sha1");
                            artifactSize = size(library);
                        }
                    }
                }
                if (artifactPath != null && artifactUrl != null) {
                    libraries.add(new LibraryArtifact(artifactPath, artifactUrl, artifactSha1, artifactSize));
                    // Modern versions ship their native jars as ordinary artifacts whose
                    // file name carries the platform classifier.
                    if (isNativePath(artifactPath, osName) && nativePaths.add(artifactPath)) {
                        natives.add(new NativeArtifact(artifactPath, artifactUrl, artifactSha1, artifactSize,
                                excludesOf(library)));
                    }
                }
                JsonObject nativeMapping = object(library, "natives");
                if (nativeMapping != null && libraryDownloads != null) {
                    String classifier = VersionManifest.optionalString(nativeMapping, osName);
                    if (classifier != null) {
                        String resolved = classifier.replace("${arch}", arch);
                        JsonObject classifiers = object(libraryDownloads, "classifiers");
                        JsonObject nativeObject = classifiers == null ? null : object(classifiers, resolved);
                        if (nativeObject != null) {
                            String path = VersionManifest.optionalString(nativeObject, "path");
                            String url = VersionManifest.optionalString(nativeObject, "url");
                            if (path != null && url != null && nativePaths.add(path)) {
                                natives.add(new NativeArtifact(path, url,
                                        VersionManifest.optionalString(nativeObject, "sha1"),
                                        size(nativeObject), excludesOf(library)));
                            }
                        }
                    }
                }
            }
        }

        List<String> jvmArguments = argumentList(root, "jvm", osName);
        List<String> gameArguments = argumentList(root, "game", osName);
        boolean structuredArguments = root.has("arguments") && root.get("arguments").isJsonObject();
        String legacyArguments = VersionManifest.optionalString(root, "minecraftArguments");

        int javaMajor = 0;
        String javaComponent = null;
        JsonObject javaVersion = object(root, "javaVersion");
        if (javaVersion != null) {
            if (javaVersion.has("majorVersion")) {
                javaMajor = javaVersion.get("majorVersion").getAsInt();
            }
            javaComponent = VersionManifest.optionalString(javaVersion, "component");
        }

        return new VersionDetails(id, type, client, assetIndexId, assetIndex, logging, loggingArgument,
                List.copyOf(libraries), List.copyOf(natives), mainClass,
                List.copyOf(jvmArguments), List.copyOf(gameArguments), structuredArguments,
                legacyArguments, javaMajor, javaComponent, inheritsFrom);
    }

    /// Merges a child document on top of its parent document.
    ///
    /// The child wins for scalar fields; argument and library lists are appended
    /// parent first so the child overrides duplicates.
    ///
    /// @param child loader document
    /// @param parent parent (usually vanilla) document
    /// @return merged document; `inheritsFrom` is cleared
    public static VersionDetails merge(VersionDetails child, VersionDetails parent) {
        Map<String, LibraryArtifact> libraryByKey = new LinkedHashMap<>();
        for (LibraryArtifact library : parent.libraries()) {
            libraryByKey.put(artifactKey(library.path()), library);
        }
        for (LibraryArtifact library : child.libraries()) {
            String key = artifactKey(library.path());
            LibraryArtifact existing = libraryByKey.get(key);
            // Loaders bundle newer versions of libraries (for example ASM). Keeping
            // both copies breaks loaders that verify the classpath (Fabric refuses
            // to start with duplicate ASM classes), so the newest version wins.
            if (existing == null || compareVersions(artifactVersion(library.path()),
                    artifactVersion(existing.path())) > 0) {
                libraryByKey.put(key, library);
            }
        }
        List<LibraryArtifact> libraries = new ArrayList<>(libraryByKey.values());

        Map<String, NativeArtifact> nativeByPath = new LinkedHashMap<>();
        for (NativeArtifact nativeArtifact : parent.natives()) {
            nativeByPath.put(nativeArtifact.path(), nativeArtifact);
        }
        for (NativeArtifact nativeArtifact : child.natives()) {
            nativeByPath.put(nativeArtifact.path(), nativeArtifact);
        }

        List<String> jvmArguments = new ArrayList<>(parent.jvmArguments());
        jvmArguments.addAll(child.jvmArguments());
        // A loader may expose only `arguments` while the vanilla parent still uses
        // the legacy `minecraftArguments` template (for example LiteLoader on
        // 1.7.10). Inline the parent template so the merged document keeps the
        // username/game directory flags the game needs.
        List<String> gameArguments = new ArrayList<>();
        if (!parent.structuredArguments()) {
            gameArguments.addAll(legacyTokens(parent.legacyArguments()));
        }
        gameArguments.addAll(parent.gameArguments());
        if (!child.structuredArguments()) {
            gameArguments.addAll(legacyTokens(child.legacyArguments()));
        }
        gameArguments.addAll(child.gameArguments());

        return new VersionDetails(
                child.id(),
                child.type() != null ? child.type() : parent.type(),
                child.client() != null ? child.client() : parent.client(),
                child.assetIndexId() != null ? child.assetIndexId() : parent.assetIndexId(),
                child.assetIndex() != null ? child.assetIndex() : parent.assetIndex(),
                child.loggingConfig() != null ? child.loggingConfig() : parent.loggingConfig(),
                child.loggingArgument() != null ? child.loggingArgument() : parent.loggingArgument(),
                List.copyOf(libraries),
                List.copyOf(nativeByPath.values()),
                child.mainClass() != null ? child.mainClass() : parent.mainClass(),
                List.copyOf(jvmArguments),
                List.copyOf(gameArguments),
                parent.structuredArguments() || child.structuredArguments(),
                child.legacyArguments() != null ? child.legacyArguments() : parent.legacyArguments(),
                child.javaMajor() > 0 ? child.javaMajor() : parent.javaMajor(),
                child.javaComponent() != null ? child.javaComponent() : parent.javaComponent(),
                null);
    }

    /// Operating system name as used by Mojang rules.
    public static String currentOsName() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (os.contains("win")) {
            return "windows";
        }
        if (os.contains("mac")) {
            return "osx";
        }
        return "linux";
    }

    /// Architecture suffix used by native classifier templates (`64` or `32`).
    public static String currentArchSuffix() {
        String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
        return arch.contains("64") ? "64" : "32";
    }

    /// Evaluates a rule array for the current platform.
    ///
    /// Rules that require optional launcher features never match because this
    /// launcher does not enable any of them.
    ///
    /// @param rules rule array, or `null` when the entry applies unconditionally
    /// @return whether the entry applies
    public static boolean rulesAllow(JsonArray rules) {
        if (rules == null) {
            return true;
        }
        String osName = currentOsName();
        boolean allow = false;
        for (JsonElement element : rules) {
            JsonObject rule = element.getAsJsonObject();
            if (!ruleMatches(rule, osName)) {
                continue;
            }
            allow = "allow".equals(VersionManifest.string(rule, "action", "disallow"));
        }
        return allow;
    }

    /// Evaluates the library rules for the current platform.
    private static boolean allowed(JsonObject library, String osName) {
        if (!library.has("rules")) {
            return true;
        }
        boolean allow = false;
        for (JsonElement element : library.getAsJsonArray("rules")) {
            JsonObject rule = element.getAsJsonObject();
            if (!ruleMatches(rule, osName)) {
                continue;
            }
            allow = "allow".equals(VersionManifest.string(rule, "action", "disallow"));
        }
        return allow;
    }

    /// Whether a single rule applies to the current platform.
    private static boolean ruleMatches(JsonObject rule, String osName) {
        if (rule.has("features")) {
            return false;
        }
        if (!rule.has("os") || !rule.get("os").isJsonObject()) {
            return true;
        }
        JsonObject os = rule.getAsJsonObject("os");
        String name = VersionManifest.optionalString(os, "name");
        if (name != null && !name.equals(osName)) {
            return false;
        }
        String arch = VersionManifest.optionalString(os, "arch");
        return arch == null || arch.equals(currentRuleArch());
    }

    /// Architecture name used by `os.arch` rules (`x86`, `x86_64`, `arm64`).
    public static String currentRuleArch() {
        String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
        if (arch.contains("arm64") || arch.contains("aarch64")) {
            return "arm64";
        }
        if (arch.contains("64")) {
            return "x86_64";
        }
        return "x86";
    }

    /// Collects the arguments of one `arguments` section.
    private static List<String> argumentList(JsonObject root, String key, String osName) {
        JsonObject arguments = object(root, "arguments");
        if (arguments == null) {
            return List.of();
        }
        JsonArray array = arguments.getAsJsonArray(key);
        if (array == null) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        for (JsonElement element : array) {
            if (element.isJsonPrimitive()) {
                result.add(element.getAsString());
                continue;
            }
            JsonObject conditional = element.getAsJsonObject();
            JsonArray rules = conditional.getAsJsonArray("rules");
            if (rules != null && !rulesAllow(rules)) {
                continue;
            }
            JsonElement value = conditional.get("value");
            if (value == null) {
                continue;
            }
            if (value.isJsonArray()) {
                for (JsonElement item : value.getAsJsonArray()) {
                    result.add(item.getAsString());
                }
            } else {
                result.add(value.getAsString());
            }
        }
        return result;
    }

    /// Whether an artifact path looks like a platform specific native jar.
    private static boolean isNativePath(String path, String osName) {
        if (!path.contains("natives-")) {
            return false;
        }
        String name = path.toLowerCase(Locale.ROOT);
        return switch (osName) {
            case "windows" -> name.contains("windows");
            case "osx" -> name.contains("macos") || name.contains("osx");
            default -> name.contains("linux");
        };
    }

    /// Reads the `extract.exclude` prefixes of a library.
    private static List<String> excludesOf(JsonObject library) {
        JsonObject extract = object(library, "extract");
        if (extract == null) {
            return DEFAULT_NATIVES_EXCLUDES;
        }
        JsonArray exclude = extract.getAsJsonArray("exclude");
        if (exclude == null) {
            return DEFAULT_NATIVES_EXCLUDES;
        }
        List<String> result = new ArrayList<>();
        for (JsonElement element : exclude) {
            result.add(element.getAsString());
        }
        return List.copyOf(result);
    }

    /// Reads an object field, returning `null` when absent or not an object.
    private static JsonObject object(JsonObject parent, String key) {
        if (parent == null || !parent.has(key) || parent.get(key).isJsonNull()
                || !parent.get(key).isJsonObject()) {
            return null;
        }
        return parent.getAsJsonObject(key);
    }

    /// Reads a nested `downloads.<key>` artifact.
    private static Artifact artifact(JsonObject downloads, String key) {
        JsonObject object = object(downloads, key);
        return object == null ? null : artifactFrom(object);
    }

    /// Builds an artifact from a `{url, sha1, size}` object.
    private static Artifact artifactFrom(JsonObject object) {
        if (object == null) {
            return null;
        }
        String url = VersionManifest.optionalString(object, "url");
        if (url == null) {
            return null;
        }
        return new Artifact(url, VersionManifest.optionalString(object, "sha1"), size(object));
    }

    /// Reads a size field, defaulting to `-1`.
    private static long size(JsonObject object) {
        return object != null && object.has("size") && !object.get("size").isJsonNull()
                ? object.get("size").getAsLong()
                : -1;
    }

    /// Builds the deduplication key of a maven path: `groupPath/artifact/classifier`.
    ///
    /// The group path may span several segments (`net/fabricmc`), so the key is
    /// derived from the last three path segments plus the file classifier.
    ///
    /// @param path maven repository path (`groupPath/artifact/version/artifact-version.jar`)
    /// @return key that identifies one artifact variant
    static String artifactKey(String path) {
        String[] parts = path.split("/");
        if (parts.length < 4) {
            return path;
        }
        String groupPath = String.join("/", java.util.Arrays.copyOf(parts, parts.length - 3));
        String artifact = parts[parts.length - 3];
        String version = parts[parts.length - 2];
        String file = parts[parts.length - 1];
        return groupPath + "/" + artifact + "/" + classifierOf(file, artifact, version);
    }

    /// Extracts the classifier (`natives-windows`, …) from a maven file name.
    ///
    /// @param file file name such as `lwjgl-3.3.3-natives-windows.jar`
    /// @param artifact artifact id
    /// @param version version string
    /// @return classifier without the leading dash, or an empty string
    private static String classifierOf(String file, String artifact, String version) {
        String prefix = artifact + "-" + version;
        if (!file.startsWith(prefix) || !file.endsWith(".jar")) {
            return "";
        }
        String classifier = file.substring(prefix.length(), file.length() - 4);
        return classifier.startsWith("-") ? classifier.substring(1) : classifier;
    }

    /// Extracts the version segment of a maven path.
    ///
    /// @param path maven repository path
    /// @return version string, or an empty string when the path is not maven shaped
    static String artifactVersion(String path) {
        String[] parts = path.split("/");
        return parts.length >= 3 ? parts[parts.length - 2] : "";
    }

    /// Compares version strings numerically segment by segment.
    ///
    /// @param left first version
    /// @param right second version
    /// @return positive when `left` is newer
    static int compareVersions(String left, String right) {
        String[] leftParts = left.split("[.\\-+_]");
        String[] rightParts = right.split("[.\\-+_]");
        int length = Math.max(leftParts.length, rightParts.length);
        for (int index = 0; index < length; index++) {
            String leftPart = index < leftParts.length ? leftParts[index] : "0";
            String rightPart = index < rightParts.length ? rightParts[index] : "0";
            long leftNumber = parseNumber(leftPart);
            long rightNumber = parseNumber(rightPart);
            if (leftNumber != rightNumber) {
                return Long.compare(leftNumber, rightNumber);
            }
        }
        return 0;
    }

    /// Parses the leading digits of a version segment.
    ///
    /// @param part version segment
    /// @return numeric value, or -1 when the segment does not start with a digit
    private static long parseNumber(String part) {
        int end = 0;
        while (end < part.length() && Character.isDigit(part.charAt(end))) {
            end++;
        }
        if (end == 0) {
            return -1;
        }
        try {
            return Long.parseLong(part.substring(0, end));
        } catch (NumberFormatException exception) {
            return -1;
        }
    }

    /// Splits a legacy `minecraftArguments` template into single tokens.
    ///
    /// @param legacyArguments template string, may be `null`
    /// @return tokens; empty when the template is absent
    private static List<String> legacyTokens(String legacyArguments) {
        if (legacyArguments == null || legacyArguments.isBlank()) {
            return List.of();
        }
        List<String> tokens = new ArrayList<>();
        for (String token : legacyArguments.trim().split("\\s+")) {
            if (!token.isEmpty()) {
                tokens.add(token);
            }
        }
        return tokens;
    }

    /// Maven coordinate split into its file path, e.g. `org/ow2/asm/asm/9.10.1/asm-9.10.1.jar`.
    ///
    /// @param name maven coordinate `group:artifact:version`
    private record MavenCoordinate(String group, String artifact, String version) {

        /// Parses a maven coordinate, returning `null` when the shape is unexpected.
        private static MavenCoordinate parse(String name) {
            if (name == null || name.isBlank()) {
                return null;
            }
            String[] parts = name.split(":");
            if (parts.length < 3) {
                return null;
            }
            String version = parts[2];
            String classifier = parts.length > 3 ? parts[3] : null;
            return new MavenCoordinate(parts[0], parts[1], version + (classifier == null ? "" : ""));
        }

        /// Relative path inside a maven repository.
        private String path() {
            String groupPath = group.replace('.', '/');
            String base = groupPath + "/" + artifact + "/" + version + "/" + artifact + "-" + version;
            return base + ".jar";
        }
    }
}
