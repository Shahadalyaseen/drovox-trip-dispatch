package com.drovox.dispatch.importer;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import tools.jackson.databind.JsonNode;

/**
 * Reads the fields of one JSON record defensively.
 * Instead of crashing on a bad value it records a problem; the importer then rejects the record.
 * Harmless, unambiguous problems (a number written as a string, "3") are fixed and noted instead.
 */
class RecordReader {

    private final JsonNode node;
    private final List<String> problems = new ArrayList<>();
    private final List<String> notes = new ArrayList<>();

    RecordReader(JsonNode node) {
        this.node = node;
    }

    List<String> problems() {
        return problems;
    }

    List<String> notes() {
        return notes;
    }

    boolean isValid() {
        return problems.isEmpty();
    }

    /** A text field that must be present and not blank. */
    String requiredText(String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull() || !value.isString() || value.stringValue().isBlank()) {
            problems.add("'" + field + "' is missing or empty");
            return null;
        }
        return value.stringValue().trim();
    }

    /** A text field that may be null. */
    String optionalText(String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        if (!value.isString()) {
            problems.add("'" + field + "' must be text but was " + value);
            return null;
        }
        return value.stringValue().isBlank() ? null : value.stringValue().trim();
    }

    /** A whole number that must be at least 1. Accepts a number written as text ("3") and notes it. */
    Integer requiredPositiveInt(String field) {
        JsonNode value = node.get(field);
        Integer result = null;
        if (value != null && value.isIntegralNumber()) {
            result = value.intValue();
        } else if (value != null && value.isString() && value.stringValue().trim().matches("\\d+")) {
            result = Integer.parseInt(value.stringValue().trim());
            notes.add("'" + field + "' was the text \"" + value.stringValue() + "\"; read it as the number " + result);
        }
        if (result == null || result < 1) {
            problems.add("'" + field + "' must be a whole number of at least 1 but was " + value);
            return null;
        }
        return result;
    }

    /** A number that may be null but must not be negative. Accepts a number written as text. */
    BigDecimal optionalNonNegativeDecimal(String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        BigDecimal result = null;
        if (value.isNumber()) {
            result = value.decimalValue();
        } else if (value.isString() && value.stringValue().trim().matches("\\d+(\\.\\d+)?")) {
            result = new BigDecimal(value.stringValue().trim());
            notes.add("'" + field + "' was the text \"" + value.stringValue() + "\"; read it as the number " + result);
        }
        if (result == null || result.signum() < 0) {
            problems.add("'" + field + "' must be a number of at least 0 but was " + value);
            return null;
        }
        return result;
    }

    Boolean requiredBoolean(String field) {
        JsonNode value = node.get(field);
        if (value == null || !value.isBoolean()) {
            problems.add("'" + field + "' must be true or false but was " + value);
            return null;
        }
        return value.booleanValue();
    }

    RecordReader child(String field) {
        JsonNode value = node.get(field);
        if (value == null || !value.isObject()) {
            problems.add("'" + field + "' must be an object but was " + value);
            return new RecordReader(tools.jackson.databind.node.JsonNodeFactory.instance.objectNode());
        }
        return new RecordReader(value);
    }
}
