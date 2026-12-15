package dev.aika.guil.ui;

/** Horizontal alignment of a text node, either logical (relative to layout direction) or physical. */
public enum TextHorizontalAlign {
    /** Left in LTR, right in RTL. */
    START,
    CENTER,
    /** Right in LTR, left in RTL. */
    END,
    /** Always left, regardless of layout direction. */
    LEFT,
    /** Always right, regardless of layout direction. */
    RIGHT;

    /** Adapts the alignment to the left-to-right convention used by host painters ({@link #START}, {@link #CENTER}, or {@link #END}). */
    TextHorizontalAlign physical(boolean rtl) {
        return switch (this) {
            case LEFT -> START;
            case RIGHT -> END;
            case CENTER -> CENTER;
            case START -> rtl ? END : START;
            case END -> rtl ? START : END;
        };
    }

    int offset(int spare, boolean rtl) {
        // Keep the leading edge visible when a right-aligned RTL line overflows.
        if (spare < 0 && rtl && (this == START || this == RIGHT)) return spare;
        return switch (physical(rtl)) {
            case START -> 0;
            case CENTER -> Math.max(0, spare) / 2;
            case END -> Math.max(0, spare);
            default -> throw new AssertionError();
        };
    }
}
