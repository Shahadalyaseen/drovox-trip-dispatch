package com.drovox.dispatch.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Instant;

import org.junit.jupiter.api.Test;

import com.drovox.dispatch.model.Trip;
import com.drovox.dispatch.model.TripStatus;

class PriceCalculatorTest {

    private final PriceCalculator calculator = new PriceCalculator();

    private BigDecimal price(String km, int passengers) {
        return calculator.calculate(new BigDecimal(km), passengers);
    }

    @Test
    void baseFarePlusPerKilometre() {
        // 10 + 1.75 * 20 = 45.00
        assertEquals(new BigDecimal("45.00"), price("20", 2));
    }

    @Test
    void sixOrMorePassengersAdds15Percent() {
        // 5 passengers: no surcharge. 10 + 1.75 * 30 = 62.50
        assertEquals(new BigDecimal("62.50"), price("30", 5));
        // 6 passengers: 62.50 * 1.15 = 71.875 -> 71.88
        assertEquals(new BigDecimal("71.88"), price("30", 6));
    }

    @Test
    void minimumPriceIs20() {
        // 10 + 1.75 * 4 = 17.00 -> raised to 20.00
        assertEquals(new BigDecimal("20.00"), price("4", 3));
        // 0 km is still a trip: 20.00
        assertEquals(new BigDecimal("20.00"), price("0", 1));
    }

    @Test
    void alwaysTwoDecimalPlaces() {
        // 10 + 1.75 * 45 = 88.75, * 1.15 = 102.0625 -> 102.06
        BigDecimal result = price("45", 10);
        assertEquals(new BigDecimal("102.06"), result);
        assertEquals(2, result.scale());
    }

    @Test
    void noDistanceMeansNoPrice() {
        Trip trip = new Trip("T-X", "Test", "A", null, Instant.parse("2026-12-15T10:30:00Z"),
                30, 1, null, TripStatus.SCHEDULED, null);
        assertTrue(calculator.priceFor(trip).isEmpty());
    }
}
