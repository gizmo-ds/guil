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
        var offset = style.property("text-shadow", GcssTypography.Shadow.class);
        if (style.textShadow() != null) shadow = style.textShadow();
        if (positions == null) {
            glyphs(canvas, span, x, y, color, shadow, offset, scale);
        } else {
            for (int i = 0; i < positions.count; i++) {
                glyphs(canvas, positions.spans[i], x + positions.offsets[i], y, color, shadow, offset, scale);
            }
        }
        Integer lines = style.property("text-decoration-line", Integer.class);
        if (lines == null || lines == 0 || width <= 0) return;
        Object ink = style.property("text-decoration-color", Object.class);
        if (ink instanceof Integer custom) color = custom;
        Float thickness = style.property("text-decoration-thickness", Float.class);
        int pen = Math.max(1, Math.round((thickness == null ? 1 : thickness) / scale));
        String pattern = style.property("text-decoration-style", String.class);
        if ((lines & 1) != 0) decorate(canvas, x, y + height - pen, width, pen, color, pattern, -1);
        if ((lines & 2) != 0) decorate(canvas, x, y + (height - pen) / 2, width, pen, color, pattern, -1);
        if ((lines & 4) != 0) decorate(canvas, x, y, width, pen, color, pattern, 1);
    }

    private static void decorate(PaintCanvas canvas, int x, int y, int width, int pen, int color, String pattern, int inward) {
        if (pattern == null || pattern.equals("solid")) {
            canvas.fillRect(x, y, x + width, y + pen, color);
        } else if (pattern.equals("double")) {
            canvas.fillRect(x, y, x + width, y + pen, color);
            int other = y + inward * 2 * pen;
            canvas.fillRect(x, other, x + width, other + pen, color);
        } else if (pattern.equals("wavy") && width > pen) {
            wave(canvas, x, y + inward * pen, width, pen, color);
        } else {
            long dash = pattern.equals("dashed") ? 3L * pen : pen;
            for (long start = 0; start < width; start += dash + pen) {
                canvas.fillRect(x + (int) start, y, x + (int) Math.min(width, start + dash), y + pen, color);
            }
        }
    }

    // Eight samples per period. Bound scratch space even for a very long unwrapped line.
    private static final double[] WAVE = {0, .7071, 1, .7071, 0, -.7071, -1, -.7071};
    private static final ThreadLocal<double[]> POINTS = new ThreadLocal<>();

    private static void wave(PaintCanvas canvas, int x, int y, int width, int pen, int color) {
        double[] points = POINTS.get();
        if (points == null) points = new double[1024];
        else POINTS.set(null); // A host may re-enter painting while it borrows the array.
        try {
            while (width > 0) {
                int length = (int) Math.min(width, (points.length / 2L) * pen);
                int count = 1 + (length - 1) / pen;
                if (count == 1) {
                    canvas.fillRect(x, y, x + length, y + pen, color);
                    break;
                }
                // Inset the endpoints by the square brush footprint, including even widths.
                for (int i = 0; i < count; i++) {
                    points[2 * i] = x + pen / 2 + Math.min(i * pen, length - pen);
                    points[2 * i + 1] = y + pen / 2 + pen * WAVE[i % WAVE.length];
                }
                canvas.strokePolyline(points, count, pen, color);
                x += length;
                width -= length;
            }
        } finally {
            POINTS.set(points);
        }
    }

    private static void glyphs(PaintCanvas canvas, TextSpan span, int x, int y, int color, boolean shadow,
                               GcssTypography.Shadow offset, float scale) {
        if (offset != null) {
            int left = x + Math.round(offset.x() / scale), top = y + Math.round(offset.y() / scale);
            int ink = offset.color() == null ? color : offset.color();
            drawRun(canvas, span.withColor(ink), left, top, ink, false);
        }
        drawRun(canvas, span, x, y, color, shadow);
    }

    private static void drawRun(PaintCanvas canvas, TextSpan span, int x, int y, int color, boolean shadow) {
        if (span.isPlain()) canvas.drawText(span.text(), x, y, color, shadow);
        else canvas.drawSpan(span, x, y, color, shadow);
    }
}
