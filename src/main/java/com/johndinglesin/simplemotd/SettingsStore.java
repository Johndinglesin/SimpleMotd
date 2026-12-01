package com.johndinglesin.simplemotd;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class SettingsStore {
    private final File file;
    private volatile MotdSettings settings;
    private final int intervalSeconds;

    public SettingsStore(File file, FileConfiguration config) {
        this.file = file;
        intervalSeconds = Math.max(5, config.getInt("rotation.interval-seconds", 60));
        String oldIcon = config.getString("icon");
        if (oldIcon == null) oldIcon = "";
        List<MotdProfile> profiles = new ArrayList<>();
        Object rawProfiles = config.get("motds");
        List<?> entries = rawProfiles instanceof List<?> list ? list : List.of();
        for (Object entry : entries) {
            switch (entry) {
                case ConfigurationSection section -> profiles.add(readProfile(section.getValues(false)));
                case Map<?, ?> map -> {
                    Map<String, Object> values = new LinkedHashMap<>();
                    map.forEach((key, value) -> values.put(String.valueOf(key), value));
                    profiles.add(readProfile(values));
                }
                default -> { }
            }
        }
        if (!oldIcon.isBlank() && !profiles.isEmpty() && profiles.get(0).icon().isBlank()) profiles.set(0, profiles.get(0).withIcon(oldIcon));
        settings = new MotdSettings(config.getBoolean("rotation.enabled"), config.getInt("active"), profiles, oldIcon);
    }

    private MotdProfile readProfile(Map<String, Object> values) {
        Object rawLines = values.get("lines");
        List<String> lines = rawLines instanceof List<?> list ? list.stream().map(value -> String.valueOf(value).replaceAll("(?i)&[0-9A-FK-OR]", "")).toList() : List.of("", "");
        String oldColor = valueOr(values.get("color"), "#FFFFFF");
        boolean oldGradient = Boolean.parseBoolean(valueOr(values.get("gradient"), "false"));
        String oldStart = valueOr(values.get("gradientStart"), "#EEEEEE");
        String oldEnd = valueOr(values.get("gradientEnd"), "#777777");
        return new MotdProfile(
            string(values.get("id")),
            valueOr(values.get("name"), "MOTD"),
            lines,
            stringList(values.get("colors"), oldColor),
            booleanList(values.get("gradients"), oldGradient),
            stringList(values.get("gradientStarts"), oldStart),
            stringList(values.get("gradientEnds"), oldEnd),
            valueOr(values.get("icon"), "")
        );
    }

    private List<String> stringList(Object value, String fallback) {
        return value instanceof List<?> list ? list.stream().map(String::valueOf).toList() : List.of(fallback, fallback);
    }

    private List<Boolean> booleanList(Object value, boolean fallback) {
        return value instanceof List<?> list ? list.stream().map(item -> item == null ? fallback : Boolean.parseBoolean(item.toString())).toList() : List.of(fallback, fallback);
    }

    private String string(Object value) { return value == null ? null : value.toString(); }
    private String valueOr(Object value, String fallback) { return value == null ? fallback : value.toString(); }

    public MotdSettings get() { return settings; }
    public int intervalSeconds() { return intervalSeconds; }

    public synchronized void update(MotdSettings value) throws IOException {
        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
        config.set("rotation.enabled", value.rotation());
        config.set("active", value.active());
        config.set("icon", value.icon());
        List<Map<String, Object>> rows = new ArrayList<>();
        for (MotdProfile profile : value.motds()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", profile.id());
            row.put("name", profile.name());
            row.put("lines", profile.lines());
            row.put("colors", profile.colors());
            row.put("gradients", profile.gradients());
            row.put("gradientStarts", profile.gradientStarts());
            row.put("gradientEnds", profile.gradientEnds());
            row.put("icon", profile.icon());
            rows.add(row);
        }
        config.set("motds", rows);
        config.save(file);
        settings = value;
    }
}
