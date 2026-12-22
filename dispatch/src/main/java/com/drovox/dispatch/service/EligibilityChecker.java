package com.drovox.dispatch.service;

import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Component;

import com.drovox.dispatch.config.ClockConfig;
import com.drovox.dispatch.model.Driver;
import com.drovox.dispatch.model.Trip;
import com.drovox.dispatch.model.TripStatus;
import com.drovox.dispatch.repository.TripRepository;

/**
 * A driver is eligible for a trip only if:
 *  1. the driver is active,
 *  2. the vehicle has at least as many seats as the trip has passengers,
 *  3. there are at least 15 minutes between the end of any of the driver's trips and the start of the next.
 *     Cancelled trips do not count.
 * Every failed rule is reported, not just the first one, so the dispatcher sees the full picture.
 */
@Component
public class EligibilityChecker {

    public static final Duration MIN_GAP = Duration.ofMinutes(15);

    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm").withZone(ClockConfig.RIYADH);

    private final TripRepository tripRepository;

    public EligibilityChecker(TripRepository tripRepository) {
        this.tripRepository = tripRepository;
    }

    public Eligibility check(Driver driver, Trip trip) {
        List<String> reasons = new ArrayList<>();

        if (!driver.isActive()) {
            reasons.add("Driver is not active");
        }

        if (driver.getSeats() < trip.getPassengers()) {
            reasons.add("Vehicle has " + driver.getSeats() + " seats but the trip has "
                    + trip.getPassengers() + " passengers");
        }

        List<Trip> driverTrips = new ArrayList<>(
                tripRepository.findByDriverIdAndStatusNot(driver.getId(), TripStatus.CANCELLED));
        driverTrips.sort(Comparator.comparing(Trip::getStartTime));
        for (Trip other : driverTrips) {
            if (other.getId().equals(trip.getId())) {
                continue; // the trip itself (e.g. re-assigning the same driver)
            }
            if (conflicts(trip, other)) {
                reasons.add("Time conflict with trip " + other.getId() + " ("
                        + HH_MM.format(other.getStartTime()) + "-" + HH_MM.format(other.getEndTime())
                        + " Riyadh): needs at least " + MIN_GAP.toMinutes() + " minutes between trips");
            }
        }

        return new Eligibility(driver, reasons);
    }

    /**
     * Two trips conflict when the gap between them is less than 15 minutes.
     * Equivalent: each trip, stretched by 15 minutes at its end, overlaps the other.
     * A gap of exactly 15 minutes is allowed.
     */
    public static boolean conflicts(Trip a, Trip b) {
        Instant aEndWithGap = a.getEndTime().plus(MIN_GAP);
        Instant bEndWithGap = b.getEndTime().plus(MIN_GAP);
        return a.getStartTime().isBefore(bEndWithGap) && b.getStartTime().isBefore(aEndWithGap);
    }
}
