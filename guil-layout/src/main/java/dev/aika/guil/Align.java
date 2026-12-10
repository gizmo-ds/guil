package dev.aika.guil;

/**
 * Item alignment along a cross or inline axis ({@code alignItems}, {@code alignSelf}, {@code justifyItems}, {@code justifySelf}).
 * {@code SAFE_*} variants fall back to start alignment when the item overflows its alignment container.
 */
public enum Align {
    /** Inherits parent alignment, or clears a container override. */
    AUTO,
    START,
    END,
    FLEX_START,
    FLEX_END,
    CENTER,
    BASELINE,
    STRETCH,
    SAFE_START,
    SAFE_END,
    SAFE_FLEX_START,
    SAFE_FLEX_END,
    SAFE_CENTER,
    SELF_START,
    SELF_END,
    SAFE_SELF_START,
    SAFE_SELF_END,
    UNSAFE_START,
    UNSAFE_END,
    UNSAFE_FLEX_START,
    UNSAFE_FLEX_END,
    UNSAFE_CENTER,
    UNSAFE_SELF_START,
    UNSAFE_SELF_END
}
