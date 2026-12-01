package com.johndinglesin.simplemotd;

import java.util.ArrayList;
import java.util.List;

public record MotdSettings(boolean rotation, int active, List<MotdProfile> motds, String icon) {
    public MotdSettings {
        if (motds == null || motds.isEmpty()) {
            ArrayList<MotdProfile> defaults = new ArrayList<>();
            defaults.add(new MotdProfile(null, "Welcome", List.of("A Minecraft Server", "Welcome to our world"), List.of("#FFFFFF", "#FFFFFF"), List.of(false, false), List.of("#EEEEEE", "#EEEEEE"), List.of("#777777", "#777777"), icon));
            motds = defaults;
        } else {
            motds = new ArrayList<>(motds.subList(0, Math.min(12, motds.size())));
        }
        active = Math.max(0, Math.min(active, motds.size() - 1));
        icon = icon == null ? "" : icon;
    }

    public MotdProfile selected(boolean rotating, int rotationIndex) {
        return motds.get(rotating ? Math.floorMod(rotationIndex, motds.size()) : active);
    }

    public MotdSettings withProfileIcon(String id, String path) {
        List<MotdProfile> changed = motds.stream().map(profile -> profile.id().equals(id) ? profile.withIcon(path) : profile).toList();
        return new MotdSettings(rotation, active, changed, icon);
    }
}
