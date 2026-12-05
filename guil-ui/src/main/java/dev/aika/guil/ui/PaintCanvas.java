package dev.aika.guil.ui;

/** Integer logical-coordinate drawing primitives supplied by a host. */
public interface PaintCanvas {
    void fillRect(int left, int top, int right, int bottom, int argb);

    void drawText(String text, int x, int y, int argb);

    /**
     * Draws a single styled {@link TextSpan}. Hosts supporting bold/italic/underline/strikethrough
     * can override this method; the default implementation delegates to {@link #drawText}.
     */
    default void drawSpan(TextSpan span, int x, int y, int fallbackArgb) {
        drawText(span.text(), x, y, span.color() != null ? span.color() : fallbackArgb);
    }

    void pushClip(int left, int top, int right, int bottom);

    void popClip();
}
