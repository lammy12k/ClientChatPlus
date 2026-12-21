package com.kyfstore.ClientChatPlus.chat;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.kyfstore.ClientChatPlus.config.ChatConfig;
import net.minecraft.client.Minecraft;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MediaUploadAndGifService {
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private static final String BROWSER_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

    private static final Pattern TENOR_GIF_PATTERN = Pattern.compile(
            "https?://media[0-9]*\\.tenor\\.com/[^\"'\\s<>\\\\]+\\.gif",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern KLIPY_GIF_PATTERN = Pattern.compile(
            "https?://(?:static|media)[0-9]*\\.klipy\\.com/[^\"'\\s<>\\\\]+\\.gif",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern KLIPY_SLUG_PATTERN = Pattern.compile(
            "/gifs/([a-z0-9-]+)",
            Pattern.CASE_INSENSITIVE
    );

    private static boolean tinyfdExtracted = false;

    public enum GifProvider {
        TENOR,
        KLIPY
    }

    private static final java.util.concurrent.atomic.AtomicLong SEARCH_GEN = new java.util.concurrent.atomic.AtomicLong(0);

    public record GifSearchResult(String title, String previewUrl, String fullUrl) {
    }

    public static void pickAndUploadFile(Consumer<String> onSuccess, Consumer<String> onError, Runnable onStartUpload) {
        Thread.startVirtualThread(() -> {
            PointerBuffer filters = MemoryUtil.memAllocPointer(1);
            try {
                filters.put(MemoryUtil.memUTF8("*.*"));
                filters.flip();

                ensureTinyfdLoaded();
                String selected = TinyFileDialogs.tinyfd_openFileDialog(
                        "Select File to Upload",
                        System.getProperty("user.home") + java.io.File.separator,
                        filters,
                        "All Files (*.*)",
                        false
                );

                if (selected == null || selected.isBlank()) {
                    return;
                }

                Path file = Path.of(selected);
                if (!Files.isRegularFile(file)) {
                    Minecraft.getInstance().execute(() -> onError.accept("Invalid file selected."));
                    return;
                }

                long size = Files.size(file);
                if (size > 200L * 1024L * 1024L) {
                    Minecraft.getInstance().execute(() -> onError.accept("File exceeds 200 MB limit."));
                    return;
                }

                Minecraft.getInstance().execute(onStartUpload);

                String url = uploadToCatboxOrLitterbox(file);
                if (url != null && url.trim().startsWith("http")) {
                    String cleanUrl = url.trim();
                    Minecraft.getInstance().execute(() -> onSuccess.accept(cleanUrl));
                } else {
                    String snippet = url == null ? "No response" : url.replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").trim();
                    if (snippet.length() > 80) snippet = snippet.substring(0, 77) + "...";
                    String finalErr = snippet;
                    Minecraft.getInstance().execute(() -> onError.accept("Upload failed: " + finalErr));
                }
            } catch (Exception e) {
                Minecraft.getInstance().execute(() -> onError.accept("Upload error: " + e.getMessage()));
            } finally {
                MemoryUtil.memFree(filters);
            }
        });
    }

    public static synchronized void ensureTinyfdLoaded() {
        if (tinyfdExtracted) return;
        tinyfdExtracted = true;
        try {
            String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
            String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
            boolean isArm = arch.contains("aarch64") || arch.contains("arm64");
            String archDir = isArm ? "arm64" : "x64";

            String resourcePath;
            String fileName;
            if (os.contains("win")) {
                fileName = "lwjgl_tinyfd.dll";
                resourcePath = "/windows/" + archDir + "/org/lwjgl/tinyfd/" + fileName;
            } else if (os.contains("mac") || os.contains("darwin")) {
                fileName = "liblwjgl_tinyfd.dylib";
                resourcePath = "/macos/" + archDir + "/org/lwjgl/tinyfd/" + fileName;
            } else {
                fileName = "liblwjgl_tinyfd.so";
                resourcePath = "/linux/" + archDir + "/org/lwjgl/tinyfd/" + fileName;
            }

            try (java.io.InputStream in = MediaUploadAndGifService.class.getResourceAsStream(resourcePath)) {
                if (in == null) return;
                Path outDir = Path.of(System.getProperty("java.io.tmpdir"), "clientchatplus-natives");
                Files.createDirectories(outDir);
                Path outFile = outDir.resolve(fileName);
                if (!Files.exists(outFile)) {
                    Files.copy(in, outFile);
                }
                String dirStr = outDir.toAbsolutePath().toString();
                String existing = org.lwjgl.system.Configuration.LIBRARY_PATH.get();
                if (existing == null || existing.isEmpty()) {
                    org.lwjgl.system.Configuration.LIBRARY_PATH.set(dirStr);
                } else if (!existing.contains(dirStr)) {
                    org.lwjgl.system.Configuration.LIBRARY_PATH.set(existing + java.io.File.pathSeparator + dirStr);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static String uploadToCatboxOrLitterbox(Path file) throws Exception {
        ChatConfig.UploadHost host = ChatConfig.get().uploadHost;
        boolean litterbox = host == ChatConfig.UploadHost.LITTERBOX_24H;
        String endpoint = litterbox
                ? "https://litterbox.catbox.moe/resources/internals/api.php"
                : "https://catbox.moe/user/api.php";

        String boundary = "----WebKitFormBoundary" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        byte[] fileBytes = Files.readAllBytes(file);
        String fileName = file.getFileName().toString().replace("\"", "_");

        ByteArrayOutputStream body = new ByteArrayOutputStream();
        writeFormField(body, boundary, "reqtype", "fileupload");
        if (litterbox) {
            writeFormField(body, boundary, "time", "24h");
        } else {
            writeFormField(body, boundary, "userhash", "");
        }

        String fileHeader = "--" + boundary + "\r\n" +
                "Content-Disposition: form-data; name=\"fileToUpload\"; filename=\"" + fileName + "\"\r\n" +
                "Content-Type: application/octet-stream\r\n\r\n";
        body.write(fileHeader.getBytes(StandardCharsets.UTF_8));
        body.write(fileBytes);
        body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));

        HttpRequest req = HttpRequest.newBuilder(URI.create(endpoint))
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .header("User-Agent", BROWSER_UA)
                .header("Accept", "*/*")
                .timeout(Duration.ofSeconds(60))
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()))
                .build();

        HttpResponse<String> resp = HTTP.send(
                req,
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)
        );

        String responseBody = resp.body() == null ? "" : resp.body().trim();

        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            throw new IllegalStateException("HTTP " + resp.statusCode() +
                    (responseBody.isEmpty() ? "" : ": " + responseBody));
        }

        if (responseBody.isEmpty()) {
            throw new IllegalStateException("Catbox returned an empty response.");
        }

        return responseBody;
    }

    private static void writeFormField(ByteArrayOutputStream out, String boundary, String name, String value) throws Exception {
        String part = "--" + boundary + "\r\n" +
                "Content-Disposition: form-data; name=\"" + name + "\"\r\n\r\n" +
                value + "\r\n";
        out.write(part.getBytes(StandardCharsets.UTF_8));
    }

    public static void searchGifs(GifProvider provider, String query, Consumer<List<GifSearchResult>> onResults) {
        long gen = SEARCH_GEN.incrementAndGet();
        Thread.startVirtualThread(() -> {
            try {
                if (query != null && !query.isBlank()) {
                    Thread.sleep(350);
                }
                if (SEARCH_GEN.get() != gen) return;
            } catch (InterruptedException ignored) {
                return;
            }
            List<GifSearchResult> results = new ArrayList<>();
            try {
                if (provider == GifProvider.TENOR) {
                    results = fetchTenorGifs(query);
                } else {
                    results = fetchKlipyGifs(query);
                }
            } catch (Exception e) {
                System.out.println("[ClientChatPlus] WARN: GIF search error (" + provider + "): " + e);
            }
            if (SEARCH_GEN.get() != gen) return;
            List<GifSearchResult> finalResults = results;
            Minecraft.getInstance().execute(() -> onResults.accept(finalResults));
        });
    }

    private static List<GifSearchResult> fetchTenorGifs(String query) throws Exception {
        String key = ChatConfig.get().tenorApiKey;
        if (key != null && !key.isBlank() && !key.equals("LIVDSRZULELA")) {
            String q = URLEncoder.encode(query == null || query.isBlank() ? "trending" : query.trim(), StandardCharsets.UTF_8);
            String apiUrl = (query == null || query.isBlank())
                    ? "https://googleapis.com" + URLEncoder.encode(key, StandardCharsets.UTF_8) + "&limit=9&media_filter=gif,tinygif"
                    : "https://googleapis.com" + q + "&key=" + URLEncoder.encode(key, StandardCharsets.UTF_8) + "&limit=9&media_filter=gif,tinygif";
            HttpRequest apiReq = HttpRequest.newBuilder(URI.create(apiUrl))
                    .GET()
                    .header("User-Agent", BROWSER_UA)
                    .timeout(Duration.ofSeconds(8))
                    .build();
            HttpResponse<String> apiResp = HTTP.send(apiReq, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (apiResp.statusCode() >= 200 && apiResp.statusCode() < 300) {
                JsonObject root = JsonParser.parseString(apiResp.body()).getAsJsonObject();
                JsonArray arr = root.getAsJsonArray("results");
                if (arr != null && !arr.isEmpty()) {
                    List<GifSearchResult> out = new ArrayList<>();
                    for (JsonElement el : arr) {
                        JsonObject item = el.getAsJsonObject();
                        JsonObject formats = item.getAsJsonObject("media_formats");
                        if (formats != null && formats.has("gif")) {
                            String fullUrl = formats.getAsJsonObject("gif").get("url").getAsString();
                            String tinyUrl = formats.has("tinygif") ? formats.getAsJsonObject("tinygif").get("url").getAsString() : fullUrl;
                            out.add(new GifSearchResult("Tenor GIF", tinyUrl, fullUrl));
                        }
                    }
                    if (!out.isEmpty()) return out;
                }
            }
        }

        String pageUrl;
        if (query == null || query.isBlank()) {
            pageUrl = "https://tenor.com";
        } else {
            String slug = query.trim()
                    .toLowerCase(Locale.ROOT)
                    .replaceAll("[^a-z0-9]+", "-")
                    .replaceAll("^-|-$", "");
            pageUrl = slug.isEmpty()
                    ? "https://tenor.com"
                    : "https://tenor.com/search/" + slug + "-gifs";
        }

        HttpRequest req = HttpRequest.newBuilder(URI.create(pageUrl))
                .GET()
                .header("User-Agent", BROWSER_UA)
                .header("Accept", "text/html,application/xhtml+xml")
                .timeout(Duration.ofSeconds(8))
                .build();
        HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) return List.of();
        Set<String> uniqueUrls = new LinkedHashSet<>();
        Matcher m = TENOR_GIF_PATTERN.matcher(resp.body());
        while (m.find()) {
            String u = m.group().replace("\\u002F", "/").replace("\\/", "/");
            if (!u.contains("favicon") && !u.contains("logo")) {
                uniqueUrls.add(u);
                if (uniqueUrls.size() >= 9) break;
            }
        }
        List<GifSearchResult> results = new ArrayList<>();
        for (String u : uniqueUrls) {
            results.add(new GifSearchResult("Tenor GIF", u, u));
        }
        return results;
    }

    private static List<GifSearchResult> fetchKlipyGifs(String query) throws Exception {
        String apiKey = ChatConfig.get().klipyApiKey;

        if (apiKey == null || apiKey.isBlank()) {
            return List.of();
        }

        String searchQuery = (query == null || query.isBlank())
                ? "trending"
                : query.trim();

        String q = URLEncoder.encode(searchQuery, StandardCharsets.UTF_8);

        String endpoint = "https://klipy.com/api/proxy/"
                + apiKey
                + "/gifs/search?q=" + q
                + "&locale=en-US"
                + "&page=1"
                + "&per_page=36";

        HttpRequest request = HttpRequest.newBuilder(URI.create(endpoint))
                .GET()
                .header("User-Agent", BROWSER_UA)
                .header("Accept", "application/json")
                .header("Referer", "https://klipy.com/")
                .timeout(Duration.ofSeconds(15))
                .build();

        HttpResponse<String> response = HTTP.send(
                request,
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)
        );

        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            return List.of();
        }

        return parseKlipyUrlsFromText(response.body());
    }

    private static List<GifSearchResult> parseKlipyUrlsFromText(String json) {
        List<GifSearchResult> results = new ArrayList<>();

        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();

            if (!root.has("data") || !root.get("data").isJsonObject()) {
                return results;
            }

            JsonObject dataObject = root.getAsJsonObject("data");

            if (!dataObject.has("data") || !dataObject.get("data").isJsonArray()) {
                return results;
            }

            JsonArray data = dataObject.getAsJsonArray("data");

            for (JsonElement element : data) {
                if (!element.isJsonObject()) {
                    continue;
                }

                JsonObject item = element.getAsJsonObject();

                if (!item.has("file") || !item.get("file").isJsonObject()) {
                    continue;
                }

                JsonObject file = item.getAsJsonObject("file");

                String fullUrl = null;
                String previewUrl = null;

                for (String size : List.of("md", "hd", "sm", "xs")) {
                    if (!file.has(size) || !file.get(size).isJsonObject()) {
                        continue;
                    }

                    JsonObject sizeObject = file.getAsJsonObject(size);

                    if (!sizeObject.has("gif") || !sizeObject.get("gif").isJsonObject()) {
                        continue;
                    }

                    JsonObject gif = sizeObject.getAsJsonObject("gif");

                    if (!gif.has("url")) {
                        continue;
                    }

                    String url = gif.get("url").getAsString();

                    if (size.equals("sm") || size.equals("xs")) {
                        if (previewUrl == null) {
                            previewUrl = url;
                        }
                    } else if (fullUrl == null) {
                        fullUrl = url;
                    }
                }

                if (fullUrl == null) {
                    fullUrl = previewUrl;
                }

                if (fullUrl == null) {
                    continue;
                }

                if (previewUrl == null) {
                    previewUrl = fullUrl;
                }

                String title = item.has("title") && !item.get("title").isJsonNull()
                        ? item.get("title").getAsString()
                        : "Klipy GIF";

                results.add(new GifSearchResult(
                        title,
                        previewUrl,
                        fullUrl
                ));
            }
        } catch (Exception ignored) {
            return List.of();
        }

        return results;
    }
}