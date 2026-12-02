package dev.aika.guil;

/**
 * Item alignment values for {@code alignItems}, {@code alignSelf}, {@code justifyItems}, and {@code justifySelf}.
 */
public enum Align {
    /**
     * Inherits parent alignment (valid for {@code alignSelf} / {@code justifySelf} and clearing container overrides).
     */
    AUTO,
    /**
     * Aligns toward the start of the axis.
     */
    START,
    /**
     * Aligns toward the end of the axis.
     */
    END,
    /**
     * Aligns toward the flex-relative start of the axis.
     */
    FLEX_START,
    /**
     * Aligns toward the flex-relative end of the axis.
     */
    FLEX_END,
    /**
     * Centers along the axis.
     */
    CENTER,
    /**
     * Aligns baselines.
     */
    BASELINE,
    /**
     * Stretches to fill the alignment container.
     */
    STRETCH,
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
