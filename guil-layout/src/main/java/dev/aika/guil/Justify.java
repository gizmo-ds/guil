package dev.aika.guil;

/**
 * Content distribution along a main, block, or inline axis ({@code justifyContent}, {@code alignContent}).
 * {@code SAFE_*} variants fall back to start alignment on overflow.
 */
public enum Justify {
    AUTO,
    START,
    END,
    FLEX_START,
    FLEX_END,
    CENTER,
    STRETCH,
    SPACE_BETWEEN,
    SPACE_AROUND,
    SPACE_EVENLY,
    SAFE_START,
    SAFE_END,
    SAFE_FLEX_START,
    SAFE_FLEX_END,
    SAFE_CENTER
}
