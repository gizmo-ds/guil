package dev.aika.guil;

/** Positioning mode of a node. */
public enum Position {
    /** In normal flow, with offsets from the inset properties. */
    RELATIVE,
    /** Taken out of normal flow and positioned by its containing block. */
    ABSOLUTE,
    /** In normal flow, ignoring inset properties. The default. */
    STATIC,
    /** In normal flow and a containing block for absolute descendants. Insets are scroll thresholds. */
    STICKY,
    /** Taken out of normal flow and positioned against the viewport. */
    FIXED;

    /** Whether the node is sized and positioned outside normal flow. */
    public boolean isOutOfFlow() {
        return this == ABSOLUTE || this == FIXED;
    }
}
