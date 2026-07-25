package com.zpkdxgames.plexondailyrewards.service;

import com.zpkdxgames.plexondailyrewards.model.CalendarSettings;

import java.time.Clock;
import java.time.Instant;
import java.time.ZonedDateTime;

public final class DailyClock {
    private final Clock clock;

    public DailyClock() {
        this(Clock.systemUTC());
    }

    public DailyClock(Clock clock) {
        this.clock = java.util.Objects.requireNonNull(clock, "clock");
    }

    public long currentEpochDay(CalendarSettings settings) {
        return epochDay(clock.instant(), settings);
    }

    public long currentTimeMillis() {
        return clock.millis();
    }

    public static long epochDay(Instant instant, CalendarSettings settings) {
        return ZonedDateTime.ofInstant(instant, settings.zoneId())
                .minusHours(settings.resetHour())
                .toLocalDate()
                .toEpochDay();
    }
}
