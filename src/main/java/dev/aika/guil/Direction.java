package dev.aika.guil;

/**
 * Writing and inline direction of a node.
 */
public enum Direction {
    /**
     * Inherits the resolved direction from the nearest ancestor with an explicit direction, defaulting to {@link #LTR}.
     */
    INHERIT,
    /**
     * Left-to-right direction.
     */
    LTR,
    /**
     * Right-to-left direction.
     */
    RTL
}
