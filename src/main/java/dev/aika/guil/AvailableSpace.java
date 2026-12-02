package dev.aika.guil;

/**
 * Available space constraint along a single axis during layout computation.
 */
public sealed interface AvailableSpace permits AvailableSpace.Definite, AvailableSpace.Intrinsic {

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
