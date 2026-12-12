package com.craftlauncher.mod;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.ProxySelector;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/// Minimal client for the public Modrinth API (`api.modrinth.com/v2`).
///
/// The API is keyless; the user agent identifies the launcher as required by the
/// platform rules. Search results are filtered by the instance's game version and
/// loader through facets.
public final class ModrinthClient {
    /// Public API base URL.
    private static final String BASE = "https://api.modrinth.com/v2";

    /// User agent required by the Modrinth API rules.
    private static final String USER_AGENT = "CraftLauncher/0.8.1 (+https://github.com/craftlauncher)";

    /// Shared HTTP client honouring the system proxy.
    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(20))
            .proxy(ProxySelector.getDefault())
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    /// Searches mod projects.
    ///
    /// @param query       free text query, may be blank
    /// @param gameVersion Minecraft version facet, may be blank
    /// @param loaderKey   loader category such as `fabric`, may be blank
    /// @return up to twenty projects sorted by relevance
    /// @throws IOException          when the request fails
    /// @throws InterruptedException when the worker is interrupted
    public List<ModProject> search(String query, String gameVersion, String loaderKey)
            throws IOException, InterruptedException {
        List<String> facets = new ArrayList<>();
        facets.add("[\"project_type:mod\"]");
        if (gameVersion != null && !gameVersion.isBlank()) {
            facets.add("[\"versions:" + gameVersion.trim() + "\"]");
        }
        if (loaderKey != null && !loaderKey.isBlank()) {
            facets.add("[\"categories:" + loaderKey.trim() + "\"]");
        }
        String url = BASE + "/search?limit=20"
                + "&query=" + encode(query == null ? "" : query)
                + "&facets=" + encode("[" + String.join(",", facets) + "]");
        JsonObject root = JsonParser.parseString(get(url)).getAsJsonObject();
        List<ModProject> projects = new ArrayList<>();
        for (JsonElement element : root.getAsJsonArray("hits")) {
            JsonObject hit = element.getAsJsonObject();
            String slug = string(hit, "slug");
            projects.add(new ModProject(
                    ModSource.MODRINTH,
                    string(hit, "project_id"),
                    slug,
                    string(hit, "title"),
                    string(hit, "description"),
                    string(hit, "author"),
                    number(hit, "downloads"),
                    slug.isBlank() ? "" : "https://modrinth.com/mod/" + slug));
        }
        return projects;
    }

    /// Lists candidate files of a project for the given version and loader.
    ///
    /// @param project     project to inspect
    /// @param gameVersion Minecraft version, may be blank
    /// @param loaderKey   loader category, may be blank
    /// @return newest first files that end with `.jar`
    /// @throws IOException          when the request fails
    /// @throws InterruptedException when the worker is interrupted
    public List<ModFileInfo> files(ModProject project, String gameVersion, String loaderKey)
            throws IOException, InterruptedException {
        StringBuilder url = new StringBuilder(BASE)
                .append("/project/").append(project.id()).append("/version?");
        if (gameVersion != null && !gameVersion.isBlank()) {
            url.append("game_versions=").append(encode("[\"" + gameVersion.trim() + "\"]")).append('&');
        }
        if (loaderKey != null && !loaderKey.isBlank()) {
            url.append("loaders=").append(encode("[\"" + loaderKey.trim() + "\"]")).append('&');
        }
        JsonArray versions = JsonParser.parseString(get(url.toString())).getAsJsonArray();
        List<ModFileInfo> files = new ArrayList<>();
        for (JsonElement element : versions) {
            JsonObject version = element.getAsJsonObject();
            String versionLabel = string(version, "version_number");
            for (JsonElement fileElement : version.getAsJsonArray("files")) {
                JsonObject file = fileElement.getAsJsonObject();
                String fileName = string(file, "filename");
                if (!fileName.toLowerCase(Locale.ROOT).endsWith(".jar")) {
                    continue;
                }
                String downloadUrl = string(file, "url");
                if (downloadUrl.isBlank()) {
                    continue;
                }
                files.add(new ModFileInfo(fileName, versionLabel, downloadUrl, number(file, "size"),
                        project.pageUrl()));
                break;
            }
        }
        return files;
    }

    /// Lists every downloadable version of a project, newest first.
    ///
    /// Used by update probes that need an older compatible build; the regular
    /// {@link #files(ModProject, String, String)} call only exposes files matching
    /// the requested game version.
    ///
    /// @param projectId Modrinth project id
    /// @return parsed versions that carry a download URL
    /// @throws IOException          when the request fails
    /// @throws InterruptedException when the worker is interrupted
    public List<ModVersionInfo> allVersions(String projectId) throws IOException, InterruptedException {
        JsonArray versions = JsonParser.parseString(get(BASE + "/project/" + encode(projectId) + "/version"))
                .getAsJsonArray();
        List<ModVersionInfo> result = new ArrayList<>();
        for (JsonElement element : versions) {
            ModVersionInfo info = parseVersion(element.getAsJsonObject());
            if (info.downloadable()) {
                result.add(info);
            }
        }
        return result;
    }

    /// Looks up previously installed mod files by their SHA-1 hash.
    ///
    /// The hash endpoint is the reliable way to map a jar on disk back to its
    /// project and declared dependencies, even when the file was renamed.
    ///
    /// @param sha1 hashes of enabled and disabled mod files
    /// @return versions keyed by the hash they matched
    /// @throws IOException          when the request fails
    /// @throws InterruptedException when the worker is interrupted
    public java.util.Map<String, ModVersionInfo> versionsByHashes(List<String> sha1)
            throws IOException, InterruptedException {
        java.util.Map<String, ModVersionInfo> result = new java.util.LinkedHashMap<>();
        if (sha1 == null || sha1.isEmpty()) {
            return result;
        }
        StringBuilder body = new StringBuilder("{\"algorithm\":\"sha1\",\"hashes\":[");
        for (int index = 0; index < sha1.size(); index++) {
            if (index > 0) {
                body.append(',');
            }
            body.append('"').append(sha1.get(index)).append('"');
        }
        body.append("]}");
        JsonObject root = JsonParser.parseString(post(BASE + "/version_files", body.toString())).getAsJsonObject();
        for (java.util.Map.Entry<String, JsonElement> entry : root.entrySet()) {
            result.put(entry.getKey().toLowerCase(Locale.ROOT), parseVersion(entry.getValue().getAsJsonObject()));
        }
        return result;
    }

    /// Reads one version by id.
    ///
    /// @param versionId Modrinth version id
    /// @return parsed version
    /// @throws IOException          when the request fails
    /// @throws InterruptedException when the worker is interrupted
    public ModVersionInfo version(String versionId) throws IOException, InterruptedException {
        return parseVersion(JsonParser.parseString(get(BASE + "/version/" + encode(versionId)))
                .getAsJsonObject());
    }

    /// Reads project details by id.
    ///
    /// @param projectId Modrinth project id
    /// @return project descriptor
    /// @throws IOException          when the request fails
    /// @throws InterruptedException when the worker is interrupted
    public ModProject project(String projectId) throws IOException, InterruptedException {
        JsonObject project = JsonParser.parseString(get(BASE + "/project/" + encode(projectId))).getAsJsonObject();
        String slug = string(project, "slug");
        return new ModProject(
                ModSource.MODRINTH,
                string(project, "id"),
                slug,
                string(project, "title"),
                string(project, "description"),
                "",
                number(project, "downloads"),
                slug.isBlank() ? "" : "https://modrinth.com/mod/" + slug);
    }

    /// Finds the newest file of a project that works with the given version and loader.
    ///
    /// Used to resolve unpinned dependencies: Modrinth does not tell which file a
    /// dependency should use, only which project.
    ///
    /// @param projectId   Modrinth project id
    /// @param gameVersion Minecraft version
    /// @param loaderKey   loader category, may be blank
    /// @return newest compatible file, or `null` when nothing matches
    /// @throws IOException          when the request fails
    /// @throws InterruptedException when the worker is interrupted
    public ModVersionInfo latestCompatible(String projectId, String gameVersion, String loaderKey)
            throws IOException, InterruptedException {
        String base = BASE + "/project/" + encode(projectId) + "/version?";
        StringBuilder url = new StringBuilder(base);
        if (gameVersion != null && !gameVersion.isBlank()) {
            url.append("game_versions=").append(encode("[\"" + gameVersion.trim() + "\"]"));
        }
        if (loaderKey != null && !loaderKey.isBlank()) {
            if (url.charAt(url.length() - 1) != '?') {
                url.append('&');
            }
            url.append("loaders=").append(encode("[\"" + loaderKey.trim() + "\"]"));
        }
        JsonArray versions = JsonParser.parseString(get(url.toString())).getAsJsonArray();
        if (versions.isEmpty() && loaderKey != null && !loaderKey.isBlank()) {
            // Some dependencies are not tagged for the instance loader; retry without it.
            versions = JsonParser.parseString(get(base + "game_versions="
                    + encode("[\"" + gameVersion.trim() + "\"]"))).getAsJsonArray();
        }
        for (JsonElement element : versions) {
            ModVersionInfo version = parseVersion(element.getAsJsonObject());
            if (version.downloadable()) {
                return version;
            }
        }
        return null;
    }

    /// Parses one Modrinth version object.
    private static ModVersionInfo parseVersion(JsonObject version) {
        String projectId = string(version, "project_id");
        if (projectId.isBlank()) {
            projectId = string(version, "projectId");
        }
        String fileName = "";
        String downloadUrl = "";
        long size = 0;
        JsonArray files = version.has("files") && version.get("files").isJsonArray()
                ? version.getAsJsonArray("files") : new JsonArray();
        for (JsonElement fileElement : files) {
            JsonObject file = fileElement.getAsJsonObject();
            String candidate = string(file, "filename");
            if (!candidate.toLowerCase(Locale.ROOT).endsWith(".jar")) {
                continue;
            }
            fileName = candidate;
            downloadUrl = string(file, "url");
            size = number(file, "size");
            if (downloadUrl.isBlank()) {
                fileName = "";
            }
            if (!downloadUrl.isBlank()) {
                break;
            }
        }
        List<ModDependency> dependencies = new ArrayList<>();
        JsonArray declared = version.has("dependencies") && version.get("dependencies").isJsonArray()
                ? version.getAsJsonArray("dependencies") : new JsonArray();
        for (JsonElement element : declared) {
            JsonObject dependency = element.getAsJsonObject();
            dependencies.add(new ModDependency(
                    string(dependency, "project_id"),
                    string(dependency, "version_id"),
                    string(dependency, "dependency_type")));
        }
        return new ModVersionInfo(projectId, string(version, "id"), string(version, "version_number"),
                fileName, downloadUrl, size, List.copyOf(dependencies));
    }

    /// Performs a POST request and returns the UTF-8 body.
    private static String post(String url, String json) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(30))
                .header("User-Agent", USER_AGENT)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> response = CLIENT.send(request,
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() / 100 != 2) {
            throw new IOException("Modrinth 返回 HTTP " + response.statusCode());
        }
        return response.body();
    }

    /// Performs a GET request and returns the UTF-8 body.
    private static String get(String url) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(30))
                .header("User-Agent", USER_AGENT)
                .GET()
                .build();
        HttpResponse<String> response = CLIENT.send(request,
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() / 100 != 2) {
            throw new IOException("Modrinth 返回 HTTP " + response.statusCode());
        }
        return response.body();
    }

    /// URL-encodes a query parameter.
    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    /// Reads a string member, tolerating missing values.
    private static String string(JsonObject object, String key) {
        if (object == null || !object.has(key) || object.get(key).isJsonNull()) {
            return "";
        }
        try {
            return object.get(key).getAsString();
        } catch (RuntimeException ignored) {
            return "";
        }
    }

    /// Reads a numeric member, tolerating missing values.
    private static long number(JsonObject object, String key) {
        if (object == null || !object.has(key) || object.get(key).isJsonNull()) {
            return 0;
        }
        try {
            return object.get(key).getAsLong();
        } catch (RuntimeException ignored) {
            return 0;
        }
    }
}
