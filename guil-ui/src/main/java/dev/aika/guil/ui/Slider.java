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
    private boolean disabled;
    private State<Double> boundState;
    private DoubleConsumer onChange = v -> { };
    private DoubleConsumer onCommit = v -> { };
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
        applyStyle(style.toBuilder().minWidth(80).height(18).build());
    }

    public double min() { return min; }
    public double max() { return max; }
    public double value() { return value; }
    public double step() { return step; }

    public Slider value(double value) {
        if (runtime != null) runtime.checkUserMutation();
        this.value = clampAndSnap(value);
        return this;
    }

    /** Two-way reactive binding to a numeric {@link State}. */
    public Slider value(State<Double> state) {
        Objects.requireNonNull(state, "state must not be null");
        bindReplacing("value", state, v -> {
            if (v != null) value(v);
        });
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
        if (runtime != null) runtime.checkUserMutation();
        this.onChange = listener;
        return this;
    }

    /** Called once when a pointer gesture commits, or immediately after an actual keyboard adjustment. */
    public Slider onCommit(DoubleConsumer listener) {
        Objects.requireNonNull(listener, "listener must not be null");
        if (runtime != null) runtime.checkUserMutation();
        this.onCommit = listener;
        return this;
    }

    public Slider disabled(boolean disabled) {
        if (runtime != null) runtime.checkUserMutation();
        if (this.disabled == disabled) return this;
        this.disabled = disabled;
        if (disabled) {
            pointerGestureActive = false;
            pointerGestureChanged = false;
        }
        if (runtime != null) runtime.nodeAvailabilityChanged(this);
        return this;
    }

    public Slider disabled(State<Boolean> state) {
        bindReplacing("disabled", state, v -> disabled(Boolean.TRUE.equals(v)));
        return this;
    }

    public boolean disabled() { return disabled; }

    public Slider painter(CustomPainter painter) {
        if (runtime != null) runtime.checkUserMutation();
        this.painter = painter;
        return this;
    }

    @Override
    public Slider style(Consumer<UiStyle.Builder> editor) {
        super.style(editor);
        return this;
    }

    @Override
    public Slider style(UiStyle style) {
        super.style(style);
        return this;
    }

    @Override
    public Slider visible(boolean visible) {
        super.visible(visible);
        return this;
    }

    @Override
    public Slider visible(State<Boolean> state) {
        super.visible(state);
        return this;
    }

    private double clampAndSnap(double raw) {
        if (!Double.isFinite(raw)) return min;
        double clamped = Math.max(min, Math.min(max, raw));
        if (step > 0.0) {
            double snapped = min + Math.round((clamped - min) / step) * step;
            clamped = Math.max(min, Math.min(max, snapped));
        }
        return clamped;
    }

    private boolean updateFromUser(double nextRaw) {
        double next = clampAndSnap(nextRaw);
        if (Double.doubleToLongBits(next) == Double.doubleToLongBits(value)) return false;
        value = next;
        if (pointerGestureActive) pointerGestureChanged = true;
        if (boundState != null) {
            boundState.set(next);
        }
        onChange.accept(next);
        return true;
    }

    private void updateFromPointer(double x) {
        int usable = Math.max(1, bounds.width() - THUMB_WIDTH);
        double t = (x - bounds.left() - THUMB_WIDTH / 2.0) / usable;
        t = Math.max(0.0, Math.min(1.0, t));
        updateFromUser(min + t * (max - min));
    }

    @Override boolean isFocusableNode() { return true; }
    @Override boolean isEnabled() { return !disabled; }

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
        if (commit) onCommit.accept(value);
        return true;
    }

    @Override
    boolean onKeyDown(UiKey key, boolean shift) {
        if (disabled) return false;
        double delta = step > 0.0 ? step : (max - min) * 0.05;
        return switch (key) {
            case LEFT, DOWN -> commitKeyboardAdjustment(value - delta);
            case RIGHT, UP -> commitKeyboardAdjustment(value + delta);
            case HOME -> commitKeyboardAdjustment(min);
            case END -> commitKeyboardAdjustment(max);
            default -> false;
        };
    }

    private boolean commitKeyboardAdjustment(double next) {
        if (!updateFromUser(next)) return true;
        if (runtime != null) runtime.feedback(UiHost.Feedback.SLIDER_STEP, this);
        onCommit.accept(value);
        return true;
    }

    @Override
    void paintSelf(PaintContext context) {
        super.paintSelf(context);
        if (context.visibleBounds().isEmpty()) return;
        CustomPainter delegate = painter != null ? painter : context.theme().sliderPainter();
        if (delegate != null) {
            delegate.paint(context);
            return;
        }
        UiTheme theme = context.theme();
        PaintCanvas canvas = context.canvas();
        UiRect visible = context.visibleBounds();
        int trackHeight = Math.min(4, Math.max(2, bounds.height() / 3));
        int trackTop = bounds.top() + (bounds.height() - trackHeight) / 2;
        int trackBottom = trackTop + trackHeight;
        UiRect trackRect = new UiRect(bounds.left(), trackTop, bounds.right(), trackBottom).intersect(visible);
        if (!trackRect.isEmpty()) {
            canvas.fillRect(trackRect.left(), trackRect.top(), trackRect.right(), trackRect.bottom(), theme.controlBackground());
        }
        double ratio = max > min ? (value - min) / (max - min) : 0.0;
        int thumbLeft = bounds.left() + (int) Math.round(ratio * Math.max(0, bounds.width() - THUMB_WIDTH));
        UiRect fillRect = new UiRect(bounds.left(), trackTop, thumbLeft + THUMB_WIDTH / 2, trackBottom).intersect(visible);
        if (!fillRect.isEmpty()) {
            int fillColor = context.disabled() ? theme.disabledTextColor() : theme.accentColor();
            canvas.fillRect(fillRect.left(), fillRect.top(), fillRect.right(), fillRect.bottom(), fillColor);
        }
        UiRect thumbRect = new UiRect(thumbLeft, bounds.top() + 1, thumbLeft + THUMB_WIDTH, bounds.bottom() - 1).intersect(visible);
        if (!thumbRect.isEmpty()) {
            int thumbColor = context.disabled()
                ? theme.buttonDisabledBackground()
                : (context.pressed() ? theme.buttonPressedBackground() : theme.buttonHoverBackground());
            canvas.fillRect(thumbRect.left(), thumbRect.top(), thumbRect.right(), thumbRect.bottom(), thumbColor);
        }
        if (context.focused() && !context.disabled()) {
            int focusColor = style.focusOutlineColor() != null ? style.focusOutlineColor() : theme.focusOutlineColor();
            drawOutline(canvas, context.bounds(), visible, focusColor);
        }
    }
}
