package com.drovox.dispatch.model;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * scheduled -> assigned -> in_progress -> completed
 * cancelled is only reachable from scheduled or assigned.
 * The only "backwards" move allowed is assigned -> scheduled (unassign).
 */
public enum TripStatus {
    SCHEDULED,
    ASSIGNED,
    IN_PROGRESS,
    COMPLETED,
    CANCELLED;

    /** The value used in JSON and in the data files, e.g. "in_progress". */
    public String apiValue() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Optional<TripStatus> fromApiValue(String value) {
        if (value == null) {
            return Optional.empty();
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        return Arrays.stream(values()).filter(s -> s.name().equals(normalized)).findFirst();
    }

    public boolean canMoveTo(TripStatus target) {
        return allowedNext().contains(target);
    }

    private Set<TripStatus> allowedNext() {
        return switch (this) {
            case SCHEDULED -> Set.of(ASSIGNED, CANCELLED);
            case ASSIGNED -> Set.of(SCHEDULED, IN_PROGRESS, CANCELLED);
            case IN_PROGRESS -> Set.of(COMPLETED);
            case COMPLETED, CANCELLED -> Set.of();
        };
    }
}
