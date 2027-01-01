package dev.aika.guil.ui;

import dev.aika.guil.Length;

import static dev.aika.guil.ui.GcssBox.*;

/** Box decorations using only clipped half-open fills, in the node's local coordinate system. */
final class BoxPainter {
    private BoxPainter() { }

    static void paint(PaintContext context, UiStyle style, UiRect bounds, UiRect visible, Integer background) {
        paint(context, style, bounds, visible, background, null);
    }

    static void paint(PaintContext context, UiStyle style, UiRect bounds, UiRect visible, Integer background,
                      UiRect partClip) {
        if (bounds.isEmpty() || visible.isEmpty()) return;
        int current = style.textColor() != null ? style.textColor() : context.textColor();
        int fill = style.property("background-color", Boolean.class) == Boolean.TRUE ? current : background == null ? 0 : background;
        Background image = style.property("background-image", Background.class);
        Shadows shadows = style.property("box-shadow", Shadows.class);
        Line outline = style.property("outline-style", Line.class);
        boolean hasOutline = outline != null && !outline.hidden();
        boolean hasShadows = shadows != null && !shadows.layers().isEmpty();
        var layout = style.layoutStyle();
        boolean hasWidths = layout.borderTop() != Length.ZERO || layout.borderLeft() != Length.ZERO
            || layout.borderBottom() != Length.ZERO || layout.borderRight() != Length.ZERO;
        Stroke border = hasWidths ? border(style, current) : null;
        if (border == null && !hasOutline && !hasShadows && (image == null || image.layers().isEmpty())) {
            if ((fill >>> 24) == 0) return;
            if (!hasRadius(style)) {
                context.canvas().fillRect(visible.left(), visible.top(), visible.right(), visible.bottom(), fill);
                return;
            }
        }
        PaintCanvas canvas = context.canvas();
        BoxShape box = BoxShape.of(style, bounds);
        boolean ownBox = partClip == null && style == context.node().style() && bounds.equals(context.bounds());
        UiRect clip = visible;
        if (hasOutline || hasShadows) {
            clip = partClip != null ? partClip : ownBox ? context.node().geometry.localClip(context.node().screenClip) : context.visibleBounds();
        }
        if (hasShadows) shadows(canvas, box, clip, shadows, false, current);
        if ((fill >>> 24) != 0) background(canvas, box, visible, fill);
        if (image != null) {
            for (int i = image.layers().size() - 1; i >= 0; i--) image.layers().get(i).paint(canvas, box, visible, current);
        }
        if (border != null || hasShadows) {
            // Even an unpainted border insets the shadow's clipping box.
            Edges widths = Edges.ZERO;
            if (hasWidths && ownBox) {
                var edges = context.node().layoutSnapshot().border();
                widths = new Edges(Math.round(edges.top()), Math.round(edges.right()), Math.round(edges.bottom()), Math.round(edges.left()));
            } else if (hasWidths) {
                widths = new Edges(width(layout.borderTop(), bounds), width(layout.borderRight(), bounds),
                    width(layout.borderBottom(), bounds), width(layout.borderLeft(), bounds));
            }
            BoxShape inner = widths.inset(box);
            if (hasShadows) shadows(canvas, inner, visible, shadows, true, current);
            if (border != null && !widths.empty()) stroke(canvas, box, inner, visible, widths, border);
        }
        if (hasOutline) {
            int width = outlineWidth(style);
            if (width == 0) return;
            int gap = outlineOffset(style);
            Ink ink = style.property("outline-color", Ink.class);
            Pen pen = new Pen(outline, ink == null ? current : ink.resolve(current));
            stroke(canvas, box.expand(gap + width), box.expand(gap), clip, new Edges(width, width, width, width),
                new Stroke(pen, pen, pen, pen));
        }
    }

    /** The bounds grown to cover outer shadows and the outline, or the same instance if neither extends past them. */
    static UiRect overflow(UiStyle style, UiRect bounds) {
        int left = bounds.left(), top = bounds.top(), right = bounds.right(), bottom = bounds.bottom();
        Shadows shadows = style.property("box-shadow", Shadows.class);
        if (shadows != null) {
            for (Shadow shadow : shadows.layers()) {
                if (shadow.inset()) continue;
                int grow = shadow.spread() + shadow.blur();
                left = Math.min(left, bounds.left() + shadow.x() - grow);
                top = Math.min(top, bounds.top() + shadow.y() - grow);
                right = Math.max(right, bounds.right() + shadow.x() + grow);
                bottom = Math.max(bottom, bounds.bottom() + shadow.y() + grow);
            }
        }
        Line outline = style.property("outline-style", Line.class);
        if (outline != null && !outline.hidden()) {
            int grow = outlineWidth(style) + outlineOffset(style);
            left = Math.min(left, bounds.left() - grow);
            top = Math.min(top, bounds.top() - grow);
            right = Math.max(right, bounds.right() + grow);
            bottom = Math.max(bottom, bounds.bottom() + grow);
        }
        UiRect area = new UiRect(left, top, right, bottom);
        return area.equals(bounds) ? bounds : area;
    }

