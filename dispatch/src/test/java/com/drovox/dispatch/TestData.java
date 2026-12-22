package com.drovox.dispatch;

import java.math.BigDecimal;
import java.time.Instant;

import com.drovox.dispatch.model.Driver;
import com.drovox.dispatch.model.Trip;
import com.drovox.dispatch.model.TripStatus;
import com.drovox.dispatch.repository.DriverRepository;
import com.drovox.dispatch.repository.TripRepository;

/**
 * A small, known data set for integration tests. "Now" is 2026-12-15 06:30Z (09:30 Riyadh).
 * Times below are UTC; add 3 hours for Riyadh.
 */
public final class TestData {

    private TestData() {
    }

    public static void reset(TripRepository trips, DriverRepository drivers) {
        trips.deleteAllInBatch();
        drivers.deleteAllInBatch();

        Driver d1 = drivers.save(new Driver("D1", "Sedan Driver", "sedan", 4, true));
        Driver d2 = drivers.save(new Driver("D2", "Van Driver", "van", 7, true));
        drivers.save(new Driver("D4", "Inactive Driver", "sedan", 4, false));

        // T-A and T-B overlap (10:00-10:30 and 10:20-10:50 Riyadh)
        trips.save(trip("T-A", "Alice", "07:00", 30, 2, "10", TripStatus.SCHEDULED, null));
        trips.save(trip("T-B", "Bob", "07:20", 30, 2, "12", TripStatus.SCHEDULED, null));
        // Already running with D2
        trips.save(trip("T-C", "Carol", "06:00", 30, 1, "8", TripStatus.IN_PROGRESS, d2));
        // 6 passengers: does not fit a sedan
        trips.save(trip("T-D", "Dana Group", "09:00", 30, 6, "20", TripStatus.SCHEDULED, null));
        // Cancelled trip of D1 overlapping T-A: must NOT block D1
        trips.save(trip("T-X", "Xavier", "07:05", 30, 1, "5", TripStatus.CANCELLED, d1));
        // Tomorrow: must not appear in today's list
        Trip tomorrow = new Trip("T-Z", "Zed", "A", "B", Instant.parse("2026-12-16T07:00:00Z"), 30, 1,
                BigDecimal.ONE, TripStatus.SCHEDULED, null);
        trips.save(tomorrow);
    }

    private static Trip trip(String id, String passenger, String startUtc, int duration, int passengers,
                             String km, TripStatus status, Driver driver) {
        return new Trip(id, passenger, "Pickup " + id, "Dropoff " + id,
                Instant.parse("2026-12-15T" + startUtc + ":00Z"), duration, passengers, new BigDecimal(km), status, driver);
    }
}
