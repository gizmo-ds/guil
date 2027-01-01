package dev.aika.guil.ui;

import dev.aika.guil.Display;
import dev.aika.guil.ui.BoxShape.Corner;

import java.util.ArrayList;

/** Joins solid selection spans in visual order, before clipping to the editor viewport. */
final class SelectionPainter {
    private static final Corner FLAT = new Corner(0, 0);
    private final ArrayList<UiRect> spans = new ArrayList<>();
    private final PaintCanvas canvas;
    private final UiRect clip;
    private final UiStyle style;
    private final int color;

    static SelectionPainter create(PaintContext context, UiRect clip) {
        UiNode owner = context.node();
        UiStyle style = owner.partStyle("selection");
        if (style == UiStyle.DEFAULT || !rounded(style) || owner.hasPartPainter(context.theme(), "selection")) return null;
        // Preserve the existing per-range paint contract for decorated or animated boxes.
        var image = style.property("background-image", GcssBox.Background.class);
        if (image != null && !image.layers().isEmpty() || style.declares("box-shadow") || style.declares("outline-style")
            || style.layoutStyle().display() == Display.NONE || "hidden".equals(style.property("visibility", String.class))
            || owner.gcss.partEffects != null && owner.gcss.partEffects.containsKey("selection")) return null;
        for (String side : GcssBox.STYLES) if (style.declares(side)) return null;
        return new SelectionPainter(context, clip, style);
    }

    private static boolean rounded(UiStyle style) {
        for (String key : GcssBox.RADII) {
            var radius = style.property(key, GcssBox.Radius.class);
            if (radius != null && (radius.x().pixels() > 0 || radius.x().percent() > 0)
                && (radius.y().pixels() > 0 || radius.y().percent() > 0)) return true;
        }
        return false;
    }

    private SelectionPainter(PaintContext context, UiRect clip, UiStyle style) {
        this.canvas = context.canvas();
        this.clip = clip;
        this.style = style;
        if (style.property("background-color", Boolean.class) == Boolean.TRUE) {
            color = style.textColor() != null ? style.textColor() : context.textColor();
        } else {
            color = style.backgroundColor() != null ? style.backgroundColor() : TextEditing.selectionColor(context);
        }
    }

    void add(int left, int top, int right, int bottom) {
        if (right <= left || top >= bottom) return;
        int last = spans.size() - 1;
        if (last >= 0) {
            UiRect previous = spans.get(last);
            if (previous.top() == top && previous.right() >= left) {
                spans.set(last, new UiRect(previous.left(), top, Math.max(previous.right(), right), bottom));
                return;
            }
        }
        spans.add(new UiRect(left, top, right, bottom));
    }

    void paint() {
        if ((color >>> 24) == 0) return;
        int above = 0, below = 0;
        for (int i = 0; i < spans.size(); i++) {
            UiRect span = spans.get(i);
            if (span.bottom() <= clip.top() || span.top() >= clip.bottom()) continue;
            above = advance(above, span.top() - span.height(), span.left());
            below = advance(below, span.bottom(), span.left());
            BoxShape box = BoxShape.of(style, span);
            int leftGap = i > 0 && spans.get(i - 1).top() == span.top()
                ? span.left() - spans.get(i - 1).right() : Integer.MAX_VALUE;
            int rightGap = i + 1 < spans.size() && spans.get(i + 1).top() == span.top()
                ? spans.get(i + 1).left() - span.right() : Integer.MAX_VALUE;
            UiRect top = overlap(above, span.top() - span.height(), span.right());
            UiRect bottom = overlap(below, span.bottom(), span.right());
            fill(new BoxShape(span,
                top == null ? box.tl() : bend(box.tl(), top.left() - span.left(), leftGap),
                top == null ? box.tr() : bend(box.tr(), span.right() - top.right(), rightGap),
                bottom == null ? box.br() : bend(box.br(), span.right() - bottom.right(), rightGap),
                bottom == null ? box.bl() : bend(box.bl(), bottom.left() - span.left(), leftGap)));
        }
    }

    // Both neighboring rows advance monotonically, including disjoint bidirectional runs.
    private int advance(int index, int y, int left) {
        while (index < spans.size()) {
            UiRect r = spans.get(index);
            if (r.top() > y || r.top() == y && r.right() > left) break;
            index++;
        }
        return index;
    }

    private UiRect overlap(int index, int y, int right) {
        if (index == spans.size()) return null;
        UiRect first = spans.get(index);
        if (first.top() != y || first.left() >= right) return null;
        UiRect last = first;
        while (++index < spans.size()) {
            UiRect next = spans.get(index);
            if (next.top() != y || next.left() >= right) break;
            last = next;
        }
        return first == last ? first : new UiRect(first.left(), y, last.right(), first.bottom());
    }

    // Negative horizontal indent rounds an inside corner outwards. Split short steps and gaps
    // between the two arcs so even translucent runs never cover a pixel twice.
    private static Corner bend(Corner corner, int step, int gap) {
        if (step == 0 || corner.x() == 0) return FLAT;
        double limit = step > 0 ? step : Math.min(-(double) step, gap);
        double scale = Math.min(1, limit / (2 * corner.x()));
        return new Corner(Math.copySign(corner.x() * scale, step), corner.y() * scale);
    }

    private void fill(BoxShape shape) {
        UiRect bounds = shape.bounds();
        int top = Math.max(bounds.top(), clip.top()), bottom = Math.min(bounds.bottom(), clip.bottom());
        int middle = bounds.top() + (int) Math.ceil(Math.max(shape.tl().y(), shape.tr().y()));
        int end = bounds.bottom() - (int) Math.ceil(Math.max(shape.bl().y(), shape.br().y()));
        for (int y = top; y < bottom;) {
            int next = y >= middle && y < end ? Math.min(end, bottom) : y + 1;
            UiNode.fillClipped(canvas, clip, shape.left(y), y, shape.right(y), next, color);
            y = next;
        }
    }
}
