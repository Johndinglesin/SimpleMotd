package com.johndinglesin.simplemotd;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.bukkit.plugin.java.JavaPlugin;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executors;

public final class WebEditor {
    private static final Gson GSON = new Gson();
    private static final int MAX_BODY = 4 * 1024 * 1024;
    private final JavaPlugin plugin;
    private final SettingsStore store;
    private final File iconDirectory;
    private final byte[] passwordBytes;
    private HttpServer server;

    public WebEditor(JavaPlugin plugin, SettingsStore store, File iconDirectory, String password) {
        this.plugin = plugin;
        this.store = store;
        this.iconDirectory = iconDirectory;
        passwordBytes = password.getBytes(StandardCharsets.UTF_8);
    }

    public void start(String host, int port) throws IOException {
        server = HttpServer.create(new InetSocketAddress(host, port), 16);
        server.createContext("/api/settings", this::settings);
        server.createContext("/api/icon", this::icon);
        server.createContext("/", this::staticFile);
        server.setExecutor(Executors.newFixedThreadPool(4, task -> {
            Thread thread = new Thread(task, "SimpleMotd-Web");
            thread.setDaemon(true);
            return thread;
        }));
        server.start();
    }

    public void stop() {
        if (server != null) server.stop(1);
    }

    @SuppressWarnings("null")
    private void settings(HttpExchange exchange) throws IOException {
        if (!authorized(exchange)) {
            unauthorized(exchange);
            return;
        }
        if (exchange.getRequestMethod().equals("GET")) {
            json(exchange, 200, store.get());
            return;
        }
        if (!exchange.getRequestMethod().equals("PUT")) {
            exchange.getResponseHeaders().set("Allow", "GET, PUT");
            reply(exchange, 405, "Method not allowed", "text/plain; charset=utf-8");
            return;
        }
        try {
            String body = new String(readLimited(exchange), StandardCharsets.UTF_8);
            MotdSettings settings = GSON.fromJson(body, MotdSettings.class);
            if (settings == null || settings.motds().isEmpty() || settings.motds().size() > 12) throw new IllegalArgumentException("Invalid MOTD settings");
            Set<String> ids = new HashSet<>();
            for (MotdProfile profile : settings.motds()) {
                UUID.fromString(profile.id());
                if (!ids.add(profile.id()) || profile.name().length() > 32 || profile.lines().stream().anyMatch(line -> line.length() > 128)) throw new IllegalArgumentException("Invalid profile data");
            }
            MotdSettings previous = store.get();
            store.update(settings);
            for (MotdProfile profile : previous.motds()) {
                if (!ids.contains(profile.id())) {
                    Files.deleteIfExists(new File(iconDirectory, profile.id() + ".png").toPath());
                    plugin.getServer().getScheduler().runTask(plugin, () -> ((SimpleMotdPlugin) plugin).reloadProfileIcon(profile.id(), null));
                }
            }
            reply(exchange, 204, "", "text/plain");
        } catch (JsonParseException | IllegalArgumentException exception) {
            reply(exchange, 400, "Invalid settings", "text/plain; charset=utf-8");
        } catch (IOException exception) {
            reply(exchange, 500, "Could not save settings", "text/plain; charset=utf-8");
        }
    }

    private void icon(HttpExchange exchange) throws IOException {
        if (!authorized(exchange)) {
            unauthorized(exchange);
            return;
        }
        String id;
        try { id = UUID.fromString(queryValue(exchange, "id")).toString(); }
        catch (Exception exception) {
            reply(exchange, 400, "Invalid profile", "text/plain; charset=utf-8");
            return;
        }
        MotdProfile profile = store.get().motds().stream().filter(item -> item.id().equals(id)).findFirst().orElse(null);
        if (profile == null) {
            reply(exchange, 404, "Profile not found", "text/plain; charset=utf-8");
            return;
        }
        File target = new File(iconDirectory, id + ".png");
        if (exchange.getRequestMethod().equals("GET")) {
            if (profile.icon().isBlank() || !target.isFile()) {
                reply(exchange, 404, "No icon", "text/plain; charset=utf-8");
                return;
            }
            reply(exchange, 200, Files.readAllBytes(target.toPath()), "image/png");
            return;
        }
        if (exchange.getRequestMethod().equals("DELETE")) {
            MotdSettings current = store.get();
            try { store.update(current.withProfileIcon(id, "")); }
            catch (IOException exception) {
                reply(exchange, 500, "Could not save settings", "text/plain; charset=utf-8");
                return;
            }
            Files.deleteIfExists(target.toPath());
            plugin.getServer().getScheduler().runTask(plugin, () -> ((SimpleMotdPlugin) plugin).reloadProfileIcon(id, null));
            reply(exchange, 204, "", "text/plain");
            return;
        }
        if (!exchange.getRequestMethod().equals("POST")) {
            exchange.getResponseHeaders().set("Allow", "GET, POST, DELETE");
            reply(exchange, 405, "Method not allowed", "text/plain; charset=utf-8");
            return;
        }
        try {
            String contentType = exchange.getRequestHeaders().getFirst("Content-Type");
            if (contentType == null || !contentType.startsWith("multipart/form-data; boundary=")) throw new IllegalArgumentException();
            String boundary = contentType.substring(contentType.indexOf("boundary=") + 9).replace("\"", "");
            byte[] body = readLimited(exchange);
            byte[] imageBytes = multipartFile(body, boundary);
            BufferedImage source;
            try (ImageInputStream stream = ImageIO.createImageInputStream(new java.io.ByteArrayInputStream(imageBytes))) {
                Iterator<ImageReader> readers = ImageIO.getImageReaders(stream);
                if (!readers.hasNext()) throw new IllegalArgumentException();
                ImageReader reader = readers.next();
                try {
                    reader.setInput(stream, true, true);
                    int width = reader.getWidth(0);
                    int height = reader.getHeight(0);
                    if (width < 1 || height < 1 || width > 4096 || height > 4096 || (long) width * height > 16_000_000) throw new IllegalArgumentException();
                    source = reader.read(0);
                } finally { reader.dispose(); }
            }
            if (source == null) throw new IllegalArgumentException();
            BufferedImage icon = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
            Graphics2D graphics = icon.createGraphics();
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.drawImage(source, 0, 0, 64, 64, null);
            graphics.dispose();
            Files.createDirectories(iconDirectory.toPath());
            ImageIO.write(icon, "png", target);
            store.update(store.get().withProfileIcon(id, "icons/" + id + ".png"));
            plugin.getServer().getScheduler().runTask(plugin, () -> ((SimpleMotdPlugin) plugin).reloadProfileIcon(id, target));
            json(exchange, 200, java.util.Map.of("icon", "icons/" + id + ".png"));
        } catch (IllegalArgumentException | IOException exception) {
            reply(exchange, 400, "Upload a valid image smaller than 4 MB", "text/plain; charset=utf-8");
        }
    }

