package com.revio.diff;

public enum OrderMode {
    /** Default: code a change depends on is shown before the code that uses it; riskier first among equals. */
    DEPENDENCY,
    RISK,
    ALPHABETICAL;

    public static OrderMode parse(String s) {
        if (s == null || s.isBlank()) {
            return DEPENDENCY;
        }
        try {
            return OrderMode.valueOf(s.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("order must be one of DEPENDENCY, RISK, ALPHABETICAL");
        }
    }
}
