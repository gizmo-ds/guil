package dev.aika.guil;

/**
 * Auto-placement flow algorithm for CSS Grid containers.
 */
public enum GridAutoFlow {
    /**
     * Places items row by row, leaving gaps when items do not fit.
     */
    ROW,
    /**
     * Places items column by column, leaving gaps when items do not fit.
     */
    COLUMN,
    /**
     * Places items row by row, packing smaller items into earlier gaps.
     */
    ROW_DENSE,
    /**
     * Places items column by column, packing smaller items into earlier gaps.
     */
    COLUMN_DENSE
}
