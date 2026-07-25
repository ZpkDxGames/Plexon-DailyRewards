package com.zpkdxgames.plexondailyrewards.model;

import java.util.Locale;
import java.util.UUID;

public record ClaimKey(UUID playerId, String tierId) {
    public ClaimKey {
        java.util.Objects.requireNonNull(playerId, "playerId");
        tierId = java.util.Objects.requireNonNull(tierId, "tierId").toLowerCase(Locale.ROOT);
    }
}
