package com.craftlauncher.mod;

import com.craftlauncher.download.Http;
import com.craftlauncher.download.Sha1;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/// Reads, installs and toggles mod files inside `<instanceDir>/mods`.
///
/// Each instance keeps its own mods folder (instance isolation), so the service
/// only ever looks at one instance directory. The service is stateless: every
/// call re-reads the directory so the UI always reflects what is on disk.
/// Disabled mods are renamed to `<name>.jar.disabled`, which is the convention
/// used by most launchers and keeps the file available
/// for a later re-enable.
public final class Mods {
    /// Suffix appended to disabled mod files.
    public static final String DISABLED_SUFFIX = ".disabled";

    private static final String[] ACCENTS = {"a", "b", "c", "d", "e"};

    private final Path modsDir;

    /// Creates a service for one isolated instance.
    ///
    /// @param instanceDirectory isolated game directory of the instance
    public Mods(Path instanceDirectory) {
        this.modsDir = instanceDirectory.resolve("mods");
    }

    /// SHA-1 of a mod file, used for dependency lookups.
    ///
    /// @param entry mod descriptor
    /// @return lowercase hex SHA-1
    /// @throws IOException when the file cannot be read
    public String sha1(ModEntry entry) throws IOException {
        return Sha1.of(entry.path());
    }

