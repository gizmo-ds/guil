package dev.aika.guil;

import java.util.Objects;
import java.util.OptionalDouble;

/**
 * Input passed to a leaf node's {@link Measure} callback.
 *
 * @param knownWidth      known border-box width during size-only measurement, or empty during full layout
 * @param knownHeight     known border-box height during size-only measurement, or empty during full layout
 * @param availableWidth  available content-box width constraint
 * @param availableHeight available content-box height constraint
 */
public record MeasureInput(
    OptionalDouble knownWidth,
    OptionalDouble knownHeight,
    AvailableSpace availableWidth,
    AvailableSpace availableHeight
) {
    /**
     * Validates non-null fields.
     */
    public MeasureInput {
        Objects.requireNonNull(knownWidth, "knownWidth must not be null");
        Objects.requireNonNull(knownHeight, "knownHeight must not be null");
        Objects.requireNonNull(availableWidth, "availableWidth must not be null");
        Objects.requireNonNull(availableHeight, "availableHeight must not be null");
    }

    /**
     * Returns {@link #knownWidth()} as a {@code float} if present, otherwise {@code fallback}.
     *
     * @param fallback fallback width in pixels
     * @return known width or {@code fallback}
     */
    public float knownWidthOr(float fallback) {
        return knownWidth.isPresent() ? (float) knownWidth.getAsDouble() : fallback;
    }

    /**
     * Returns {@link #knownHeight()} as a {@code float} if present, otherwise {@code fallback}.
     *
     * @param fallback fallback height in pixels
     * @return known height or {@code fallback}
     */
    public float knownHeightOr(float fallback) {
        return knownHeight.isPresent() ? (float) knownHeight.getAsDouble() : fallback;
    }

    /**
     * Resolves the effective width constraint: returns {@link #knownWidth()} if present,
     * else {@link #availableWidth()} if {@link AvailableSpace.Definite}, else {@code fallback}.
     *
     * @param fallback fallback width in pixels
     * @return resolved width constraint
     */
    public float resolvedWidthOr(float fallback) {
        if (knownWidth.isPresent()) {
            return (float) knownWidth.getAsDouble();
        }
        return availableWidth.orElse(fallback);
    }

    /**
     * Resolves the effective height constraint: returns {@link #knownHeight()} if present,
     * else {@link #availableHeight()} if {@link AvailableSpace.Definite}, else {@code fallback}.
     *
     * @param fallback fallback height in pixels
     * @return resolved height constraint
     */
    public float resolvedHeightOr(float fallback) {
        if (knownHeight.isPresent()) {
            return (float) knownHeight.getAsDouble();
        }
        return availableHeight.orElse(fallback);
    }
}
