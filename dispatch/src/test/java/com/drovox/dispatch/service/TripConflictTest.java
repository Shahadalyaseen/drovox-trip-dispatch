package com.drovox.dispatch.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Instant;

import org.junit.jupiter.api.Test;

import com.drovox.dispatch.model.Trip;
import com.drovox.dispatch.model.TripStatus;

/** The 15-minute rule, tested on its edges. Times are UTC; trip A is 07:00-07:30. */
class TripConflictTest {

    private static Trip trip(String start, int durationMin) {
        return new Trip("T-" + start, "P", "A", "B", Instant.parse("2026-12-15T" + start + ":00Z"),
                durationMin, 1, BigDecimal.TEN, TripStatus.SCHEDULED, null);
    }

    private final Trip a = trip("07:00", 30); // ends 07:30

    @Test
    void exactly15MinutesGapIsAllowed() {
        assertFalse(EligibilityChecker.conflicts(a, trip("07:45", 20)));
    }

    @Test
    void lessThan15MinutesGapIsAConflict() {
        assertTrue(EligibilityChecker.conflicts(a, trip("07:44", 20)));
    }

    @Test
    void overlappingTripsConflict() {
        assertTrue(EligibilityChecker.conflicts(a, trip("07:10", 10)));   // inside A
        assertTrue(EligibilityChecker.conflicts(a, trip("06:30", 120)));  // covers A
    }

    @Test
    void ruleAppliesInBothDirections() {
        // B before A: B ends 06:45, A starts 07:00 -> exactly 15 min: OK
        assertFalse(EligibilityChecker.conflicts(a, trip("06:15", 30)));
        // B ends 06:46 -> 14 min: conflict
        assertTrue(EligibilityChecker.conflicts(a, trip("06:16", 30)));
    }
}
