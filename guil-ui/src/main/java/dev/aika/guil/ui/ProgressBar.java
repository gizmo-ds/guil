package dev.aika.guil.ui;

import dev.aika.guil.Node;
import dev.aika.guil.Size;

import java.util.List;

/** A read-only horizontal indicator for a value in a finite range. */
public final class ProgressBar extends FluentNode<ProgressBar> {
    @Override
    ProgressBar self() { return this; }

    @Override String defaultStyleType() { return "progress"; }

    private static final Size INTRINSIC = new Size(80, 8);
    private final double min;
    private final double max;
    private double value;
    private Integer fillColor;
    private CustomPainter painter;

    ProgressBar(double min, double max) {
        super(Node.leaf(input -> INTRINSIC).height(INTRINSIC.height()), List.of(), false);
        if (!Double.isFinite(min) || !Double.isFinite(max) || min >= max) {
            throw new IllegalArgumentException("ProgressBar requires finite min < max");
        }
        this.min = min;
        this.max = max;
        this.value = min;
        createPart("track").bounds(this::trackBounds);
        createPart("fill").bounds(() -> fillBounds(trackBounds()));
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
        double next = Double.isNaN(value) ? min : Math.max(min, Math.min(max, value));
        if (this.value != next && runtime != null) runtime.invalidateHover();
        this.value = next;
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

    /** Unclipped track in the same untransformed space as {@link #bounds()}. */
    public UiRect trackBounds() {
        if (bounds.isEmpty()) return UiRect.EMPTY;
        UiRect content = contentBounds();
        return ControlPart.center(partStyle("track"), content, content.width(), content.height());
    }

    /** Replaces surface, track and fill painting. Pass null to restore default painting. */
    public ProgressBar painter(CustomPainter painter) {
        checkMutation();
        this.painter = painter;
        return this;
    }

    @Override
    void paintSelf(PaintContext context) {
        if (context.visibleBounds().isEmpty()) return;
        if (painter == null) paintControl(context);
        else context.paintWith(painter, null, this::paintControl);
    }

    private void paintControl(PaintContext context) {
        super.paintSelf(context);
        UiTheme theme = context.theme();
        int background = style.backgroundColor() == null ? theme.controlBackground() : 0;
        int fill = fillColor != null ? fillColor : theme.accentColor();
        UiRect track = trackBounds();
        ControlPart.paint(context, this, "track", partStyle("track"), track, background);
        ControlPart.paint(context, this, "fill", partStyle("fill"), fillBounds(track), fill);
    }

    private UiRect fillBounds(UiRect track) {
        return ControlPart.fillBounds(partStyle("fill"), track, (int) Math.round(track.width() * progress()), isRtl());
    }
}