    private static int outlineWidth(UiStyle style) {
        Length value = style.property("outline-width", Length.class);
        return Math.round((value == null ? MEDIUM : value).pixels());
    }

    private static int outlineOffset(UiStyle style) {
        Length offset = style.property("outline-offset", Length.class);
        return offset == null ? 0 : Math.round(offset.pixels());
    }

    private static boolean hasRadius(UiStyle style) {
        for (int i = 0; i < 4; i++) if (style.property(RADII.get(i), Radius.class) != null) return true;
        return false;
    }

    private static int width(Length value, UiRect bounds) {
        return Math.max(0, (int) Math.round(BoxShape.resolve(value, bounds.width())));
    }

    private static void background(PaintCanvas canvas, BoxShape shape, UiRect clip, int color) {
        if (!shape.rounded()) {
            canvas.fillRect(clip.left(), clip.top(), clip.right(), clip.bottom(), color);
            return;
        }
        double radius = shape.uniformRadius();
        if (radius != 0) {
            rounded(canvas, shape.bounds(), clip, radius, 0, color);
            return;
        }
        for (int y = clip.top(); y < clip.bottom(); y++) {
            span(canvas, Math.max(clip.left(), shape.left(y)), Math.min(clip.right(), shape.right(y)), y, color);
        }
    }

    /** Uses the canvas primitive so hosts can draw it natively. A zero width fills the shape. */
    private static void rounded(PaintCanvas canvas, UiRect b, UiRect clip, double radius, int width, int color) {
        clip = clip.intersect(b);
        if (clip.isEmpty()) return;
        boolean clipped = !clip.equals(b);
        int top = b.top();
        int bottom = b.bottom();
        if (clipped) {
            // Crop hidden rows of long boxes, keeping moved corners and edges outside the clip.
            int end = Math.max((int) Math.ceil(radius), width);
            top = Math.max(top, Math.min(clip.top(), b.bottom() - end) - end);
            bottom = Math.min(bottom, Math.max(clip.bottom(), b.top() + end) + end);
            canvas.pushClip(clip.left(), clip.top(), clip.right(), clip.bottom());
        }
        try {
            if (width == 0) canvas.fillRoundedRect(b.left(), top, b.right(), bottom, radius, color);
            else canvas.strokeRoundedRect(b.left(), top, b.right(), bottom, radius, width, color);
        } finally {
            if (clipped) canvas.popClip();
        }
    }

    private static void span(PaintCanvas canvas, int l, int r, int y, int color) {
        if (l < r && (color >>> 24) != 0) canvas.fillRect(l, y, r, y + 1, color);
    }

    private record Edges(int top, int right, int bottom, int left) {
        static final Edges ZERO = new Edges(0, 0, 0, 0);
        boolean empty() { return (top | right | bottom | left) == 0; }
        BoxShape inset(BoxShape shape) { return shape.inset(top, right, bottom, left); }
    }

    private static Stroke border(UiStyle style, int current) {
        Pen top = edge(style, 0, current), right = edge(style, 1, current);
        Pen bottom = edge(style, 2, current), left = edge(style, 3, current);
        if (!top.visible() && !right.visible() && !bottom.visible() && !left.visible()) return null;
        return new Stroke(top, right, bottom, left);
    }

    private static Pen edge(UiStyle style, int i, int current) {
        Line line = style.property(STYLES.get(i), Line.class);
        Ink color = style.property(COLORS.get(i), Ink.class);
        Integer fallback = style.borderColor();
        if (line == null && color == null && fallback == null) return Pen.NONE;
        return new Pen(line == null ? Line.SOLID : line,
            color != null ? color.resolve(current) : fallback != null ? fallback : current);
    }

    private record Pen(Line line, int color) {
        static final Pen NONE = new Pen(Line.NONE, 0);

        boolean visible() { return !line.hidden() && (color >>> 24) != 0; }
        boolean layered() { return line == Line.DOUBLE || line == Line.GROOVE || line == Line.RIDGE; }

        int cut(int width, int band) {
            if (line == Line.DOUBLE && width >= 3) {
                int third = Math.round(width / 3f);
                return band == 0 ? third : width - third;
            }
            if (line == Line.GROOVE || line == Line.RIDGE) return band == 0 ? (width + 1) / 2 : width;
            return width;
        }

