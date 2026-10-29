package com.shah.codeagent.issue.domain;

public enum IssueSeverity {
    CRITICAL, HIGH, MEDIUM, LOW, INFO, UNKNOWN;

    public static IssueSeverity from(String value) {
        if (value == null) return UNKNOWN;
        return switch (value.trim().toLowerCase(java.util.Locale.ROOT)) {
            case "critical" -> CRITICAL;
            case "high", "error" -> HIGH;
            case "medium", "moderate", "warning" -> MEDIUM;
            case "low" -> LOW;
            case "info", "note" -> INFO;
            default -> UNKNOWN;
        };
    }
}
