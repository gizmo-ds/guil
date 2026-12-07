package dev.aika.guil;

/** Single-axis overflow mode. */
public enum Overflow {
    VISIBLE,
    /** Clips overflow without forming a scroll container; automatic min-size stays content-based. */
    CLIP,
    /** Forms a clipped scroll container; automatic min-size becomes {@code 0}. */
    HIDDEN,
    /** Forms a scroll container and reserves {@code scrollbarWidth} gutter space; automatic min-size becomes {@code 0}. */
    SCROLL
}
