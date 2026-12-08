package dev.aika.guil.ui;

import dev.aika.guil.Size;

/** Host-native text content that measures and paints using the host's active text implementation. */
public interface HostText {
    /** Measures this text. The width is infinite when wrapping is disabled or unconstrained. */
    Size measure(float maxWidth, boolean wrap);

    /** Paints this text within the content bounds using the requested wrapping and alignment. */
    void paint(PaintContext context, UiRect contentBounds, boolean wrap, TextHorizontalAlign align);
}
