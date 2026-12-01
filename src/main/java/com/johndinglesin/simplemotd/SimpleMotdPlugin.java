package com.johndinglesin.simplemotd;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bstats.bukkit.Metrics;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.server.ServerListPingEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.CachedServerIcon;

import java.awt.Color;
import java.io.File;
import java.security.SecureRandom;
import java.util.Map;
import java.util.Base64;
import java.util.concurrent.ConcurrentHashMap;

public final class SimpleMotdPlugin extends JavaPlugin implements Listener {
    private SettingsStore settings;
    private WebEditor editor;
    private ModrinthUpdater updater;
    private final Map<String, CachedServerIcon> iconCache = new ConcurrentHashMap<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        boolean configChanged = false;
        if (!getConfig().contains("updater.enabled")) {
            getConfig().set("updater.enabled", true);
            configChanged = true;
        }
        if (!getConfig().contains("metrics.enabled")) {
            getConfig().set("metrics.enabled", true);
            configChanged = true;
        }
        if (configChanged) saveConfig();
        settings = new SettingsStore(new File(getDataFolder(), "config.yml"), getConfig());
        if (getConfig().getBoolean("metrics.enabled", true)) new Metrics(this, 35718);
        for (MotdProfile profile : settings.get().motds()) {
            if (!profile.icon().isBlank()) {
                File iconFile = new File(getDataFolder(), "icons/" + profile.id() + ".png");
                File previousIcon = new File(getDataFolder(), "icons/server-icon.png");
                if (!iconFile.isFile() && profile.icon().equals("icons/server-icon.png") && previousIcon.isFile()) {
                    try { java.nio.file.Files.copy(previousIcon.toPath(), iconFile.toPath()); }
                    catch (java.io.IOException exception) { getLogger().warning("Could not migrate the previous server icon: " + exception.getMessage()); }
                }
                reloadProfileIcon(profile.id(), iconFile);
            }
        }
        getServer().getPluginManager().registerEvents(this, this);
        startRotation();
        String host = getConfig().getString("web.host", "127.0.0.1");
        int port = getConfig().getInt("web.port", 8765);
        String password = getConfig().getString("web.password", "");
        if (password.isBlank()) {
            byte[] secret = new byte[24];
            new SecureRandom().nextBytes(secret);
            password = Base64.getUrlEncoder().withoutPadding().encodeToString(secret);
            getConfig().set("web.password", password);
            saveConfig();
        }
        try {
            editor = new WebEditor(this, settings, new File(getDataFolder(), "icons"), password);
            editor.start(host, port);
            getLogger().info("MOTD editor available at http://" + host + ":" + port);
        } catch (Exception exception) {
            getLogger().severe("Could not start the web editor: " + exception.getMessage());
        }
        if (getConfig().getBoolean("updater.enabled", true)) {
            updater = new ModrinthUpdater(this);
            updater.checkAsync();
        }
    }

    @Override
    public void onDisable() {
        if (editor != null) editor.stop();
        if (updater != null) updater.stop();
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onServerPing(ServerListPingEvent event) {
        MotdSettings current = settings.get();
        MotdProfile profile = current.selected(current.rotation(), current.active());
        event.motd(render(profile));
        CachedServerIcon icon = iconCache.get(profile.id());
        if (icon != null) {
            try { event.setServerIcon(icon); }
            catch (UnsupportedOperationException ignored) { }
        }
    }

    public void reloadProfileIcon(String profileId, File file) {
        if (file == null || !file.isFile()) {
            iconCache.remove(profileId);
            return;
        }
        try { iconCache.put(profileId, getServer().loadServerIcon(file)); }
        catch (Exception exception) { getLogger().warning("Could not load the icon for " + profileId + ": " + exception.getMessage()); }
    }

    @SuppressWarnings("null")
    private Component render(MotdProfile profile) {
        Component result = Component.empty();
        for (int i = 0; i < profile.lines().size(); i++) {
            if (i > 0) result = result.append(Component.text("\n"));
            result = result.append(renderLine(profile.lines().get(i), profile.colors().get(i), profile.gradients().get(i), profile.gradientStarts().get(i), profile.gradientEnds().get(i)));
        }
        return result;
    }

    @SuppressWarnings("null")
    private Component renderLine(String text, String solidColor, boolean gradient, String gradientStart, String gradientEnd) {
        if (!gradient || text.isEmpty()) return Component.text(text).color(TextColor.color(Color.decode(solidColor).getRGB() & 0xFFFFFF));
        int[] points = text.codePoints().toArray();
        Color start = Color.decode(gradientStart);
        Color end = Color.decode(gradientEnd);
        Component result = Component.empty();
        for (int i = 0; i < points.length; i++) {
            float position = points.length < 2 ? 0 : (float) i / (points.length - 1);
            int red = Math.round(start.getRed() + (end.getRed() - start.getRed()) * position);
            int green = Math.round(start.getGreen() + (end.getGreen() - start.getGreen()) * position);
            int blue = Math.round(start.getBlue() + (end.getBlue() - start.getBlue()) * position);
            TextColor color = TextColor.color((red << 16) | (green << 8) | blue);
            result = result.append(Component.text(new String(Character.toChars(points[i]))).color(color));
        }
        return result;
    }

    private void startRotation() {
        long interval = Math.max(5, settings.intervalSeconds()) * 20L;
        getServer().getScheduler().runTaskTimer(this, () -> {
            MotdSettings current = settings.get();
            if (!current.rotation() || current.motds().size() < 2) return;
            int next = (current.active() + 1) % current.motds().size();
            try { settings.update(new MotdSettings(true, next, current.motds(), current.icon())); }
            catch (Exception exception) { getLogger().warning("Could not save the active MOTD: " + exception.getMessage()); }
        }, interval, interval);
    }
}
