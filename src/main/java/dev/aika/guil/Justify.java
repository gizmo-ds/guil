package dev.aika.guil;

/**
 * Content distribution and alignment values for {@code justifyContent} and {@code alignContent}.
 */
public enum Justify {
    /**
     * Uses the algorithm default content alignment.
     */
    AUTO,
    /**
     * Packs items toward the start of the axis.
     */
    START,
    /**
     * Packs items toward the end of the axis.
     */
    END,
    /**
     * Packs items toward the flex-relative start of the axis.
     */
    FLEX_START,
    /**
     * Packs items toward the flex-relative end of the axis.
     */
    FLEX_END,
    /**
     * Centers items along the axis.
     */
    CENTER,
    /**
     * Stretches lines or tracks to fill the container.
     */
    STRETCH,
    /**
     * Distributes space evenly between items with no space at the edges.
     */
    SPACE_BETWEEN,
    /**
     * Distributes space evenly with half-sized space at the edges.
     */
    SPACE_AROUND,
    /**
     * Distributes space evenly between items and at the edges.
     */
    SPACE_EVENLY,
    /**
     * Safe start alignment, falling back to start on overflow.
     */
    SAFE_START,
    /**
     * Safe end alignment, falling back to start on overflow.
     */
    SAFE_END,
    /**
     * Safe flex-start alignment, falling back to start on overflow.
     */
    SAFE_FLEX_START,
    /**
     * Safe flex-end alignment, falling back to start on overflow.
     */
    SAFE_FLEX_END,
    /**
     * Safe center alignment, falling back to start on overflow.
     */
    SAFE_CENTER
}
