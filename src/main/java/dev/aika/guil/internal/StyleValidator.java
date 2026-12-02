package dev.aika.guil.internal;

import dev.aika.guil.Length;

import java.util.Objects;

/**
 * Shared validation helpers for style properties.
 */
public final class StyleValidator {

    private StyleValidator() {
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

    public static Length requireLengthAllowAutoAllowNegative(Length value, String name) {
        Objects.requireNonNull(value, name + " must not be null");
        return value;
    }

    public static Length requireLengthAllowAutoNonNegative(Length value, String name) {
        Objects.requireNonNull(value, name + " must not be null");
        if (value.isPx() && value.pixels() < 0.0f) {
            throw new IllegalArgumentException(name + " must be non-negative: " + value);
        }
        if (value.isPercent() && value.percent() < 0.0f) {
            throw new IllegalArgumentException(name + " must be non-negative: " + value);
        }
        return value;
    }

    public static Length requireLengthNoAutoNonNegative(Length value, String name) {
        Objects.requireNonNull(value, name + " must not be null");
        if (value.isAuto()) {
            throw new IllegalArgumentException(name + " does not allow Length.auto()");
        }
        return requireLengthAllowAutoNonNegative(value, name);
    }
}
