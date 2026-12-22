package com.drovox.dispatch.web.dto;

import java.util.List;

/**
 * The single error format of the API, for every error:
 * {
 *   "status": 422,
 *   "error": "DRIVER_NOT_ELIGIBLE",
 *   "message": "Driver D4 cannot take trip T-1003.",
 *   "details": ["Driver is not active"],
 *   "path": "/trips/T-1003/assign"
 * }
 * "error" is a stable code a program can check; "message" is for people.
 */
public record ErrorResponse(int status, String error, String message, List<String> details, String path) {
}
