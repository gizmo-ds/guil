package dev.aika.guil.ui;

import dev.aika.guil.Node;
import dev.aika.guil.Size;

import java.util.List;

/** A read-only ARGB preview with a checkerboard behind translucent colors. */
public final class ColorSwatch extends FluentNode<ColorSwatch> {
    @Override ColorSwatch self() { return this; }

    @Override String defaultStyleType() { return "color-swatch"; }

    private static final Size INTRINSIC = new Size(16, 16);
    private int value = 0xff000000;

    ColorSwatch() {
        super(Node.leaf(input -> INTRINSIC).height(INTRINSIC.height()), List.of(), false);
    }

    public int value() { return value; }

    public ColorSwatch value(int argb) {
        checkMutation();
        value = argb;
        return this;
    }

    public ColorSwatch value(ReadOnlyState<Integer> state) {
        bindReplacing("value", state, color -> { if (color != null) value(color); });
        return this;
    }

    @Override
    void paintSelf(PaintContext context) {
        super.paintSelf(context);
        UiRect content = contentBounds();
        if (content.isEmpty()) return;
        PaintCanvas canvas = context.canvas();
        if ((value >>> 24) < 255) ColorMath.checker(canvas, content);
        if ((value >>> 24) != 0) canvas.fillRect(content.left(), content.top(), content.right(), content.bottom(), value);
    }
}
