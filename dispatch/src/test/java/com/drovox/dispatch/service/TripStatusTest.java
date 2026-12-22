package com.drovox.dispatch.service;

import static com.drovox.dispatch.model.TripStatus.ASSIGNED;
import static com.drovox.dispatch.model.TripStatus.CANCELLED;
import static com.drovox.dispatch.model.TripStatus.COMPLETED;
import static com.drovox.dispatch.model.TripStatus.IN_PROGRESS;
import static com.drovox.dispatch.model.TripStatus.SCHEDULED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.drovox.dispatch.model.TripStatus;

class TripStatusTest {

    @Test
    void forwardPathIsAllowed() {
        assertTrue(SCHEDULED.canMoveTo(ASSIGNED));
        assertTrue(ASSIGNED.canMoveTo(IN_PROGRESS));
        assertTrue(IN_PROGRESS.canMoveTo(COMPLETED));
    }

    @Test
    void cancelOnlyBeforeTheTripStarts() {
        assertTrue(SCHEDULED.canMoveTo(CANCELLED));
        assertTrue(ASSIGNED.canMoveTo(CANCELLED));
        assertFalse(IN_PROGRESS.canMoveTo(CANCELLED));
        assertFalse(COMPLETED.canMoveTo(CANCELLED));
    }

    @Test
    void onlyBackwardsMoveIsUnassign() {
        assertTrue(ASSIGNED.canMoveTo(SCHEDULED));
        assertFalse(IN_PROGRESS.canMoveTo(ASSIGNED));
        assertFalse(IN_PROGRESS.canMoveTo(SCHEDULED));
        assertFalse(COMPLETED.canMoveTo(IN_PROGRESS));
        assertFalse(CANCELLED.canMoveTo(SCHEDULED));
    }

    @Test
    void cannotSkipSteps() {
        assertFalse(SCHEDULED.canMoveTo(IN_PROGRESS)); // no driver yet
        assertFalse(SCHEDULED.canMoveTo(COMPLETED));
        assertFalse(ASSIGNED.canMoveTo(COMPLETED));
    }

    @Test
    void apiValuesRoundTrip() {
        assertEquals("in_progress", IN_PROGRESS.apiValue());
        assertEquals(IN_PROGRESS, TripStatus.fromApiValue("in_progress").orElseThrow());
        assertTrue(TripStatus.fromApiValue("started").isEmpty());
    }
}
