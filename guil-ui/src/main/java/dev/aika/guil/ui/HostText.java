package dev.aika.guil.ui;

import dev.aika.guil.Size;

/**
 * Opaque native content such as a translated label. For GCSS-addressable runs and source hit
 * testing use {@link Ui#hostText(InlineContent, HostTextLayoutEngine)} instead.
 */
public non-sealed interface HostText extends TextContent {
    /** Measures this text. The width is infinite when wrapping is disabled or unconstrained. */
    Size measure(float maxWidth, boolean wrap);

    /**
     * Measures opaque native content with the same computed style available during paint through
     * {@code context.node().style()}. Font-size scaling, wrapping and alignment are already handled
     * by the node. Hosts with native font selection or shaping can apply the remaining typography here.
     */
    default Size measure(float maxWidth, boolean wrap, UiStyle style) {
        return measure(maxWidth, wrap);
    }

    /**
     * Paints this text within the content bounds. {@link HostTextNode} resolves alignment
     * before calling this method and passes only {@code START} (left), {@code CENTER},
     * or {@code END} (right), even in RTL layouts. For native text layout, the resolved
     * direction is available via {@code context.node().direction()}.
     */
    void paint(PaintContext context, UiRect contentBounds, boolean wrap, TextHorizontalAlign align);
}
