package com.drovox.dispatch.service;

import java.util.List;

import com.drovox.dispatch.model.Driver;

/** Result of checking one driver against one trip. An empty reasons list means eligible. */
public record Eligibility(Driver driver, List<String> reasons) {

    public boolean eligible() {
        return reasons.isEmpty();
    }
}
