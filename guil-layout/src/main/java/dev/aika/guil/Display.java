package dev.aika.guil;

/** Layout mode of a node. {@link #NONE} excludes the node and its subtree from layout. */
public enum Display {
    FLEX,
    GRID,
    BLOCK,
    NONE,
    /** Block layout with its own block formatting context. */
    FLOW_ROOT
}
