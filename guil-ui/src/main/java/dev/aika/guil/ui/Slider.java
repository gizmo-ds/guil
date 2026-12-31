package dev.aika.guil.ui;

import dev.aika.guil.Node;
import dev.aika.guil.Size;

import java.util.List;
import java.util.Objects;
import java.util.function.DoubleConsumer;

/** A focusable range slider supporting pointer press, drag, and keyboard adjustment. */
public final class Slider extends FluentNode<Slider> {
    @Override
    Slider self() { return this; }

    @Override String defaultStyleType() { return "slider"; }

    private static final int THUMB_WIDTH = 8;
    private static final Size INTRINSIC = new Size(80, 18);

    private final double min;
    private final double max;
    private double value;
    private double step;
    private State<Double> boundState;
    private DoubleConsumer onChange;
    private DoubleConsumer onCommit;
    private CustomPainter painter;
    private CustomPainter scale;
    private double pressX;
    private boolean pointerGestureActive;
    private boolean pointerGestureChanged;

    Slider(double min, double max) {
        super(Node.leaf(input -> INTRINSIC).height(INTRINSIC.height()), List.of(), false);
        if (!Double.isFinite(min) || !Double.isFinite(max) || max < min) {
            throw new IllegalArgumentException("Slider requires finite min <= max");
        }
        this.min = min;
        this.max = max;
        this.value = min;
        createPart("track").bounds(this::trackBounds);
        createPart("fill").bounds(() -> fillBounds(trackBounds(), thumbBounds()));
        createPart("thumb").bounds(this::thumbBounds);
    }

    public double min() { return min; }
    public double max() { return max; }
    public double value() { return value; }
    public double step() { return step; }

    /** Unclipped track in the same untransformed space as {@link #bounds()}. */
    public UiRect trackBounds() {
        return bounds.isEmpty() ? UiRect.EMPTY : trackBounds(contentBounds());
    }

    /** Unclipped thumb for the current value, in the same untransformed space as {@link #bounds()}. */
    public UiRect thumbBounds() {
        if (bounds.isEmpty()) return UiRect.EMPTY;
        UiRect content = contentBounds();
        return thumbBounds(content, trackBounds(content));
    }

    private UiRect trackBounds(UiRect content) {
        int height = scale == null ? Math.min(4, Math.max(2, content.height() / 3)) : content.height() - 4;
        return ControlPart.center(partStyle("track"), content, content.width(), height);
    }

    private UiRect thumbBounds(UiRect content, UiRect track) {
        UiStyle thumb = partStyle("thumb");
        int width = ControlPart.size(thumb, true, track.width(), THUMB_WIDTH);
        int height = ControlPart.size(thumb, false, content.height(), content.height() - 2);
        double ratio = max > min ? (value - min) / (max - min) : 0.0;
        int offset = (int) Math.round(ratio * (track.width() - width));
        int left = isRtl() ? track.right() - width - offset : track.left() + offset;
        int top = content.top() + (content.height() - height) / 2;
        return new UiRect(left, top, left + width, top + height);
    }

    public Slider value(double value) {
        checkMutation();
        this.value = clampAndSnap(value);
        if (runtime != null) runtime.invalidateHover();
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
    void onMouseCancel(int button) {
        pointerGestureActive = false;
        pointerGestureChanged = false;
    }

    /** A continuous scale replaces the progress fill, not the thumb or its hit testing. */
    Slider scale(CustomPainter painter) {
        checkMutation();
        scale = painter;
        return this;
    }

    public Slider painter(CustomPainter painter) {
        checkMutation();
        this.painter = painter;
        return this;
    }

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
        if (runtime != null) runtime.invalidateHover();
        if (pointerGestureActive) pointerGestureChanged = true;
        if (boundState != null) boundState.set(next);
        if (onChange != null) onChange.accept(next);
        return true;
    }

    private void updateFromPointer(double x) {
        UiRect track = trackBounds();
        int width = ControlPart.size(partStyle("thumb"), true, track.width(), THUMB_WIDTH);
        int usable = track.width() - width;
        if (usable == 0) return;
        double offset = isRtl() ? track.right() - x : x - track.left();
        double t = Math.max(0.0, Math.min(1.0, (offset - width / 2.0) / usable));
        updateFromUser(min + t * (max - min));
    }

    @Override CursorShape defaultCursor(double x, double y) {
        return thumbBounds().contains(x, y) ? CursorShape.RESIZE_EW : CursorShape.DEFAULT;
    }

    @Override boolean activatesPart(StylePart part) {
        return part.name().equals("thumb") ? pointerGestureActive : super.activatesPart(part);
    }

    @Override boolean isFocusableNode() { return true; }

    @Override
    boolean onMouseDown(double x, double y, int button) {
        if (button != 0 || disabled) return false;
        pressX = x;
        return true;
    }

    @Override
    void onMouseCapture(int button) {
        if (button != 0) return;
        pointerGestureActive = true;
        pointerGestureChanged = false;
        updateFromPointer(pressX);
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
        if (key == UiKey.LEFT) next = isRtl() ? value + delta : value - delta;
        else if (key == UiKey.RIGHT) next = isRtl() ? value - delta : value + delta;
        else if (key == UiKey.DOWN) next = value - delta;
        else if (key == UiKey.UP) next = value + delta;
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
        if (context.visibleBounds().isEmpty()) return;
        if (painter == null) paintControl(context);
        else context.paintWith(painter, null, this::paintControl);
    }

    private void paintControl(PaintContext context) {
        super.paintSelf(context);
        UiTheme theme = context.theme();
        int thumbColor = context.disabled() ? theme.buttonDisabledBackground()
            : context.pressed() ? theme.buttonPressedBackground() : theme.buttonHoverBackground();
        UiRect content = contentBounds();
        UiRect track = trackBounds(content);
        UiRect thumb = thumbBounds(content, track);
        ControlPart.paint(context, this, "track", partStyle("track"), track, theme.controlBackground(), 0, null, scale);
        if (scale == null) {
            ControlPart.paint(context, this, "fill", partStyle("fill"), fillBounds(track, thumb), theme.accentColor());
        }
        ControlPart.paint(context, this, "thumb", partStyle("thumb"), thumb, thumbColor);
        paintFocusOutline(context);
    }

    private UiRect fillBounds(UiRect track, UiRect thumb) {
        int center = thumb.left() + thumb.width() / 2;
        boolean rtl = isRtl();
        return ControlPart.fillBounds(partStyle("fill"), track, rtl ? track.right() - center : center - track.left(), rtl);
    }
}
