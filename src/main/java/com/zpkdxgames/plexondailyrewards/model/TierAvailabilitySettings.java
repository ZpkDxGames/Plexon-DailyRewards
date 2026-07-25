package com.zpkdxgames.plexondailyrewards.model;

public record TierAvailabilitySettings(
        boolean enabled,
        OverrideState monthlyWindowMode,
        int startDay,
        int endDay,
        int monthlyClaimLimit
) {
    public static final TierAvailabilitySettings DEFAULT =
            new TierAvailabilitySettings(true, OverrideState.INHERIT, -1, -1, -1);

    public TierAvailabilitySettings {
        monthlyWindowMode = monthlyWindowMode == null
                ? OverrideState.INHERIT
                : monthlyWindowMode;
        startDay = normalizeDay(startDay);
        endDay = normalizeDay(endDay);
        monthlyClaimLimit = Math.max(-1, monthlyClaimLimit);
    }

    private static int normalizeDay(int value) {
        return value < 1 ? -1 : Math.min(31, value);
    }
}
