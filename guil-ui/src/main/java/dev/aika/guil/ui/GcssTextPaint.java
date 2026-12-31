package dev.aika.guil.ui;

import dev.aika.guil.Size;

/** Glyph and decoration operations in the same text-local coordinates as host measurement. */
final class GcssTextPaint {
    // TeaVM does not implement the Java regex grapheme matcher. Keep modifiers, marks,
    // joined glyphs and pairs of regional indicators together when adding letter spacing.
    private static int clusterEnd(String text, int start) {
        int first = text.codePointAt(start);
        int end = start + Character.charCount(first);
        boolean regional = first >= 0x1f1e6 && first <= 0x1f1ff;
        boolean join = false;
        while (end < text.length()) {
            int c = text.codePointAt(end);
            int type = Character.getType(c);
            if (!join && c != 0x200d && type != Character.NON_SPACING_MARK && type != Character.COMBINING_SPACING_MARK
                && type != Character.ENCLOSING_MARK && !(c >= 0x1f3fb && c <= 0x1f3ff)
                && !(regional && c >= 0x1f1e6 && c <= 0x1f1ff)) break;
            end += Character.charCount(c);
            join = c == 0x200d;
            regional = false;
        }
        return end;
    }

    private GcssTextPaint() { }

    /** Retained only for nonzero letter spacing: paint never asks the host to remeasure a cached line. */
    static final class Glyphs {
        private final TextSpan[] spans;
        private final int[] offsets;
        private int count;
        private final Size size;

        Glyphs(TextMeasurer measurer, TextSpan span, float spacing) {
            int bound = span.text().codePointCount(0, span.text().length());
            spans = new TextSpan[bound];
            offsets = new int[bound];
            size = measure(measurer, span, spacing, this);
        }

        Size size() { return size; }
    }

    static Size measure(TextMeasurer measurer, TextSpan span, float spacing) {
        return measure(measurer, span, spacing, null);
    }

    private static Size measure(TextMeasurer measurer, TextSpan span, float spacing, Glyphs glyphs) {
        if (span.text().isEmpty()) return UiNode.validateSize(measurer.measure(span), "TextMeasurer");
        float width = 0, height = 0;
        for (int start = 0; start < span.text().length();) {
            int end = clusterEnd(span.text(), start);
            TextSpan glyph = span.withText(span.text().substring(start, end));
            start = end;
            if (glyphs != null) {
                glyphs.spans[glyphs.count] = glyph;
                glyphs.offsets[glyphs.count++] = Math.round(width);
            }
            Size size = UiNode.validateSize(measurer.measure(glyph), "TextMeasurer");
            width += size.width() + spacing;
            height = Math.max(height, size.height());
        }
        return new Size(Math.max(0, width), height);
    }

    static void draw(PaintCanvas canvas, UiStyle style, TextSpan span, int x, int y, int width, int height,
                     int fallback, boolean shadow, float scale, Glyphs positions) {
        int color = span.color() == null ? fallback : span.color();
        var shadows = style.property("text-shadow", GcssTypography.Shadows.class);
        if (positions == null) {
            glyphs(canvas, span, x, y, color, shadow, shadows, scale);
        } else {
            for (int i = 0; i < positions.count; i++) {
                glyphs(canvas, positions.spans[i], x + positions.offsets[i], y, color, shadow, shadows, scale);
            }
        }
        Integer lines = style.property("text-decoration-line", Integer.class);
        if (lines == null || lines == 0) return;
        Object ink = style.property("text-decoration-color", Object.class);
        if (ink instanceof Integer custom) color = custom;
        String pattern = style.property("text-decoration-style", String.class);
        Float thickness = style.property("text-decoration-thickness", Float.class);
        int pen = Math.max(1, Math.round((thickness == null ? 1 : thickness) / scale));
        if ((lines & 1) != 0) decorate(canvas, x, y + height - pen, width, pen, color, pattern);
        if ((lines & 2) != 0) decorate(canvas, x, y + (height - pen) / 2, width, pen, color, pattern);
        if ((lines & 4) != 0) decorate(canvas, x, y, width, pen, color, pattern);
    }

    private static void glyphs(PaintCanvas canvas, TextSpan span, int x, int y, int color, boolean shadow,
                               GcssTypography.Shadows shadows, float scale) {
        if (shadows != null) {
            shadow = false;
            for (int i = shadows.layers().size() - 1; i >= 0; i--) {
                var layer = shadows.layers().get(i);
                int left = x + Math.round(layer.x() / scale), top = y + Math.round(layer.y() / scale);
                int ink = layer.color() == null ? color : layer.color();
                int blur = Math.round(layer.blur() / (2 * scale));
                if (blur == 0) drawRun(canvas, span.withColor(ink), left, top, ink, false);
                else {
                    // A separable 1:2:1 kernel keeps work bounded on canvases without text filters.
                    for (int row = -1; row <= 1; row++) {
                        for (int col = -1; col <= 1; col++) {
                            int alpha = (ink >>> 24) * (row == 0 ? 2 : 1) * (col == 0 ? 2 : 1) / 16;
                            if (alpha == 0) continue;
                            int tint = (ink & 0xffffff) | alpha << 24;
                            drawRun(canvas, span.withColor(tint), left + col * blur, top + row * blur, tint, false);
                        }
                    }
                }
            }
        }
        drawRun(canvas, span, x, y, color, shadow);
    }

    private static void drawRun(PaintCanvas canvas, TextSpan span, int x, int y, int color, boolean shadow) {
        if (span.isPlain()) canvas.drawText(span.text(), x, y, color, shadow);
        else canvas.drawSpan(span, x, y, color, shadow);
    }

    private static void decorate(PaintCanvas canvas, int x, int y, int width, int pen, int color, String pattern) {
        int end = x + width;
        if ("dotted".equals(pattern) || "dashed".equals(pattern) || "wavy".equals(pattern)) {
            boolean wave = pattern.equals("wavy");
            int dash = pattern.equals("dashed") ? 3 * pen : pen;
            int step = wave ? dash : dash + pen;
            int dy = 0;
            for (int left = x; left < end; left += step) {
                canvas.fillRect(left, y + dy, Math.min(end, left + dash), y + dy + pen, color);
                if (wave) dy = -pen - dy;
            }
        } else {
            canvas.fillRect(x, y, end, y + pen, color);
            if ("double".equals(pattern)) canvas.fillRect(x, y - 2 * pen, end, y - pen, color);
        }
    }
}
