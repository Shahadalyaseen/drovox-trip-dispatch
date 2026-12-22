package com.drovox.dispatch.web.dto;

import jakarta.validation.constraints.NotBlank;

/** Body of POST /trips/{id}/assign, e.g. {"driverId": "D1"}. */
public record AssignRequest(@NotBlank(message = "driverId is required") String driverId) {
}
