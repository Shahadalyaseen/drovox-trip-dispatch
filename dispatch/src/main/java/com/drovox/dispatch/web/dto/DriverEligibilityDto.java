package com.drovox.dispatch.web.dto;

import java.util.List;

/** One driver in GET /trips/{id}/drivers: can they take the trip, and if not, why. */
public record DriverEligibilityDto(DriverDto driver, boolean eligible, List<String> reasons, boolean assignedToThisTrip) {
}
