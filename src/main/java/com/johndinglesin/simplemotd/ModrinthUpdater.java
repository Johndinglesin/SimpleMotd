package com.johndinglesin.simplemotd;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ModrinthUpdater {
    private static final String PROJECT_SLUG = "simplemotd-johndinglesin";
    private static final long MAX_DOWNLOAD_BYTES = 128L * 1024 * 1024;
    private final JavaPlugin plugin;
    private final ExecutorService executor;
    private final HttpClient client;
    private final String platform;
    private final String gameVersion;

    public ModrinthUpdater(JavaPlugin plugin) {
        this.plugin = plugin;
        this.executor = Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, "SimpleMotd-Updater");
            thread.setDaemon(true);
            return thread;
        });
        this.client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
        this.platform = Bukkit.getName().toLowerCase(Locale.ROOT).contains("purpur") ? "purpur" : "paper";
        this.gameVersion = Bukkit.getMinecraftVersion();
    }

    public void checkAsync() {
        executor.execute(this::check);
    }

    public void stop() {
        executor.shutdownNow();
    }

    private void check() {
        try {
            List<Release> releases = fetchReleases();
            Release latest = releases.stream()
                .filter(release -> compareVersions(release.version(), plugin.getPluginMeta().getVersion()) > 0)
                .max((first, second) -> compareVersions(first.version(), second.version()))
                .orElse(null);
            if (latest == null) {
                plugin.getLogger().info("No newer Modrinth release is available for " + platform + " " + gameVersion + ".");
                return;
            }
            stage(latest);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        } catch (Exception exception) {
            plugin.getLogger().warning("Modrinth update check failed: " + exception.getMessage());
        }
    }

    private List<Release> fetchReleases() throws IOException, InterruptedException {
        List<String> loaders = platform.equals("purpur") ? List.of("purpur", "paper") : List.of("paper");
        String loaderFilter = URLEncoder.encode(JsonParser.parseString(toJson(loaders)).toString(), StandardCharsets.UTF_8);
        String gameFilter = URLEncoder.encode(JsonParser.parseString(toJson(List.of(gameVersion))).toString(), StandardCharsets.UTF_8);
        URI uri = URI.create("https://api.modrinth.com/v2/project/" + PROJECT_SLUG + "/version?loaders=" + loaderFilter + "&game_versions=" + gameFilter + "&include_changelog=false");
        HttpRequest request = HttpRequest.newBuilder(uri)
            .timeout(Duration.ofSeconds(25))
            .header("Accept", "application/json")
            .header("User-Agent", "JohnDinglesin/SimpleMotd/0.1.3-beta")
            .GET()
            .build();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() != 200) throw new IOException("Modrinth returned HTTP " + response.statusCode() + " for " + PROJECT_SLUG);
        JsonArray versions = JsonParser.parseString(response.body()).getAsJsonArray();
        List<Release> result = new ArrayList<>();
        for (JsonElement element : versions) {
            if (!element.isJsonObject()) continue;
            JsonObject version = element.getAsJsonObject();
            if (!version.has("version_type") || !version.get("version_type").getAsString().equals("release")) continue;
            if (!contains(version.getAsJsonArray("game_versions"), gameVersion)) continue;
            if (!containsAny(version.getAsJsonArray("loaders"), loaders)) continue;
            Release release = releaseFrom(version);
            if (release != null) result.add(release);
        }
        return result;
    }

    private Release releaseFrom(JsonObject version) {
        if (!version.has("files") || !version.get("files").isJsonArray()) return null;
        JsonArray files = version.getAsJsonArray("files");
        JsonObject selected = null;
        for (JsonElement element : files) {
            if (!element.isJsonObject()) continue;
            JsonObject file = element.getAsJsonObject();
            String filename = string(file, "filename");
            if (!filename.toLowerCase(Locale.ROOT).endsWith(".jar")) continue;
            if (selected == null || (file.has("primary") && file.get("primary").getAsBoolean())) selected = file;
            if (file.has("primary") && file.get("primary").getAsBoolean()) break;
        }
        if (selected == null || !selected.has("hashes") || !selected.get("hashes").isJsonObject()) return null;
        JsonObject hashes = selected.getAsJsonObject("hashes");
        String sha512 = string(hashes, "sha512");
        String url = string(selected, "url");
        if (sha512.length() != 128 || !sha512.matches("(?i)[0-9a-f]{128}")) return null;
        URI download;
        try { download = URI.create(url); }
        catch (IllegalArgumentException exception) { return null; }
        if (!"https".equalsIgnoreCase(download.getScheme()) || !"cdn.modrinth.com".equalsIgnoreCase(download.getHost())) return null;
        String versionNumber = string(version, "version_number");
        if (versionNumber.isBlank()) return null;
        return new Release(versionNumber, download, sha512.toLowerCase(Locale.ROOT));
    }

    private void stage(Release release) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(release.url())
            .timeout(Duration.ofMinutes(3))
            .header("User-Agent", "JohnDinglesin/SimpleMotd/0.1.3-beta")
            .GET()
            .build();
        HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        if (response.statusCode() != 200) {
            response.body().close();
            throw new IOException("Modrinth download returned HTTP " + response.statusCode());
        }
        Path temporary = Files.createTempFile(plugin.getDataFolder().toPath(), "simplemotd-update-", ".part");
        boolean staged = false;
        try {
            byte[] actualHash;
            try (InputStream input = response.body(); OutputStream output = Files.newOutputStream(temporary)) {
                MessageDigest digest = sha512Digest();
                byte[] buffer = new byte[16384];
                long total = 0;
                int count;
                while ((count = input.read(buffer)) != -1) {
                    total += count;
                    if (total > MAX_DOWNLOAD_BYTES) throw new IOException("The update is larger than the 128 MB download limit");
                    digest.update(buffer, 0, count);
                    output.write(buffer, 0, count);
                }
                actualHash = digest.digest();
            }
            byte[] expected = HexFormat.of().parseHex(release.sha512());
            if (!MessageDigest.isEqual(actualHash, expected)) throw new IOException("The downloaded JAR did not match its SHA-512 hash");
            Path updateDirectory = plugin.getDataFolder().getParentFile().toPath().resolve("update");
            Files.createDirectories(updateDirectory);
            Path destination = updateDirectory.resolve(installedJarName());
            try { Files.move(temporary, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException exception) { Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING); }
            staged = true;
            plugin.getLogger().info("Verified SimpleMotd " + release.version() + " and placed it in plugins/update/" + destination.getFileName() + ". It will be applied on the next server restart.");
        } finally {
            if (!staged) Files.deleteIfExists(temporary);
        }
    }

    private String installedJarName() {
        try {
            File source = new File(plugin.getClass().getProtectionDomain().getCodeSource().getLocation().toURI());
            if (source.isFile() && source.getName().toLowerCase(Locale.ROOT).endsWith(".jar")) return source.getName();
        } catch (Exception ignored) { }
        return plugin.getName() + ".jar";
    }

    private boolean contains(JsonArray values, String expected) {
        if (values == null) return false;
        for (JsonElement value : values) if (value.isJsonPrimitive() && value.getAsString().equals(expected)) return true;
        return false;
    }

    private boolean containsAny(JsonArray values, List<String> expected) {
        if (values == null) return false;
        for (String value : expected) if (contains(values, value)) return true;
        return false;
    }

    private String string(JsonObject object, String key) {
        return object.has(key) && object.get(key).isJsonPrimitive() ? object.get(key).getAsString() : "";
    }

    private String toJson(Object value) {
        return new com.google.gson.Gson().toJson(value);
    }

    private MessageDigest sha512Digest() {
        try { return MessageDigest.getInstance("SHA-512"); }
        catch (Exception exception) { throw new IllegalStateException(exception); }
    }

    private int compareVersions(String first, String second) {
        Version left = Version.parse(first);
        Version right = Version.parse(second);
        if (left == null || right == null) return 0;
        int length = Math.max(left.parts().size(), right.parts().size());
        for (int i = 0; i < length; i++) {
            long a = i < left.parts().size() ? left.parts().get(i) : 0;
            long b = i < right.parts().size() ? right.parts().get(i) : 0;
            if (a != b) return Long.compare(a, b);
        }
        if (left.preRelease().isEmpty() != right.preRelease().isEmpty()) return left.preRelease().isEmpty() ? 1 : -1;
        return left.preRelease().compareToIgnoreCase(right.preRelease());
    }

    private record Release(String version, URI url, String sha512) { }
    private record Version(List<Long> parts, String preRelease) {
        private static Version parse(String input) {
            if (input == null) return null;
            String value = input.trim().replaceFirst("^[vV]", "").split("\\+", 2)[0];
            String[] parts = value.split("-", 2);
            if (!parts[0].matches("\\d+(?:\\.\\d+)*")) return null;
            List<Long> numbers = new ArrayList<>();
            try { for (String part : parts[0].split("\\.")) numbers.add(Long.parseLong(part)); }
            catch (NumberFormatException exception) { return null; }
            return new Version(numbers, parts.length > 1 ? parts[1] : "");
        }
    }
}
