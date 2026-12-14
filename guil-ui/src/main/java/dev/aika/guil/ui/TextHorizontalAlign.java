package dev.aika.guil.ui;

/** Horizontal alignment relative to the text node's resolved layout direction. */
public enum TextHorizontalAlign {
    /** Left in LTR, right in RTL. */
    START,
    CENTER,
    /** Right in LTR, left in RTL. */
    END;

    /** Adapts the logical alignment to the left-to-right convention used by host painters. */
    TextHorizontalAlign physical(boolean rtl) {
        if (!rtl || this == CENTER) return this;
        return this == START ? END : START;
    }

    int offset(int spare, boolean rtl) {
        // Keep the leading edge visible when a right-aligned RTL line overflows.
        if (spare < 0 && rtl && this == START) return spare;
        return switch (physical(rtl)) {
            case START -> 0;
            case CENTER -> Math.max(0, spare) / 2;
            case END -> Math.max(0, spare);
        };
    }
}
