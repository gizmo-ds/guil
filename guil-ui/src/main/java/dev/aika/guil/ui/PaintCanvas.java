package dev.aika.guil.ui;

/** Integer logical-coordinate drawing primitives supplied by a host. */
public interface PaintCanvas {
    /** Returns this canvas as a host-specific backend when it implements the requested type. */
    default <T> T unwrap(Class<T> type) {
        return type.isInstance(this) ? type.cast(this) : null;
    }

    void fillRect(int left, int top, int right, int bottom, int argb);

    void drawText(String text, int x, int y, int argb);

    /** Draws text with an optional host-native shadow; legacy canvases retain their old behavior. */
    default void drawText(String text, int x, int y, int argb, boolean shadow) {
        drawText(text, x, y, argb);
    }

    /**
     * Draws a single styled {@link TextSpan}. Hosts supporting bold/italic/underline/strikethrough
     * can override this method; the default implementation delegates to {@link #drawText}.
     */
    default void drawSpan(TextSpan span, int x, int y, int fallbackArgb) {
        drawText(span.text(), x, y, span.color() != null ? span.color() : fallbackArgb);
    }

    /** Draws a styled span with an optional host-native shadow. */
    default void drawSpan(TextSpan span, int x, int y, int fallbackArgb, boolean shadow) {
        drawSpan(span, x, y, fallbackArgb);
    }

    void pushClip(int left, int top, int right, int bottom);

    void popClip();
}
