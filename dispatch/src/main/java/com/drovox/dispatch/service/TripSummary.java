package com.drovox.dispatch.service;

import java.util.Map;

/** Today's trip count per status, and how many trips that have not started yet still have no driver. */
public record TripSummary(Map<String, Long> countsByStatus, long upcomingWithoutDriver) {
}
