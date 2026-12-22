package com.drovox.dispatch.web.dto;

import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;

import com.drovox.dispatch.config.ClockConfig;
import com.drovox.dispatch.model.Trip;

/**
 * A trip as the API returns it. Times are ISO-8601 in Riyadh time (+03:00).
 * price is null when the trip has no distance (see importNote).
 */
public record TripDto(
        String id,
        String passengerName,
        String pickup,
        String dropoff,
        String startTime,
        String endTime,
        int durationMin,
        int passengers,
        BigDecimal distanceKm,
        BigDecimal price,
        String currency,
        String status,
        DriverDto driver,
        String importNote) {

    private static final DateTimeFormatter ISO_RIYADH =
            DateTimeFormatter.ISO_OFFSET_DATE_TIME.withZone(ClockConfig.RIYADH);

    public static TripDto from(Trip trip, BigDecimal price) {
        return new TripDto(
                trip.getId(),
                trip.getPassengerName(),
                trip.getPickup(),
                trip.getDropoff(),
                ISO_RIYADH.format(trip.getStartTime()),
                ISO_RIYADH.format(trip.getEndTime()),
                trip.getDurationMin(),
                trip.getPassengers(),
                trip.getDistanceKm(),
                price,
                "SAR",
                trip.getStatus().apiValue(),
                DriverDto.from(trip.getDriver()),
                trip.getImportNote());
    }
}