    /// Paths of every enabled and disabled jar in the directory.
    ///
    /// @return mod file paths
    public List<Path> files() {
        List<Path> files = new ArrayList<>();
        if (!Files.isDirectory(modsDir)) {
            return files;
        }
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(modsDir, "*.jar*")) {
            for (Path file : stream) {
                if (Files.isRegularFile(file)) {
                    files.add(file);
                }
            }
        } catch (IOException exception) {
            System.err.println("[mods] 读取模组目录失败: " + exception.getMessage());
        }
        return files;
    }

    /// The directory that holds the mod files.
    ///
    /// @return absolute mods directory
    public Path modsDir() {
        return modsDir;
    }

    /// Lists every mod file, enabled or not, sorted by display name.
    ///
    /// @return mod descriptors; empty when the directory does not exist
    public List<ModEntry> list() {
        List<ModEntry> entries = new ArrayList<>();
        if (!Files.isDirectory(modsDir)) {
            return entries;
        }
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(modsDir, "*.jar*")) {
            for (Path file : stream) {
                if (!Files.isRegularFile(file)) {
                    continue;
                }
                String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
                boolean disabled = name.endsWith(DISABLED_SUFFIX);
                if (!name.endsWith(".jar") && !disabled) {
                    continue;
                }
                entries.add(describe(file, disabled));
            }
        } catch (IOException exception) {
            System.err.println("[mods] 读取模组目录失败: " + exception.getMessage());
        }
        entries.sort(Comparator.comparing(entry -> entry.displayName().toLowerCase(Locale.ROOT)));
        return entries;
    }

    /// Downloads a mod file into the mods directory.
    ///
    /// @param fileName preferred file name
    /// @param url      direct download URL
    /// @return written file
    /// @throws IOException          when the download fails
    /// @throws InterruptedException when the worker is interrupted
    public Path install(String fileName, String url) throws IOException, InterruptedException {
        Files.createDirectories(modsDir);
        String safeName = sanitize(fileName == null || fileName.isBlank() ? "mod.jar" : fileName);
        Path target = unique(modsDir.resolve(safeName));
        Http.download(url, target);
        return target;
    }

    /// Copies a local jar into the mods directory.
    ///
    /// @param source jar picked by the user
    /// @return written file
    /// @throws IOException when the copy fails
    public Path importFile(Path source) throws IOException {
        Files.createDirectories(modsDir);
        Path target = unique(modsDir.resolve(sanitize(source.getFileName().toString())));
        Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
        return target;
    }

    /// Enables or disables a mod by renaming its file.
    ///
    /// @param entry   current descriptor
    /// @param enabled requested state
    /// @throws IOException when the rename fails
    public void setEnabled(ModEntry entry, boolean enabled) throws IOException {
        if (entry.enabled() == enabled) {
            return;
        }
        Path current = entry.path();
        String name = entry.fileName();
        Path target;
        if (enabled) {
            String plain = name.endsWith(DISABLED_SUFFIX)
                    ? name.substring(0, name.length() - DISABLED_SUFFIX.length())
                    : name;
            target = modsDir.resolve(plain);
        } else {
            target = modsDir.resolve(name + DISABLED_SUFFIX);
        }
        Files.move(current, unique(target));
    }

    /// Deletes a mod file from disk.
    ///
    /// @param entry descriptor to delete
    /// @throws IOException when the file cannot be removed
    public void delete(ModEntry entry) throws IOException {
        Files.deleteIfExists(entry.path());
    }

    /// Builds a descriptor and reads the mod metadata when possible.
    private ModEntry describe(Path file, boolean disabled) {
        String fileName = file.getFileName().toString();
        String plainName = disabled
                ? fileName.substring(0, fileName.length() - DISABLED_SUFFIX.length())
                : fileName;
        String[] metadata = readMetadata(file);
        String displayName = metadata == null || metadata[0].isBlank()
                ? stripExtension(plainName)
                : metadata[0];
        String version = metadata == null ? "" : metadata[1];
        String loader = metadata == null || metadata[2].isBlank() ? "未知" : metadata[2];
        long size = 0;
        try {
            size = Files.size(file);
        } catch (IOException ignored) {
            // Size is cosmetic only.
        }
        return new ModEntry(file, fileName, !disabled, size, displayName, version, loader,
                accentFor(plainName));
    }

    /// Reads `[name, version, loader]` from the supported metadata files.
    private static String[] readMetadata(Path jar) {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            JsonObject fabric = jsonEntry(zip, "fabric.mod.json");
            if (fabric != null) {
                return new String[]{string(fabric, "name"), string(fabric, "version"), "Fabric"};
            }
            JsonObject quilt = jsonEntry(zip, "quilt.mod.json");
            if (quilt != null) {
                JsonObject loader = quilt.has("quilt_loader") && quilt.get("quilt_loader").isJsonObject()
                        ? quilt.getAsJsonObject("quilt_loader")
                        : quilt;
                return new String[]{string(loader, "id"), string(loader, "version"), "Quilt"};
            }
            if (zip.getEntry("META-INF/neoforge.mods.toml") != null) {
                return tomlEntry(zip, "META-INF/neoforge.mods.toml", "NeoForge");
            }
            if (zip.getEntry("META-INF/mods.toml") != null) {
                return tomlEntry(zip, "META-INF/mods.toml", "Forge");
            }
        } catch (IOException | RuntimeException ignored) {
            // Malformed or non-mod jars fall back to the file name.
        }
        return null;
    }

    /// Parses a `mods.toml` entry looking for display name and version.
    private static String[] tomlEntry(ZipFile zip, String entryName, String loader) throws IOException {
        ZipEntry entry = zip.getEntry(entryName);
        if (entry == null) {
            return null;
        }
        String text;
        try (InputStream input = zip.getInputStream(entry)) {
            text = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
        String displayName = "";
        String version = "";
        String modId = "";
        for (String line : text.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }
            if (displayName.isEmpty() && trimmed.startsWith("displayName")) {
                displayName = tomlValue(trimmed);
            } else if (version.isEmpty() && trimmed.startsWith("version")) {
                version = tomlValue(trimmed);
            } else if (modId.isEmpty() && trimmed.startsWith("modId")) {
                modId = tomlValue(trimmed);
            }
        }
        if (displayName.isEmpty()) {
            displayName = modId;
        }
        return new String[]{displayName, version, loader};
    }

    /// Extracts the quoted value of a TOML assignment.
    private static String tomlValue(String line) {
        int start = line.indexOf('"');
        int end = line.lastIndexOf('"');
        if (start >= 0 && end > start) {
            return line.substring(start + 1, end);
        }
        int equals = line.indexOf('=');
        return equals >= 0 ? line.substring(equals + 1).trim() : "";
    }

    /// Reads a JSON entry, returning `null` when missing or invalid.
    private static JsonObject jsonEntry(ZipFile zip, String entryName) {
        ZipEntry entry = zip.getEntry(entryName);
        if (entry == null) {
            return null;
        }
        try (InputStream input = zip.getInputStream(entry)) {
            String text = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            return JsonParser.parseString(text).getAsJsonObject();
        } catch (IOException | RuntimeException ignored) {
            return null;
        }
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

    /// Removes a trailing `.jar` for the fallback display name.
    private static String stripExtension(String fileName) {
        String lower = fileName.toLowerCase(Locale.ROOT);
        return lower.endsWith(".jar") ? fileName.substring(0, fileName.length() - 4) : fileName;
    }

    /// Chooses a display accent from the file name.
    private static String accentFor(String fileName) {
        return ACCENTS[Math.floorMod(fileName.hashCode(), ACCENTS.length)];
    }

    /// Replaces characters that are invalid in Windows file names.
    private static String sanitize(String name) {
        String cleaned = name.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
        return cleaned.isEmpty() ? "mod.jar" : cleaned;
    }

    /// Appends a numeric suffix when the target already exists.
    private static Path unique(Path target) {
        if (!Files.exists(target)) {
            return target;
        }
        String name = target.getFileName().toString();
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String extension = dot > 0 ? name.substring(dot) : "";
        for (int index = 2; index < 1000; index++) {
            Path candidate = target.resolveSibling(base + " (" + index + ")" + extension);
            if (!Files.exists(candidate)) {
                return candidate;
            }
        }
        return target;
    }
}
