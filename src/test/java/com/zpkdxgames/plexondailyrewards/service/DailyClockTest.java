package com.zpkdxgames.plexondailyrewards.service;

import com.zpkdxgames.plexondailyrewards.model.CalendarSettings;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DailyClockTest {
    private final CalendarSettings settings = new CalendarSettings(
            ZoneId.of("America/Sao_Paulo"),
            5,
            false,
            true
    );

    @Test
    void keepsThePreviousRewardDayBeforeResetHour() {
        Instant instant = Instant.parse("2026-07-24T07:30:00Z"); // 04:30 in São Paulo
        assertEquals(
                LocalDate.of(2026, 7, 23).toEpochDay(),
                DailyClock.epochDay(instant, settings)
        );
    }

    @Test
    void startsTheNewRewardDayAtResetHour() {
        Instant instant = Instant.parse("2026-07-24T08:00:00Z"); // 05:00 in São Paulo
        assertEquals(
                LocalDate.of(2026, 7, 24).toEpochDay(),
                DailyClock.epochDay(instant, settings)
        );
    }
}
