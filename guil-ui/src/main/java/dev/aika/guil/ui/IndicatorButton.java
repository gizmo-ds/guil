package dev.aika.guil.ui;

import dev.aika.guil.Align;
import dev.aika.guil.Display;
import dev.aika.guil.Length;
import dev.aika.guil.Node;
import dev.aika.guil.Size;

import java.util.List;

/** A shrinkable label followed by a fixed slot painted in the button's interaction state. */
public abstract sealed class IndicatorButton extends Button permits Dropdown.Trigger, CycleButton.Trigger {
    private final String ltrGlyph;
    private final String rtlGlyph;
    private final UiNode slot;
    private String glyph;
    private Size glyphSize;
    private int appliedWidth;
    private boolean appliedEnd;

    IndicatorButton(String glyph) {
        this(glyph, TextNode.plain("", false).align(TextHorizontalAlign.CENTER).style(s -> s.minWidth(0)),
            new UiNode(Node.leaf().flexShrink(0), List.of(), false).inputEnabled(false));
    }

    private IndicatorButton(String glyph, TextNode label, UiNode slot) {
        super(new Node[]{label.layout, slot.layout}, List.of(label, slot), label, false);
        ltrGlyph = " " + glyph;
        rtlGlyph = glyph + " ";
        this.slot = slot;
    }

    /**
     * Unclipped indicator slot in the same untransformed space as {@link #bounds()}.
     * Returns {@link UiRect#EMPTY} before layout or when the theme hides the slot.
     */
    public final UiRect indicatorBounds() {
        return appliedWidth == 0 ? UiRect.EMPTY : slot.bounds();
    }

    abstract int indicatorWidth(UiMetrics metrics);
    abstract IndicatorLayout indicatorLayout(UiMetrics metrics);
    abstract CustomPainter indicatorPainter(UiTheme theme);

    @Override void onMount(UiRuntime owner) {
        onInvalidateTextMetrics();
        owner.trackThemeLayout(this);
    }

    @Override void onInvalidateTextMetrics() { glyphSize = null; }

    @Override void applyMetrics(UiMetrics metrics) {
        int width = indicatorWidth(metrics);
        boolean end = width != 0 && indicatorLayout(metrics) == IndicatorLayout.END;
        String text = isRtl() ? rtlGlyph : ltrGlyph;
        if (glyphSize != null && width == appliedWidth && end == appliedEnd && text.equals(glyph)) return;
        Size size = width == 0 ? Size.ZERO : validateSize(runtime.textMeasurer().measure(text), "TextMeasurer");
        if (end != appliedEnd) {
            UiNode label = children.get(0);
            label.applyStyle(label.style.toBuilder().flexGrow(end ? 1 : 0).build());
        }
        slot.applyStyle(slot.style.toBuilder().display(width == 0 ? Display.NONE : Display.FLEX)
            .width(width < 0 ? size.width() : width)
            .height(end ? Length.AUTO : Length.px(size.height()))
            .alignSelf(end ? Align.STRETCH : Align.AUTO).build());
        glyph = text;
        glyphSize = size;
        appliedWidth = width;
        appliedEnd = end;
    }

    @Override void paintOverlay(PaintContext context) {
        UiRect bounds = indicatorBounds();
        // PaintContext and the retained clip are both in local layout coordinates.
        UiRect clip = context.visibleBounds().intersect(slot.visibleBounds);
        if (clip.isEmpty()) return;
        PaintCanvas canvas = context.canvas();
        CustomPainter painter = indicatorPainter(context.theme());
        canvas.pushClip(clip.left(), clip.top(), clip.right(), clip.bottom());
        try {
            if (painter == null) {
                int x = bounds.left() + (bounds.width() - Math.round(glyphSize.width())) / 2;
                int y = bounds.top() + (bounds.height() - Math.round(glyphSize.height())) / 2;
                canvas.drawText(glyph, x, y, context.textColor(), context.textShadow());
            } else {
                painter.paint(new PaintContext(canvas, this, bounds, clip, context.hovered(), context.focused(),
                    context.pressed(), context.disabled(), context.mouseX(), context.mouseY(), context.textColor(),
                    context.textShadow(), context.nanoTime(), context.theme(), context.opacity(), context.focusVisible()));
            }
        } finally {
            canvas.popClip();
        }
    }
}
