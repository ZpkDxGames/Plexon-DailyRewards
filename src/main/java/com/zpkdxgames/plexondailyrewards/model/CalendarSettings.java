package com.zpkdxgames.plexondailyrewards.model;

import java.time.ZoneId;

public record CalendarSettings(
        ZoneId zoneId,
        int resetHour,
        boolean resetOnMissedDay,
        boolean cycleAfterLastDay
) {
    public CalendarSettings {
        if (resetHour < 0 || resetHour > 23) {
            throw new IllegalArgumentException("Reset hour must be between 0 and 23");
        }
    }
}
