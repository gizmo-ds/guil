package dev.aika.guil.internal;

import dev.aika.guil.Length;

/**
 * Shared validation helpers for style properties.
 */
public final class StyleValidator {

    private StyleValidator() {
    }

    public static <T> T nonNull(T value, String name) {
        if (value == null) {
            throw new NullPointerException(name + " must not be null");
        }
        return value;
    }

    public static float requireFinite(float value, String name) {
        if (!Float.isFinite(value)) {
            throw new IllegalArgumentException(name + " must be finite: " + value);
        }
        return value == 0.0f ? 0.0f : value;
    }

    public static float requireNonNegativeFinite(float value, String name) {
        if (!Float.isFinite(value) || value < 0.0f) {
            throw new IllegalArgumentException(name + " must be finite and non-negative: " + value);
        }
        return value == 0.0f ? 0.0f : value;
    }

    public static float requirePositiveFinite(float value, String name) {
        if (!Float.isFinite(value) || value <= 0.0f) {
            throw new IllegalArgumentException(name + " must be finite and positive: " + value);
        }
        return value;
    }

    public static Length requireLengthAllowAutoNonNegative(Length value, String name) {
        requireLengthAllowAuto(value, name);
        return requireNonNegativeLength(value, name);
    }

    public static Length requireLengthAllowAuto(Length value, String name) {
        nonNull(value, name);
        if (value.isSizingKeyword()) {
            throw new IllegalArgumentException(name + " does not allow sizing keyword: " + value);
        }
        return value;
    }

    public static Length requireSize(Length value, String name) {
        nonNull(value, name);
        if (value.kind() == Length.Kind.CONTENT) {
            throw new IllegalArgumentException(name + " does not allow content");
        }
        return requireNonNegativeLength(value, name);
    }

    static Length requireNonNegativeLength(Length value, String name) {
        nonNull(value, name);
        if ((value.isPx() && value.pixels() < 0.0f) || (value.isPercent() && value.percent() < 0.0f)) {
            throw new IllegalArgumentException(name + " must be non-negative: " + value);
        }
        return value;
    }

    public static Length requireLengthNoAutoNonNegative(Length value, String name) {
        nonNull(value, name);
        if (value.isAuto()) {
            throw new IllegalArgumentException(name + " does not allow Length.auto()");
        }
        return requireLengthAllowAutoNonNegative(value, name);
    }
}
