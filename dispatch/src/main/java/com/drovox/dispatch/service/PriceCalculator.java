package com.drovox.dispatch.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.drovox.dispatch.model.Trip;

/**
 * Price = 10 SAR + 1.75 SAR per km.
 * 6 or more passengers: +15%.
 * Never below 20 SAR. Two decimal places.
 *
 * BigDecimal is used instead of double so money is exact (0.1 + 0.2 is really 0.3).
 */
@Component
public class PriceCalculator {

    static final BigDecimal BASE_FARE = new BigDecimal("10");
    static final BigDecimal PER_KM = new BigDecimal("1.75");
    static final int GROUP_SIZE = 6;
    static final BigDecimal GROUP_MULTIPLIER = new BigDecimal("1.15");
    static final BigDecimal MINIMUM_PRICE = new BigDecimal("20");

    /** Empty when the trip has no distance, because then there is nothing to price. */
    public Optional<BigDecimal> priceFor(Trip trip) {
        if (trip.getDistanceKm() == null) {
            return Optional.empty();
        }
        return Optional.of(calculate(trip.getDistanceKm(), trip.getPassengers()));
    }

    public BigDecimal calculate(BigDecimal distanceKm, int passengers) {
        BigDecimal price = BASE_FARE.add(PER_KM.multiply(distanceKm));

        if (passengers >= GROUP_SIZE) {
            price = price.multiply(GROUP_MULTIPLIER);
        }

        // The minimum is applied last, so it is the real floor of what the customer pays.
        if (price.compareTo(MINIMUM_PRICE) < 0) {
            price = MINIMUM_PRICE;
        }

        return price.setScale(2, RoundingMode.HALF_UP);
    }
}
