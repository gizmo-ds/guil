package dev.aika.guil;

/**
 * Positioning strategy for a node.
 */
public enum Position {
    /**
     * Positioned in normal flow and optionally offset by inset.
     */
    RELATIVE,
    /**
     * Removed from normal flow and positioned relative to its containing block.
     */
    ABSOLUTE
}
