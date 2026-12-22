package com.drovox.dispatch.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.drovox.dispatch.config.ClockConfig;
import com.drovox.dispatch.error.ApiException;
import com.drovox.dispatch.model.Driver;
import com.drovox.dispatch.model.Trip;
import com.drovox.dispatch.model.TripStatus;
import com.drovox.dispatch.repository.DriverRepository;
import com.drovox.dispatch.repository.TripRepository;

/**
 * All trip rules live here, so they are enforced no matter who calls the API.
 * Every method that changes a trip runs in one transaction and locks the rows it depends on.
 */
@Service
public class TripService {

    private final TripRepository tripRepository;
    private final DriverRepository driverRepository;
    private final EligibilityChecker eligibilityChecker;
    private final Clock clock;

    public TripService(TripRepository tripRepository, DriverRepository driverRepository,
                       EligibilityChecker eligibilityChecker, Clock clock) {
        this.tripRepository = tripRepository;
        this.driverRepository = driverRepository;
        this.eligibilityChecker = eligibilityChecker;
        this.clock = clock;
    }

    // ---------- reading ----------

    /** Today's trips (Riyadh date of the fixed "now"), earliest first, optionally filtered. */
    @Transactional(readOnly = true)
    public List<Trip> todaysTrips(TripStatus status, String passengerSearch) {
        LocalDate today = LocalDate.now(clock.withZone(ClockConfig.RIYADH));
        Instant from = today.atStartOfDay(ClockConfig.RIYADH).toInstant();
        Instant to = today.plusDays(1).atStartOfDay(ClockConfig.RIYADH).toInstant();

        String search = passengerSearch == null ? "" : passengerSearch.trim().toLowerCase(Locale.ROOT);

        return tripRepository.findByStartTimeGreaterThanEqualAndStartTimeLessThanOrderByStartTimeAsc(from, to)
                .stream()
                .filter(t -> status == null || t.getStatus() == status)
                .filter(t -> search.isEmpty() || t.getPassengerName().toLowerCase(Locale.ROOT).contains(search))
                .toList();
    }

    @Transactional(readOnly = true)
    public Trip getTrip(String tripId) {
        return tripRepository.findById(tripId).orElseThrow(() -> tripNotFound(tripId));
    }

    /** Every driver, each with whether they can take this trip and why not. */
    @Transactional(readOnly = true)
    public List<Eligibility> driversForTrip(String tripId) {
        Trip trip = getTrip(tripId);
        return driverRepository.findAll().stream()
                .sorted(Comparator.comparing(Driver::getId))
                .map(driver -> eligibilityChecker.check(driver, trip))
                .toList();
    }

    @Transactional(readOnly = true)
    public TripSummary summary() {
        List<Trip> trips = todaysTrips(null, null);
        Instant now = clock.instant();

        Map<String, Long> counts = new LinkedHashMap<>();
        for (TripStatus status : TripStatus.values()) {
            counts.put(status.apiValue(), trips.stream().filter(t -> t.getStatus() == status).count());
        }

        long upcomingWithoutDriver = trips.stream()
                .filter(t -> t.getStatus() == TripStatus.SCHEDULED)
                .filter(t -> t.getDriver() == null)
                .filter(t -> t.getStartTime().isAfter(now))
                .count();

        return new TripSummary(counts, upcomingWithoutDriver);
    }

    // ---------- changing ----------

    /**
     * Assign (or re-assign) a driver.
     * Concurrency: the trip row and then the driver row are locked (SELECT ... FOR UPDATE).
     * A second dispatcher assigning the same driver waits on the driver lock until this transaction
     * commits, then runs the conflict check again and sees this assignment. So a driver can never
     * end up with two conflicting trips.
     */
    @Transactional
    public Trip assign(String tripId, String driverId) {
        Trip trip = lockTrip(tripId);

        if (trip.getStatus() != TripStatus.SCHEDULED && trip.getStatus() != TripStatus.ASSIGNED) {
            throw ApiException.conflict("INVALID_STATUS_TRANSITION",
                    "Cannot assign a driver to trip " + tripId + " because its status is '"
                            + trip.getStatus().apiValue() + "'. Only scheduled or assigned trips can be assigned.");
        }

        Driver driver = driverRepository.findByIdForUpdate(driverId)
                .orElseThrow(() -> ApiException.notFound("DRIVER_NOT_FOUND", "Driver " + driverId + " does not exist."));

        Eligibility eligibility = eligibilityChecker.check(driver, trip);
        if (!eligibility.eligible()) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "DRIVER_NOT_ELIGIBLE",
                    "Driver " + driverId + " cannot take trip " + tripId + ".", eligibility.reasons());
        }

        trip.setDriver(driver);
        trip.setStatus(TripStatus.ASSIGNED);
        return trip;
    }

    @Transactional
    public Trip unassign(String tripId) {
        Trip trip = lockTrip(tripId);
        moveTo(trip, TripStatus.SCHEDULED, "unassign");
        trip.setDriver(null);
        return trip;
    }

    @Transactional
    public Trip start(String tripId) {
        Trip trip = lockTrip(tripId);
        if (trip.getDriver() == null) {
            throw ApiException.conflict("NO_DRIVER", "Trip " + tripId + " cannot start without a driver.");
        }
        moveTo(trip, TripStatus.IN_PROGRESS, "start");
        return trip;
    }

    @Transactional
    public Trip complete(String tripId) {
        Trip trip = lockTrip(tripId);
        moveTo(trip, TripStatus.COMPLETED, "complete");
        return trip;
    }

    @Transactional
    public Trip cancel(String tripId) {
        Trip trip = lockTrip(tripId);
        moveTo(trip, TripStatus.CANCELLED, "cancel");
        return trip;
    }

    // ---------- helpers ----------

    private Trip lockTrip(String tripId) {
        return tripRepository.findByIdForUpdate(tripId).orElseThrow(() -> tripNotFound(tripId));
    }

    private void moveTo(Trip trip, TripStatus target, String action) {
        if (!trip.getStatus().canMoveTo(target)) {
            throw ApiException.conflict("INVALID_STATUS_TRANSITION",
                    "Cannot " + action + " trip " + trip.getId() + " because its status is '"
                            + trip.getStatus().apiValue() + "'.");
        }
        trip.setStatus(target);
    }

    private static ApiException tripNotFound(String tripId) {
        return ApiException.notFound("TRIP_NOT_FOUND", "Trip " + tripId + " does not exist.");
    }
}
