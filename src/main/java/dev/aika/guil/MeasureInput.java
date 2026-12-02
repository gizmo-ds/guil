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
}