        int shade(boolean leading, int band, int width) {
            if (!visible() || line == Line.DOUBLE && width >= 3 && band == 1) return 0;
            boolean dark = switch (line) {
                case INSET -> leading;
                case OUTSET -> !leading;
                case GROOVE -> leading == (band == 0);
                case RIDGE -> leading != (band == 0);
                default -> false;
            };
            return dark ? (color & 0xff000000) | ((color & 0xfefefe) >>> 1) : color;
        }
    }

    private record Stroke(Pen top, Pen right, Pen bottom, Pen left) {
        Edges cut(Edges w, int band) {
            return new Edges(top.cut(w.top, band), right.cut(w.right, band), bottom.cut(w.bottom, band), left.cut(w.left, band));
        }
    }

    private static void stroke(PaintCanvas canvas, BoxShape outer, BoxShape inner, UiRect clip, Edges w, Stroke stroke) {
        UiRect b = outer.bounds();
        if (b.isEmpty() || clip.isEmpty()) return;
        Pen top = stroke.top;
        boolean uniform = top.line == Line.SOLID
            && top.equals(stroke.left) && top.equals(stroke.right) && top.equals(stroke.bottom);
        double radius = outer.uniformRadius();
        if (uniform && radius != 0 && w.top > 0 && w.top == w.right && w.top == w.bottom && w.top == w.left) {
            rounded(canvas, b, clip, radius, w.top, top.color);
            return;
        }
        if (uniform && !outer.rounded() && top.color >>> 24 == 255) {
            UiNode.fillClipped(canvas, clip, b.left(), b.top(), b.right(), Math.min(b.bottom(), b.top() + w.top), top.color);
            UiNode.fillClipped(canvas, clip, b.left(), Math.max(b.top(), b.bottom() - w.bottom), b.right(), b.bottom(), top.color);
            UiNode.fillClipped(canvas, clip, b.left(), b.top(), Math.min(b.right(), b.left() + w.left), b.bottom(), top.color);
            UiNode.fillClipped(canvas, clip, Math.max(b.left(), b.right() - w.right), b.top(), b.right(), b.bottom(), top.color);
            return;
        }
        if (top.layered() || stroke.right.layered() || stroke.bottom.layered() || stroke.left.layered()) {
            BoxShape first = stroke.cut(w, 0).inset(outer);
            BoxShape second = stroke.cut(w, 1).inset(outer);
            band(canvas, outer, first, clip, w, stroke, 0);
            band(canvas, first, second, clip, w, stroke, 1);
            band(canvas, second, inner, clip, w, stroke, 2);
        } else band(canvas, outer, inner, clip, w, stroke, 0);
    }

    /** Divide each row at the four corner miters. Each pixel belongs to a single edge, even with translucent colors. */
    private static void band(PaintCanvas canvas, BoxShape outer, BoxShape inner, UiRect clip, Edges w, Stroke s, int band) {
        UiRect b = outer.bounds();
        UiRect hole = inner.bounds();
        if (b.isEmpty() || b.equals(hole)) return;
        int leftWidth = hole.left() - b.left();
        int rightWidth = b.right() - hole.right();
        int start = Math.max(b.top(), clip.top());
        int end = Math.min(b.bottom(), clip.bottom());
        for (int y = start; y < end; y++) {
            int l = Math.max(clip.left(), outer.left(y));
            int r = Math.min(clip.right(), outer.right(y));
            if (l >= r) continue;
            boolean top = y < hole.top();
            int leftEnd;
            int rightStart;
            if (top || y >= hole.bottom()) {
                double fraction = top ? (y + .5 - b.top()) / (hole.top() - b.top())
                    : (b.bottom() - y - .5) / (b.bottom() - hole.bottom());
                leftEnd = b.left() + (int) Math.round(leftWidth * fraction);
                rightStart = b.right() - (int) Math.round(rightWidth * fraction);
                horizontal(canvas, top ? s.top : s.bottom, Math.max(l, leftEnd), Math.min(r, rightStart), y,
                    b.left(), top ? w.top : w.bottom, top, band);
            } else {
                leftEnd = inner.left(y);
                rightStart = inner.right(y);
            }
            int leftStop = Math.min(r, leftEnd);
            int rightBegin = Math.max(l, Math.max(rightStart, leftEnd));
            // A single horizontal border still follows the corner arc where the vertical edge has zero width.
            if (leftWidth == 0 && l < leftStop || rightWidth == 0 && rightBegin < r) {
                boolean leading = y + .5 < b.top() + b.height() * .5;
                Pen pen = leading ? s.top : s.bottom;
                int width = leading ? w.top : w.bottom;
                if (leftWidth == 0) horizontal(canvas, pen, l, leftStop, y, b.left(), width, leading, band);
                if (rightWidth == 0) horizontal(canvas, pen, rightBegin, r, y, b.left(), width, leading, band);
            }
            if (leftWidth != 0) vertical(canvas, s.left, l, leftStop, y, b.top(), w.left, true, band);
            if (rightWidth != 0) vertical(canvas, s.right, rightBegin, r, y, b.top(), w.right, false, band);
        }
    }

