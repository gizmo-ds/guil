package dev.aika.guil;

import java.util.Objects;
import java.util.OptionalDouble;

/**
 * Constraints passed to {@link Measure}: optional {@code knownWidth}/{@code knownHeight} overrides
 * and {@code availableWidth}/{@code availableHeight} content-box space limits.
 */
public record MeasureInput(
    OptionalDouble knownWidth,
    OptionalDouble knownHeight,
    AvailableSpace availableWidth,
    AvailableSpace availableHeight
) {
    public MeasureInput {
        Objects.requireNonNull(knownWidth, "knownWidth must not be null");
        Objects.requireNonNull(knownHeight, "knownHeight must not be null");
        Objects.requireNonNull(availableWidth, "availableWidth must not be null");
        Objects.requireNonNull(availableHeight, "availableHeight must not be null");
    }

    public float knownWidthOr(float fallback) {
        return knownWidth.isPresent() ? (float) knownWidth.getAsDouble() : fallback;
    }

    public float knownHeightOr(float fallback) {
        return knownHeight.isPresent() ? (float) knownHeight.getAsDouble() : fallback;
    }

    /** Returns {@code knownWidth} if present, else a definite {@code availableWidth}, else {@code fallback}. */
    public float resolvedWidthOr(float fallback) {
        if (knownWidth.isPresent()) {
            return (float) knownWidth.getAsDouble();
        }
        return availableWidth.orElse(fallback);
    }

    /** Returns {@code knownHeight} if present, else a definite {@code availableHeight}, else {@code fallback}. */
    public float resolvedHeightOr(float fallback) {
        if (knownHeight.isPresent()) {
            return (float) knownHeight.getAsDouble();
        }
        return availableHeight.orElse(fallback);
    }
}