    private String queryValue(HttpExchange exchange, String key) {
        String query = exchange.getRequestURI().getRawQuery();
        if (query == null) return "";
        for (String part : query.split("&")) {
            String[] pair = part.split("=", 2);
            if (pair.length == 2 && pair[0].equals(key)) return java.net.URLDecoder.decode(pair[1], StandardCharsets.UTF_8);
        }
        return "";
    }

    private boolean authorized(HttpExchange exchange) {
        String supplied = exchange.getRequestHeaders().getFirst("X-SimpleMotd-Password");
        if (supplied == null) supplied = "";
        return MessageDigest.isEqual(passwordBytes, supplied.getBytes(StandardCharsets.UTF_8));
    }

    private void unauthorized(HttpExchange exchange) throws IOException {
        reply(exchange, 401, "Password required or incorrect", "text/plain; charset=utf-8");
    }

    private byte[] multipartFile(byte[] body, String boundary) {
        String marker = "--" + boundary;
        String raw = new String(body, StandardCharsets.ISO_8859_1);
        int start = raw.indexOf("\r\n\r\n");
        int end = raw.indexOf("\r\n" + marker, start + 4);
        if (start < 0 || end < 0) throw new IllegalArgumentException();
        return raw.substring(start + 4, end).getBytes(StandardCharsets.ISO_8859_1);
    }

    private byte[] readLimited(HttpExchange exchange) throws IOException {
        try (var input = exchange.getRequestBody(); var output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int total = 0;
            int count;
            while ((count = input.read(buffer)) != -1) {
                total += count;
                if (total > MAX_BODY) throw new IllegalArgumentException("Request too large");
                output.write(buffer, 0, count);
            }
            return output.toByteArray();
        }
    }

    private void staticFile(HttpExchange exchange) throws IOException {
        if (!exchange.getRequestMethod().equals("GET")) {
            reply(exchange, 405, "Method not allowed", "text/plain; charset=utf-8");
            return;
        }
        String path = exchange.getRequestURI().getPath();
        String name = switch (path) {
            case "/", "/index.html" -> "index.html";
            case "/style.css" -> "style.css";
            case "/app.js" -> "app.js";
            default -> null;
        };
        if (name == null) {
            reply(exchange, 404, "Not found", "text/plain; charset=utf-8");
            return;
        }
        try (var input = plugin.getResource("web/" + name)) {
            if (input == null) throw new IOException("Missing web resource " + name);
            byte[] content = input.readAllBytes();
            String type = name.endsWith(".css") ? "text/css; charset=utf-8" : name.endsWith(".js") ? "text/javascript; charset=utf-8" : "text/html; charset=utf-8";
            reply(exchange, 200, content, type);
        }
    }

    private void json(HttpExchange exchange, int status, Object value) throws IOException {
        reply(exchange, status, GSON.toJson(value).getBytes(StandardCharsets.UTF_8), "application/json; charset=utf-8");
    }

    private void reply(HttpExchange exchange, int status, String body, String type) throws IOException {
        reply(exchange, status, body.getBytes(StandardCharsets.UTF_8), type);
    }

    private void reply(HttpExchange exchange, int status, byte[] body, String type) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", type);
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.getResponseHeaders().set("Content-Security-Policy", "default-src 'self'; style-src 'self' 'unsafe-inline'; script-src 'self'; img-src 'self' data: blob:");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        if (status == 204) exchange.sendResponseHeaders(status, -1);
        else {
            exchange.sendResponseHeaders(status, body.length);
            try (var output = exchange.getResponseBody()) { output.write(body); }
        }
        exchange.close();
    }
}
