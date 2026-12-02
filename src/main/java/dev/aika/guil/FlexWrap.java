package dev.aika.guil;

/**
 * Line wrapping behavior for a Flexbox container.
 */
public enum FlexWrap {
    /**
     * Single line; items do not wrap.
     */
    NO_WRAP,
    /**
     * Items wrap onto additional lines in the cross-axis direction.
     */
    WRAP,
    /**
     * Items wrap onto additional lines in the reverse cross-axis direction.
     */
    WRAP_REVERSE
}
