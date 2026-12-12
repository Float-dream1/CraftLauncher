package com.craftlauncher.download;

import java.io.IOException;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Duration;

/// Minimal HTTP client shared by the download pipeline.
public final class Http {
    /// User agent sent with every request.
    private static final String USER_AGENT = "CraftLauncher/0.5 (+https://github.com/craftlauncher)";

    /// Shared client; HTTP/2 with redirects enabled.
    ///
    /// The system proxy selector is honoured so downloads also work behind a
    /// local proxy (Clash, v2ray, corporate proxies). `Launcher` enables
    /// `java.net.useSystemProxies` before this class is loaded.
    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(20))
            .proxy(ProxySelector.getDefault())
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private Http() {
    }

    /// Fetches a UTF-8 text document.
    ///
    /// @param url absolute URL
    /// @return response body
    /// @throws IOException when the request fails or returns a non-2xx status
    public static String getString(String url) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(45))
                .header("User-Agent", USER_AGENT)
                .GET()
                .build();
        HttpResponse<String> response = CLIENT.send(request,
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        requireSuccess(url, response.statusCode());
        return response.body();
    }

    /// Downloads a URL into a file, writing through a temporary `.part` file.
    ///
    /// `file:` URLs are copied locally, which lets loader installers feed
    /// already downloaded artifacts through the regular task pipeline.
    ///
    /// @param url absolute URL
    /// @param target destination file; parent directories are created automatically
    /// @throws IOException when the request fails or returns a non-2xx status
    public static void download(String url, Path target) throws IOException, InterruptedException {
        Path parent = target.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path temp = target.resolveSibling(target.getFileName() + ".part");
        Files.deleteIfExists(temp);
        if (url.startsWith("file:")) {
            Files.copy(Path.of(URI.create(url)), temp, StandardCopyOption.REPLACE_EXISTING);
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            return;
        }
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofMinutes(5))
                .header("User-Agent", USER_AGENT)
                .GET()
                .build();
        HttpResponse<Path> response = CLIENT.send(request, HttpResponse.BodyHandlers.ofFile(temp,
                StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING));
        if (response.statusCode() / 100 != 2) {
            Files.deleteIfExists(temp);
            throw new IOException("HTTP " + response.statusCode() + " for " + url);
        }
        Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
    }

    /// Throws when the status code is not a success code.
    private static void requireSuccess(String url, int statusCode) throws IOException {
        if (statusCode / 100 != 2) {
            throw new IOException("HTTP " + statusCode + " for " + url);
        }
    }
}
