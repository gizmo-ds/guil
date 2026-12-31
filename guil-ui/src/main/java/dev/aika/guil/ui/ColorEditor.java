package dev.aika.guil.ui;

import dev.aika.guil.Node;

import java.util.List;

/** Shared editor options. A field applies display changes the next time its popup opens. */
public abstract class ColorEditor<S extends ColorEditor<S>> extends FluentNode<S> {
    private boolean area = true;
    private boolean hue = true;
    private boolean preview = true;
    private boolean hex = true;

    ColorEditor(Node layout, List<UiNode> children) {
        super(layout, children, false);
    }

    public boolean showArea() { return area; }
    public boolean showHue() { return hue; }
    public boolean showPreview() { return preview; }
    public boolean showHex() { return hex; }

    public S showArea(boolean show) { checkMutation(); area = show; return visibilityChanged(); }
    public S showHue(boolean show) { checkMutation(); hue = show; return visibilityChanged(); }
    /** Toggles both the current and original swatches, not the field trigger or preview callbacks. */
    public S showPreview(boolean show) { checkMutation(); preview = show; return visibilityChanged(); }
    public S showHex(boolean show) { checkMutation(); hex = show; return visibilityChanged(); }

    S visibilityChanged() { return self(); }

    final void copyVisibilityFrom(ColorEditor<?> source) {
        area = source.area;
        hue = source.hue;
        preview = source.preview;
        hex = source.hex;
        visibilityChanged();
    }

    public abstract boolean alpha();
    public abstract S alpha(boolean enabled);
    public abstract S presets(int... colors);
}
