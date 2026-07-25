package com.zpkdxgames.plexondailyrewards.service;

import com.zpkdxgames.plexondailyrewards.model.CalendarSettings;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.LocalDate;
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

    public LocalDate currentRewardDate(CalendarSettings settings) {
        return ZonedDateTime.ofInstant(clock.instant(), settings.zoneId())
                .minusHours(settings.resetHour())
                .toLocalDate();
    }

    public int currentMonthKey(CalendarSettings settings) {
        LocalDate date = currentRewardDate(settings);
        return date.getYear() * 100 + date.getMonthValue();
    }

    public long currentTimeMillis() {
        return clock.millis();
    }

    public Instant instant() {
        return clock.instant();
    }

    public ZonedDateTime nextReset(CalendarSettings settings) {
        Instant now = clock.instant();
        ZonedDateTime localNow = ZonedDateTime.ofInstant(now, settings.zoneId());
        ZonedDateTime reset = localNow.toLocalDate()
                .atTime(LocalTime.of(settings.resetHour(), 0))
                .atZone(settings.zoneId());
        if (!reset.toInstant().isAfter(now)) {
            reset = localNow.toLocalDate()
                    .plusDays(1)
                    .atTime(LocalTime.of(settings.resetHour(), 0))
                    .atZone(settings.zoneId());
        }
        return reset;
    }

    public long millisUntilReset(CalendarSettings settings) {
        return Math.max(
                0,
                Duration.between(clock.instant(), nextReset(settings).toInstant()).toMillis()
        );
    }

    public static long epochDay(Instant instant, CalendarSettings settings) {
        return ZonedDateTime.ofInstant(instant, settings.zoneId())
                .minusHours(settings.resetHour())
                .toLocalDate()
                .toEpochDay();
    }
}
