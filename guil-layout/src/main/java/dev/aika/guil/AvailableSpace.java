package dev.aika.guil;

import java.util.OptionalDouble;

/**
 * Available space constraint along a single axis during layout computation.
 */
public sealed interface AvailableSpace permits AvailableSpace.Definite, AvailableSpace.Intrinsic {

    /**
     * Returns {@code true} if this constraint is a finite {@link Definite} pixel value.
     *
     * @return {@code true} when definite
     */
    default boolean isDefinite() {
        return this instanceof Definite;
    }

    /**
     * Returns the pixel value if this constraint is {@link Definite}, otherwise {@code fallback}.
     *
     * @param fallback fallback value when intrinsic
     * @return definite pixel value or {@code fallback}
     */
    default float orElse(float fallback) {
        return this instanceof Definite d ? d.value() : fallback;
    }

    /**
     * Returns the pixel value as an {@link OptionalDouble} if {@link Definite}, otherwise empty.
     *
     * @return optional pixel value
     */
    default OptionalDouble toOptional() {
        return this instanceof Definite d ? OptionalDouble.of(d.value()) : OptionalDouble.empty();
    }

    /**
     * A finite available space in pixels.
     *
     * @param value available space in pixels
     */
    record Definite(float value) implements AvailableSpace {
        /**
         * Validates that the value is finite.
         */
        public Definite {
            if (!Float.isFinite(value)) {
                throw new IllegalArgumentException("AvailableSpace.Definite value must be finite: " + value);
            }
        }
    }

    /**
     * Intrinsic sizing constraints.
     */
    enum Intrinsic implements AvailableSpace {
        /**
         * Minimum content constraint.
         */
        MIN_CONTENT,
        /**
         * Maximum content constraint.
         */
        MAX_CONTENT
    }

    /**
     * Creates a finite {@link Definite} available space.
     *
     * @param value finite pixel value
     * @return definite available space
     */
    static Definite available(float value) {
        return new Definite(value);
    }

    /**
     * Returns the minimum-content intrinsic constraint.
     *
     * @return {@link Intrinsic#MIN_CONTENT}
     */
    static Intrinsic minContent() {
        return Intrinsic.MIN_CONTENT;
    }

    /**
     * Returns the maximum-content intrinsic constraint.
     *
     * @return {@link Intrinsic#MAX_CONTENT}
     */
    static Intrinsic maxContent() {
        return Intrinsic.MAX_CONTENT;
    }
}
