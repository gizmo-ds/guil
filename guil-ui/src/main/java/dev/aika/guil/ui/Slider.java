package dev.aika.guil.ui;

import dev.aika.guil.Node;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;

/** A focusable range slider supporting pointer press, drag, and keyboard adjustment. */
public final class Slider extends UiNode {
    private static final int THUMB_WIDTH = 8;

    private final double min;
    private final double max;
    private double value;
    private double step;
    private State<Double> boundState;
    private DoubleConsumer onChange;
    private DoubleConsumer onCommit;
    private CustomPainter painter;
    private boolean pointerGestureActive;
    private boolean pointerGestureChanged;

    Slider(double min, double max) {
        super(Node.leaf().minWidth(80).height(18), List.of(), false);
        if (!Double.isFinite(min) || !Double.isFinite(max) || max < min) {
            throw new IllegalArgumentException("Slider requires finite min <= max");
        }
        this.min = min;
        this.max = max;
        this.value = min;
    }

    public double min() { return min; }
    public double max() { return max; }
    public double value() { return value; }
    public double step() { return step; }

    /** Unclipped default thumb for the current value, in the same untransformed space as {@link #bounds()}. */
    public UiRect thumbBounds() {
        if (bounds.isEmpty()) return UiRect.EMPTY;
        double ratio = max > min ? (value - min) / (max - min) : 0.0;
        int left = bounds.left() + (int) Math.round(ratio * Math.max(0, bounds.width() - THUMB_WIDTH));
        int top = bounds.top() + 1;
        return new UiRect(left, top, left + THUMB_WIDTH, Math.max(top, bounds.bottom() - 1));
    }

    public Slider value(double value) {
        checkMutation();
        this.value = clampAndSnap(value);
        return this;
    }

    /** Two-way reactive binding to a numeric {@link State}. */
    public Slider value(State<Double> state) {
        Objects.requireNonNull(state, "state must not be null");
        bindReplacing("value", state, v -> { if (v != null) value(v); });
        this.boundState = state;
        return this;
    }

    public Slider step(double step) {
        if (!Double.isFinite(step) || step < 0.0) {
            throw new IllegalArgumentException("step must be non-negative and finite");
        }
        this.step = step;
        this.value = clampAndSnap(this.value);
        return this;
    }

    public Slider onChange(DoubleConsumer listener) {
        Objects.requireNonNull(listener, "listener must not be null");
        checkMutation();
        this.onChange = listener;
        return this;
    }

    /** Called once when a pointer gesture commits, or immediately after an actual keyboard adjustment. */
    public Slider onCommit(DoubleConsumer listener) {
        Objects.requireNonNull(listener, "listener must not be null");
        checkMutation();
        this.onCommit = listener;
        return this;
    }

    public Slider disabled(boolean disabled) { setDisabled(disabled); return this; }
    public Slider disabled(ReadOnlyState<Boolean> state) { bindDisabled(state); return this; }
    public boolean disabled() { return disabled; }

    @Override
    void onDisabled() {
        pointerGestureActive = false;
        pointerGestureChanged = false;
    }

    public Slider painter(CustomPainter painter) {
        checkMutation();
        this.painter = painter;
        return this;
    }

    @Override public Slider style(Consumer<UiStyle.Builder> editor) { super.style(editor); return this; }
    @Override public Slider style(UiStyle style) { super.style(style); return this; }
    @Override public Slider visible(boolean visible) { super.visible(visible); return this; }
    @Override public Slider visible(ReadOnlyState<Boolean> state) { super.visible(state); return this; }

    private double clampAndSnap(double raw) {
        if (!Double.isFinite(raw)) return min;
        double clamped = Math.max(min, Math.min(max, raw));
        if (step > 0.0) {
            clamped = Math.max(min, Math.min(max, min + Math.round((clamped - min) / step) * step));
        }
        return clamped;
    }

    private boolean updateFromUser(double nextRaw) {
        double next = clampAndSnap(nextRaw);
        if (Double.doubleToLongBits(next) == Double.doubleToLongBits(value)) return false;
        value = next;
        if (pointerGestureActive) pointerGestureChanged = true;
        if (boundState != null) boundState.set(next);
        if (onChange != null) onChange.accept(next);
        return true;
    }

    private void updateFromPointer(double x) {
        int usable = Math.max(1, bounds.width() - THUMB_WIDTH);
        double t = Math.max(0.0, Math.min(1.0, (x - bounds.left() - THUMB_WIDTH / 2.0) / usable));
        updateFromUser(min + t * (max - min));
    }

    @Override CursorShape defaultCursor(double x, double y) {
        return thumbBounds().contains(x, y) ? CursorShape.RESIZE_EW : CursorShape.DEFAULT;
    }

    @Override boolean isFocusableNode() { return true; }

    @Override
    boolean onMouseDown(double x, double y, int button) {
        if (button != 0 || disabled) return false;
        pointerGestureActive = true;
        pointerGestureChanged = false;
        updateFromPointer(x);
        return true;
    }

    @Override
    boolean onMouseDrag(double x, double y, int button, double deltaX, double deltaY) {
        if (button != 0 || disabled) return false;
        updateFromPointer(x);
        return true;
    }

    @Override
    boolean onMouseUp(double x, double y, int button, boolean inside) {
        if (button != 0) return false;
        boolean commit = pointerGestureActive && pointerGestureChanged;
        pointerGestureActive = false;
        pointerGestureChanged = false;
        if (commit && onCommit != null) onCommit.accept(value);
        return true;
    }

    @Override
    boolean onKeyDown(UiKey key, int modifiers) {
        if (disabled) return false;
        double delta = step > 0.0 ? step : (max - min) * 0.05;
        double next;
        if (key == UiKey.LEFT || key == UiKey.DOWN) next = value - delta;
        else if (key == UiKey.RIGHT || key == UiKey.UP) next = value + delta;
        else if (key == UiKey.HOME) next = min;
        else if (key == UiKey.END) next = max;
        else return false;
        if (updateFromUser(next)) {
            if (runtime != null) runtime.feedback(UiHost.Feedback.SLIDER_STEP, this);
            if (onCommit != null) onCommit.accept(value);
        }
        return true;
    }

    @Override
    void paintSelf(PaintContext context) {
        super.paintSelf(context);
        UiRect visible = context.visibleBounds();
        if (visible.isEmpty()) return;
        CustomPainter delegate = painter != null ? painter : context.theme().sliderPainter();
        if (delegate != null) { delegate.paint(context); return; }
        UiTheme theme = context.theme();
        PaintCanvas canvas = context.canvas();
        int trackHeight = Math.min(4, Math.max(2, bounds.height() / 3));
        int trackTop = bounds.top() + (bounds.height() - trackHeight) / 2;
        int trackBottom = trackTop + trackHeight;
        fillClipped(canvas, visible, bounds.left(), trackTop, bounds.right(), trackBottom, theme.controlBackground());
        UiRect thumb = thumbBounds();
        fillClipped(canvas, visible, bounds.left(), trackTop, thumb.left() + thumb.width() / 2, trackBottom,
            context.disabled() ? theme.disabledTextColor() : theme.accentColor());
        int thumbColor = context.disabled() ? theme.buttonDisabledBackground()
            : context.pressed() ? theme.buttonPressedBackground() : theme.buttonHoverBackground();
        fillClipped(canvas, visible, thumb.left(), thumb.top(), thumb.right(), thumb.bottom(), thumbColor);
        paintFocusOutline(context);
    }
}
