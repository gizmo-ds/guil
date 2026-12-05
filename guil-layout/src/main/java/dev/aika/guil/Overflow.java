package dev.aika.guil;

/**
 * Overflow behavior along a single axis.
 */
public enum Overflow {
    /**
     * Content may overflow and contributes to parent content size; automatic min-size is content-based.
     */
    VISIBLE,
    /**
     * Content is clipped without forming a scroll container; automatic min-size remains content-based.
     */
    CLIP,
    /**
     * Forms a scroll container; automatic min-size is 0.
     */
    HIDDEN,
    /**
     * Forms a scroll container and reserves scrollbar gutter space; automatic min-size is 0.
     */
    SCROLL
}
