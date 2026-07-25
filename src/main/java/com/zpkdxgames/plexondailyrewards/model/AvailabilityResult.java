package com.zpkdxgames.plexondailyrewards.model;

import java.time.LocalDate;

public record AvailabilityResult(
        boolean available,
        Reason reason,
        boolean bypassed,
        String world,
        boolean worldAllowed,
        boolean tierAllowed,
        LocalDate rewardDate,
        boolean monthlyWindowEnabled,
        int windowStartDay,
        int windowEndDay,
        int monthlyClaimLimit,
        int claimsThisMonth,
        int claimsRemaining
) {
    public AvailabilityResult {
        java.util.Objects.requireNonNull(reason, "reason");
        java.util.Objects.requireNonNull(rewardDate, "rewardDate");
        world = world == null ? "" : world;
        windowStartDay = Math.max(1, windowStartDay);
        windowEndDay = Math.max(windowStartDay, windowEndDay);
        monthlyClaimLimit = Math.max(0, monthlyClaimLimit);
        claimsThisMonth = Math.max(0, claimsThisMonth);
        claimsRemaining = Math.max(0, claimsRemaining);
    }

    public enum Reason {
        OPEN,
        BYPASS,
        PLUGIN_DISABLED,
        TIER_DISABLED,
        WORLD_DENIED,
        OUTSIDE_MONTHLY_WINDOW,
        MONTHLY_LIMIT_REACHED
    }
}
