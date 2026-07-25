package com.zpkdxgames.plexondailyrewards.model;

import java.util.Locale;

public enum OverrideState {
    INHERIT,
    ENABLED,
    DISABLED;

    public static OverrideState parse(String value) {
        if (value == null || value.isBlank()) {
            return INHERIT;
        }
        return switch (value.trim().toUpperCase(Locale.ROOT)) {
            case "ENABLED", "ENABLE", "ALLOW", "ALLOWED", "ON", "TRUE" -> ENABLED;
            case "DISABLED", "DISABLE", "DENY", "DENIED", "OFF", "FALSE" -> DISABLED;
            default -> INHERIT;
        };
    }

    public boolean resolve(boolean inherited) {
        return switch (this) {
            case INHERIT -> inherited;
            case ENABLED -> true;
            case DISABLED -> false;
        };
    }

    public OverrideState next() {
        return switch (this) {
            case INHERIT -> ENABLED;
            case ENABLED -> DISABLED;
            case DISABLED -> INHERIT;
        };
    }
}
