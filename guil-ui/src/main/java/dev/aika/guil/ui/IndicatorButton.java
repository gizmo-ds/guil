package dev.aika.guil.ui;

import dev.aika.guil.Display;
import dev.aika.guil.Node;
import dev.aika.guil.Size;

import java.util.List;

/** A shrinkable label followed by a fixed slot painted in the button's interaction state. */
abstract sealed class IndicatorButton extends Button permits Dropdown.Trigger, CycleButton.Trigger {
    private final String glyph;
    private final UiNode slot;
    private Size glyphSize;
    private int appliedWidth;

    IndicatorButton(String glyph) {
        this(glyph, TextNode.plain("", false).style(s -> s.minWidth(0)),
            new UiNode(Node.leaf().flexShrink(0), List.of(), false).inputEnabled(false));
    }

    private IndicatorButton(String glyph, TextNode label, UiNode slot) {
        super(new Node[]{label.layout, slot.layout}, List.of(label, slot), label, false);
        this.glyph = glyph;
        this.slot = slot;
    }

    abstract int indicatorWidth(UiMetrics metrics);
    abstract CustomPainter indicatorPainter(UiTheme theme);

    @Override void onMount(UiRuntime owner) {
        onInvalidateTextMetrics();
        owner.trackThemeLayout(this);
    }

    @Override void onInvalidateTextMetrics() { glyphSize = null; }

    @Override void applyMetrics(UiMetrics metrics) {
        int width = indicatorWidth(metrics);
        if (glyphSize != null && width == appliedWidth) return;
        Size size = width == 0 ? Size.ZERO : validateSize(runtime.textMeasurer().measure(glyph), "TextMeasurer");
        slot.applyStyle(slot.style.toBuilder().display(width == 0 ? Display.NONE : Display.FLEX)
            .size(width < 0 ? size.width() : width, size.height()).build());
        glyphSize = size;
        appliedWidth = width;
    }

    @Override void paintOverlay(PaintContext context) {
        UiRect bounds = slot.bounds();
        // PaintContext and the retained clip are both in local layout coordinates.
        UiRect clip = context.visibleBounds().intersect(slot.visibleBounds);
        if (clip.isEmpty()) return;
        PaintCanvas canvas = context.canvas();
        CustomPainter painter = indicatorPainter(context.theme());
        canvas.pushClip(clip.left(), clip.top(), clip.right(), clip.bottom());
        try {
            if (painter == null) {
                int x = bounds.left() + (bounds.width() - Math.round(glyphSize.width())) / 2;
                canvas.drawText(glyph, x, bounds.top(), context.textColor(), context.textShadow());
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
