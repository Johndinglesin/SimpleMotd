package com.johndinglesin.simplemotd;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public record MotdProfile(String id, String name, List<String> lines, List<String> colors, List<Boolean> gradients, List<String> gradientStarts, List<String> gradientEnds, String icon) {
    public MotdProfile {
        try { id = UUID.fromString(id).toString(); }
        catch (Exception exception) { id = UUID.randomUUID().toString(); }
        name = name == null || name.isBlank() ? "MOTD" : name.strip();
        lines = fitLines(lines);
        colors = fitColors(colors, "#FFFFFF");
        gradients = fitGradients(gradients);
        gradientStarts = fitColors(gradientStarts, "#EEEEEE");
        gradientEnds = fitColors(gradientEnds, "#777777");
        icon = icon == null ? "" : icon;
    }

    public MotdProfile withIcon(String value) {
        return new MotdProfile(id, name, lines, colors, gradients, gradientStarts, gradientEnds, value);
    }

    private static List<String> fitLines(List<String> values) {
        List<String> result = new ArrayList<>();
        if (values != null) for (String value : values.subList(0, Math.min(2, values.size()))) result.add(value == null ? "" : value.replace('\n', ' ').replace('\r', ' '));
        while (result.size() < 2) result.add("");
        return result;
    }

    private static List<String> fitColors(List<String> values, String fallback) {
        List<String> result = new ArrayList<>();
        if (values != null) for (String value : values.subList(0, Math.min(2, values.size()))) result.add(validColor(value, fallback));
        while (result.size() < 2) result.add(fallback);
        return result;
    }

    private static List<Boolean> fitGradients(List<Boolean> values) {
        List<Boolean> result = new ArrayList<>();
        if (values != null) result.addAll(values.subList(0, Math.min(2, values.size())));
        while (result.size() < 2) result.add(false);
        return result;
    }

    private static String validColor(String value, String fallback) {
        return value != null && value.matches("#[0-9a-fA-F]{6}") ? value.toUpperCase() : fallback;
    }
}
