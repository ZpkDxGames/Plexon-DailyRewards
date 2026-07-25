package com.zpkdxgames.plexondailyrewards.model;

public record ClaimProgress(
        ClaimKey key,
        long lastClaimEpochDay,
        int nextDay,
        int lastClaimedDay,
        int streak,
        long totalClaims,
        String lastKnownName,
        long updatedAtEpochMillis
) {
    public static final long NEVER_CLAIMED = Long.MIN_VALUE;

    public ClaimProgress {
        java.util.Objects.requireNonNull(key, "key");
        nextDay = Math.max(1, nextDay);
        lastClaimedDay = Math.max(0, lastClaimedDay);
        streak = Math.max(0, streak);
        totalClaims = Math.max(0, totalClaims);
        lastKnownName = lastKnownName == null ? "" : lastKnownName;
    }

    public static ClaimProgress fresh(ClaimKey key, String playerName) {
        return new ClaimProgress(key, NEVER_CLAIMED, 1, 0, 0, 0, playerName, 0);
    }

    public boolean claimedOn(long epochDay) {
        return lastClaimEpochDay == epochDay;
    }

    public ClaimProgress claim(
            long today,
            int claimedDay,
            int cycleLength,
            boolean cycleAfterLastDay,
            String playerName,
            long nowMillis
    ) {
        long gap = lastClaimEpochDay == NEVER_CLAIMED ? 1 : today - lastClaimEpochDay;
        int newStreak = lastClaimEpochDay == NEVER_CLAIMED || gap == 1 ? streak + 1 : 1;
        int followingDay;
        if (claimedDay >= cycleLength) {
            followingDay = cycleAfterLastDay ? 1 : cycleLength + 1;
        } else {
            followingDay = claimedDay + 1;
        }
        return new ClaimProgress(
                key,
                today,
                followingDay,
                claimedDay,
                newStreak,
                totalClaims + 1,
                playerName,
                nowMillis
        );
    }
}
