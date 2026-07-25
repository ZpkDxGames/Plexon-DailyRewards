package com.zpkdxgames.plexondailyrewards.model;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ClaimProgressTest {
    private final ClaimKey key = new ClaimKey(UUID.fromString(
            "0f8fad5b-d9cb-469f-a165-70867728950e"
    ), "default");

    @Test
    void advancesOnceThroughARepeatingCycle() {
        ClaimProgress first = ClaimProgress.fresh(key, "Player").claim(
                100,
                1,
                7,
                true,
                "Player",
                1_000
        );
        assertEquals(2, first.nextDay());
        assertEquals(1, first.streak());
        assertEquals(1, first.totalClaims());

        ClaimProgress seventh = new ClaimProgress(
                key,
                105,
                7,
                6,
                6,
                6,
                "Player",
                1_500
        ).claim(106, 7, 7, true, "Player", 2_000);
        assertEquals(1, seventh.nextDay());
        assertEquals(7, seventh.lastClaimedDay());
        assertEquals(7, seventh.streak());
    }

    @Test
    void marksANonRepeatingCycleAsComplete() {
        ClaimProgress complete = ClaimProgress.fresh(key, "Player").claim(
                100,
                7,
                7,
                false,
                "Player",
                1_000
        );
        assertEquals(8, complete.nextDay());
    }

    @Test
    void resetsStreakAfterAMissedCalendarDay() {
        ClaimProgress previous = new ClaimProgress(
                key,
                100,
                4,
                3,
                3,
                3,
                "Player",
                1_000
        );
        ClaimProgress result = previous.claim(103, 4, 7, true, "Player", 2_000);
        assertEquals(1, result.streak());
        assertEquals(4, result.nextDay() - 1);
    }

    @Test
    void countsClaimsWithinTheSameMonth() {
        ClaimProgress first = ClaimProgress.fresh(key, "Player")
                .claim(100, 1, 7, true, "Player", 1_000, 202607);
        ClaimProgress second = first
                .claim(101, 2, 7, true, "Player", 2_000, 202607);

        assertEquals(2, second.claimsInMonth(202607));
        assertEquals(0, second.claimsInMonth(202608));
    }

    @Test
    void resetsMonthlyCountWhenTheMonthChanges() {
        ClaimProgress july = ClaimProgress.fresh(key, "Player")
                .claim(100, 1, 7, true, "Player", 1_000, 202607)
                .claim(101, 2, 7, true, "Player", 2_000, 202607);
        ClaimProgress august = july
                .claim(102, 3, 7, true, "Player", 3_000, 202608);

        assertEquals(1, august.claimsInMonth(202608));
        assertEquals(0, august.claimsInMonth(202607));
    }
}
