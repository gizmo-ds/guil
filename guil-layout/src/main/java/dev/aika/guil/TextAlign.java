package dev.aika.guil;

/**
 * Legacy block text alignment behavior (e.g. {@code -webkit-center}).
 */
public enum TextAlign {
    /**
     * Default block alignment.
     */
    AUTO,
    /**
     * Aligns block children to the left.
     */
    LEGACY_LEFT,
    /**
     * Aligns block children to the right.
     */
    LEGACY_RIGHT,
    /**
     * Centers block children.
     */
    LEGACY_CENTER
}
