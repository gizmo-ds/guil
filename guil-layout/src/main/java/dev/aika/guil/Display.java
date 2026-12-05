package dev.aika.guil;

/**
 * Layout strategy used for a node and its children.
 */
public enum Display {
    /**
     * Flexbox layout.
     */
    FLEX,
    /**
     * CSS Grid layout.
     */
    GRID,
    /**
     * Block layout.
     */
    BLOCK,
    /**
     * Node and its descendants are hidden and generate no boxes.
     */
    NONE
}
