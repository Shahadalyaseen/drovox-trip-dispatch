package com.drovox.dispatch.importer;

import java.util.ArrayList;
import java.util.List;

/** What the import did: how much was saved, what was rejected, and what was corrected or flagged. */
public class ImportReport {

    private int driversImported;
    private int tripsImported;
    private final List<String> rejected = new ArrayList<>();
    private final List<String> corrected = new ArrayList<>();

    void driverImported() {
        driversImported++;
    }

    void tripImported() {
        tripsImported++;
    }

    void reject(String message) {
        rejected.add(message);
    }

    void correct(String message) {
        corrected.add(message);
    }

    public int getDriversImported() {
        return driversImported;
    }

    public int getTripsImported() {
        return tripsImported;
    }

    public List<String> getRejected() {
        return rejected;
    }

    public List<String> getCorrected() {
        return corrected;
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append("Import finished: ").append(driversImported).append(" drivers, ")
                .append(tripsImported).append(" trips saved.");
        sb.append("\n  Rejected (").append(rejected.size()).append("):");
        rejected.forEach(r -> sb.append("\n    - ").append(r));
        sb.append("\n  Corrected / flagged (").append(corrected.size()).append("):");
        corrected.forEach(c -> sb.append("\n    - ").append(c));
        return sb.toString();
    }
}