    private static void horizontal(PaintCanvas canvas, Pen pen, int left, int right, int y, int origin,
                                   int width, boolean top, int band) {
        if (left >= right || width == 0) return;
        int color = pen.shade(top, band, width);
        if (pen.line != Line.DOTTED && pen.line != Line.DASHED) {
            span(canvas, left, right, y, color);
            return;
        }
        long dash = pen.line == Line.DOTTED ? width : 3L * width;
        for (long x = left - ((long) left - origin) % (2 * dash); x < right; x += 2 * dash) {
            span(canvas, (int) Math.max(left, x), (int) Math.min(right, x + dash), y, color);
        }
    }

    private static void vertical(PaintCanvas canvas, Pen pen, int left, int right, int y, int origin,
                                 int width, boolean leading, int band) {
        if (left >= right || width == 0) return;
        if (pen.line == Line.DOTTED || pen.line == Line.DASHED) {
            long dash = pen.line == Line.DOTTED ? width : 3L * width;
            if (((long) y - origin) % (2 * dash) >= dash) return;
        }
        span(canvas, left, right, y, pen.shade(leading, band, width));
    }

    private static void shadows(PaintCanvas canvas, BoxShape box, UiRect clip, Shadows shadows, boolean inset, int current) {
        if (inset) clip = box.bounds().intersect(clip);
        if (box.bounds().isEmpty() || clip.isEmpty()) return;
        boolean simple = !box.rounded() || box.uniformRadius() != 0;
        for (int i = shadows.layers().size() - 1; i >= 0; i--) {
            Shadow shadow = shadows.layers().get(i);
            if (shadow.inset() != inset || (!inset && shadow.x() == 0 && shadow.y() == 0 && shadow.blur() == 0 && shadow.spread() <= 0)) continue;
            int color = shadow.color().resolve(current);
            if ((color >>> 24) == 0) continue;
            if (simple) canvas.fillBoxShadow(clip, new BoxShadow(box, shadow, color));
            else shadow(canvas, box, clip, shadow, color);
        }
    }

    /** Approximate blur by a bounded number of non-overlapping smoothstep contours; never rasterize an offscreen bitmap. */
    static void shadow(PaintCanvas canvas, BoxShape box, UiRect clip, Shadow shadow, int color) {
        boolean inset = shadow.inset();
        BoxShape shifted = box.translate(shadow.x(), shadow.y());
        int spread = inset ? -shadow.spread() : shadow.spread();
        int blur = shadow.blur();
        int count = Math.min(24, blur) * 2;
        BoxShape previous = shifted.expand(spread - blur);
        if (!inset) shadowBand(canvas, previous, box, null, clip, color, false);
        for (int step = 1; step <= count; step++) {
            int expand = (int) Math.round(spread - (double) blur + 2.0 * blur * step / count);
            BoxShape next = shifted.expand(expand);
            double t = (step - .5) / count;
            double alpha = t * t * (3 - 2 * t);
            int opacity = (int) Math.round((color >>> 24) * (inset ? alpha : 1 - alpha));
            if (opacity != 0) shadowBand(canvas, next, previous, box, clip, (color & 0xffffff) | opacity << 24, inset);
            previous = next;
        }
        if (inset) shadowBand(canvas, box, previous, null, clip, color, true);
    }

    private static void shadowBand(PaintCanvas canvas, BoxShape outer, BoxShape hole, BoxShape mask,
                                   UiRect clip, int color, boolean inset) {
        int start = Math.max(clip.top(), outer.bounds().top());
        int end = Math.min(clip.bottom(), outer.bounds().bottom());
        for (int y = start; y < end; y++) {
            int left = Math.max(clip.left(), outer.left(y));
            int right = Math.min(clip.right(), outer.right(y));
            if (mask != null && inset) {
                if (!mask.covers(y)) continue;
                left = Math.max(left, mask.left(y));
                right = Math.min(right, mask.right(y));
            }
            if (left >= right) continue;
            if (hole.covers(y)) {
                shadowSpan(canvas, left, Math.min(right, hole.left(y)), y, color, inset ? null : mask);
                shadowSpan(canvas, Math.max(left, hole.right(y)), right, y, color, inset ? null : mask);
            } else shadowSpan(canvas, left, right, y, color, inset ? null : mask);
        }
    }

    private static void shadowSpan(PaintCanvas canvas, int left, int right, int y, int color, BoxShape knockout) {
        if (left >= right) return;
        if (knockout == null || !knockout.covers(y)) span(canvas, left, right, y, color);
        else {
            span(canvas, left, Math.min(right, knockout.left(y)), y, color);
            span(canvas, Math.max(left, knockout.right(y)), right, y, color);
        }
    }
}
