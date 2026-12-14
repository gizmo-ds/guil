package dev.aika.guil.ui;

import dev.aika.guil.Node;

import java.util.List;

/** A read-only horizontal indicator for a value in a finite range. */
public final class ProgressBar extends FluentNode<ProgressBar> {
    @Override
    ProgressBar self() { return this; }

    private final double min;
    private final double max;
    private double value;
    private Integer fillColor;
    private CustomPainter painter;

    ProgressBar(double min, double max) {
        super(Node.leaf().minWidth(80).height(8), List.of(), false);
        if (!Double.isFinite(min) || !Double.isFinite(max) || min >= max) {
            throw new IllegalArgumentException("ProgressBar requires finite min < max");
        }
        this.min = min;
        this.max = max;
        this.value = min;
    }

    public double min() { return min; }
    public double max() { return max; }
    public double value() { return value; }

    /** Returns the filled fraction in {@code [0, 1]}. */
    public double progress() {
        double range = max - min;
        return Double.isFinite(range) ? (value - min) / range
            : (value / 2 - min / 2) / (max / 2 - min / 2);
    }

    /** Clamps values to the configured range. NaN resets the bar to its minimum. */
    public ProgressBar value(double value) {
        checkMutation();
        this.value = Double.isNaN(value) ? min : Math.max(min, Math.min(max, value));
        return this;
    }

    /** Updates the bar from state. A null value resets the bar to its minimum. */
    public ProgressBar value(ReadOnlyState<? extends Number> state) {
        bindReplacing("value", state, value -> value(value == null ? min : value.doubleValue()));
        return this;
    }

    /** Explicit ARGB fill, or {@code null} when the painter should choose its default (normally the theme accent). */
    public Integer fillColor() { return fillColor; }

    /** Sets the ARGB fill. Pass {@code null} to restore the default chosen by the painter. */
    public ProgressBar fillColor(Integer argb) {
        checkMutation();
        fillColor = argb;
        return this;
    }

    /** Overrides the theme's track and fill painter. Pass null to use the theme again. */
    public ProgressBar painter(CustomPainter painter) {
        checkMutation();
        this.painter = painter;
        return this;
    }

    @Override
    Integer backgroundColor(UiTheme theme, UiState state) {
        return style.backgroundColor() != null ? style.backgroundColor() : theme.controlBackground();
    }

    @Override
    void paintSelf(PaintContext context) {
        UiRect visible = context.visibleBounds();
        if (visible.isEmpty()) return;
        CustomPainter delegate = painter != null ? painter : context.theme().progressBarPainter();
        if (delegate != null) { delegate.paint(context); return; }
        super.paintSelf(context);
        UiRect content = contentBounds();
        int width = (int) Math.round(content.width() * progress());
        int left = isRtl() ? content.right() - width : content.left();
        fillClipped(context.canvas(), visible, left, content.top(), left + width, content.bottom(),
            fillColor != null ? fillColor : context.theme().accentColor());
    }
}
