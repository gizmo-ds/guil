package dev.aika.guil.ui;

import dev.aika.guil.Node;
import dev.aika.guil.Size;

import java.util.List;
import java.util.Objects;

/** A horizontal interval with two Tab stops. The endpoints can meet but never cross. */
public final class RangeSlider extends FluentNode<RangeSlider> {
    @FunctionalInterface
    public interface Listener {
        void accept(double lower, double upper);
    }

    private static final Size INTRINSIC = new Size(80, 18);
    private final double min, max;
    private final State<Double> lowerState, upperState;
    private final StylePart lowerThumb, upperThumb;
    private final DragGesture drag = new DragGesture();
    private double lower, upper, step;
    private boolean focusUpper, dragUpper, pendingDirection;
    private double grabOffset;
    private Listener onChange, onCommit;
    private CustomPainter painter;

    RangeSlider(double min, double max, State<Double> lowerState, State<Double> upperState) {
        super(Node.leaf(input -> INTRINSIC).height(INTRINSIC.height()), List.of(), false);
        if (!Double.isFinite(min) || !Double.isFinite(max) || max < min) {
            throw new IllegalArgumentException("RangeSlider requires finite min <= max");
        }
        this.min = lower = min;
        this.max = upper = max;
        this.lowerState = lowerState;
        this.upperState = upperState;
        createPart("track").bounds(this::trackBounds);
        createPart("fill").bounds(() -> fillBounds(trackBounds(), lowerThumbBounds(), upperThumbBounds()));
        lowerThumb = createPart("lower-thumb").bounds(this::lowerThumbBounds);
        upperThumb = createPart("upper-thumb").bounds(this::upperThumbBounds);
        if (lowerState != null) {
            if (lowerState == upperState) throw new IllegalArgumentException("Endpoints require distinct states");
            bind(lowerState, ignored -> readValues(false));
            bind(upperState, ignored -> readValues(true));
        }
    }

    @Override RangeSlider self() { return this; }
    @Override String defaultStyleType() { return "range-slider"; }
    public double min() { return min; }
    public double max() { return max; }
    public double lower() { return lower; }
    public double upper() { return upper; }
    public double step() { return step; }

    /** Sets both endpoints without firing user callbacks. */
    public RangeSlider values(double lower, double upper) {
        checkMutation();
        if (!Double.isFinite(lower) || !Double.isFinite(upper) || lower > upper) {
            throw new IllegalArgumentException("Expected finite lower <= upper");
        }
        setValues(snap(lower), snap(upper));
        if (runtime != null && lowerState != null) runtime.batch(this::writeValues);
        return this;
    }

    public RangeSlider step(double step) {
        checkMutation();
        if (!Double.isFinite(step) || step < 0) throw new IllegalArgumentException("step must be non-negative and finite");
        this.step = step;
        return values(lower, upper);
    }

    /** Called for each user adjustment, not for external state changes. */
    public RangeSlider onChange(Listener listener) {
        checkMutation();
        onChange = Objects.requireNonNull(listener);
        return this;
    }

    /** Called once on release after a change, or immediately after a keyboard adjustment. */
    public RangeSlider onCommit(Listener listener) {
        checkMutation();
        onCommit = Objects.requireNonNull(listener);
        return this;
    }

    public RangeSlider disabled(boolean disabled) { setDisabled(disabled); return this; }
    public RangeSlider disabled(ReadOnlyState<Boolean> state) { bindDisabled(state); return this; }
    public boolean disabled() { return disabled; }
    public RangeSlider painter(CustomPainter painter) { checkMutation(); this.painter = painter; return this; }

    private double snap(double value) { return RangeMath.snap(value, min, max, step); }

    private void setValues(double lo, double hi) {
        lower = lo;
        upper = hi;
        if (runtime != null) runtime.invalidateHover();
    }

    private void readValues(boolean changedUpper) {
        // Read both current values: a batch can move the whole interval past its previous bounds.
        Double lo = lowerState.get(), hi = upperState.get();
        double a = lo == null || !Double.isFinite(lo) ? lower : snap(lo);
        double b = hi == null || !Double.isFinite(hi) ? upper : snap(hi);
        if (a > b) {
            if (changedUpper) b = a;
            else a = b;
        }
        setValues(a, b);
        if (lo == null || lo != a || hi == null || hi != b) {
            // A partial edit such as the '8' in '85' may be outside the interval.
            UiNode focused = runtime.focused();
            if (focused != null && focused.parent instanceof NumberField field) {
                field.constrainDraft(changedUpper ? upperState : lowerState, changedUpper ? b : a);
            }
            writeValues();
        }
    }

    private void writeValues() {
        lowerState.set(lower);
        upperState.set(upper);
    }

    private boolean adjust(boolean high, double raw) {
        double lo = lower, hi = upper;
        double next = high ? Math.max(lower, snap(raw)) : Math.min(upper, snap(raw));
        if (next == (high ? upper : lower)) return false;
        if (high) setValues(lower, next);
        else setValues(next, upper);
        if (lowerState != null) (high ? upperState : lowerState).set(next);
        if (lo == lower && hi == upper) return false;
        if (onChange != null) onChange.accept(lower, upper);
        return true;
    }

    public UiRect trackBounds() {
        if (bounds.isEmpty()) return UiRect.EMPTY;
        UiRect content = contentBounds();
        return ControlPart.center(partStyle("track"), content, content.width(), Math.min(4, Math.max(2, content.height() / 3)));
    }

    public UiRect lowerThumbBounds() { return thumbBounds(trackBounds(), lowerThumb, lower); }
    public UiRect upperThumbBounds() { return thumbBounds(trackBounds(), upperThumb, upper); }

    // Both thumbs travel on the same axis even when their styled widths differ.
    private int thumbSpan(UiRect track) {
        return Math.max(ControlPart.size(lowerThumb.style(), true, track.width(), 8),
            ControlPart.size(upperThumb.style(), true, track.width(), 8));
    }

    private UiRect thumbBounds(UiRect track, StylePart part, double value) {
        if (bounds.isEmpty()) return UiRect.EMPTY;
        UiRect content = contentBounds();
        int span = thumbSpan(track);
        int offset = (int) Math.round(RangeMath.normalize(value, min, max) * (track.width() - span));
        int center = (isRtl() ? track.right() - span - offset : track.left() + offset) + span / 2;
        int width = ControlPart.size(part.style(), true, track.width(), 8);
        int height = ControlPart.size(part.style(), false, content.height(), content.height() - 2);
        int left = center - width / 2, top = content.top() + (content.height() - height) / 2;
        return new UiRect(left, top, left + width, top + height);
    }

    private static int center(UiRect thumb) { return thumb.left() + thumb.width() / 2; }

    private UiRect fillBounds(UiRect track, UiRect lo, UiRect hi) {
        int a = center(lo), b = center(hi);
        UiRect interval = new UiRect(Math.min(a, b), track.top(), Math.max(a, b), track.bottom());
        return ControlPart.fillBounds(partStyle("fill"), interval, interval.width(), isRtl());
    }

    @Override CursorShape defaultCursor(double x, double y) {
        return lowerThumbBounds().contains(x, y) || upperThumbBounds().contains(x, y)
            ? CursorShape.RESIZE_EW : CursorShape.DEFAULT;
    }

    @Override boolean isFocusableNode() { return true; }

    void enterFromTab(boolean backwards) { focusUpper = backwards; }

    boolean tabWithin(boolean backwards) {
        if (focusUpper != backwards) return false;
        focusUpper = !backwards;
        return true;
    }

    void focusThumb(boolean focused, boolean visible) {
        lowerThumb.focused(focused && !focusUpper, visible);
        upperThumb.focused(focused && focusUpper, visible);
    }

    @Override boolean activatesPart(StylePart part) {
        if (part == lowerThumb || part == upperThumb) {
            return drag.active() && !pendingDirection && dragUpper == (part == upperThumb);
        }
        return super.activatesPart(part);
    }

    @Override boolean onMouseDown(double x, double y, int button) {
        return !disabled && drag.press(button, x, y);
    }

    @Override void onMouseCapture(int button) {
        if (!drag.capture(button)) return;
        UiRect lo = lowerThumbBounds(), hi = upperThumbBounds();
        int a = center(lo), b = center(hi);
        boolean hitLow = lo.contains(drag.x, drag.y), hitHigh = hi.contains(drag.x, drag.y);
        pendingDirection = a == b && (hitLow || hitHigh);
        if (pendingDirection) dragUpper = focusUpper;
        else if (hitLow != hitHigh) dragUpper = hitHigh;
        else if (a == b) dragUpper = isRtl() ? drag.x < a : drag.x > a;
        else dragUpper = Math.abs(drag.x - b) < Math.abs(drag.x - a);
        focusUpper = dragUpper;
        grabOffset = hitLow || hitHigh ? drag.x - (dragUpper ? b : a) : 0;
        if (!hitLow && !hitHigh) moveThumb(drag.x);
    }

    private void moveThumb(double x) {
        UiRect track = trackBounds();
        int span = thumbSpan(track), usable = track.width() - span;
        if (usable <= 0) return;
        double t = (x - grabOffset - track.left() - span / 2) / usable;
        if (adjust(dragUpper, RangeMath.interpolate(min, max, isRtl() ? 1 - t : t))) drag.markChanged();
    }

    @Override boolean onMouseDrag(double x, double y, int button, double dx, double dy) {
        if (disabled || button != 0 || !drag.active()) return false;
        if (pendingDirection) {
            if (x == drag.x) return true;
            pendingDirection = false;
            dragUpper = focusUpper = isRtl() ? x < drag.x : x > drag.x;
            (dragUpper ? upperThumb : lowerThumb).active(true);
            if (runtime.focused() == this) focusThumb(true, false);
        }
        moveThumb(x);
        return true;
    }

    @Override void onMouseCancel(int button) { drag.finish(); }

    @Override boolean onMouseUp(double x, double y, int button, boolean inside) {
        if (button != 0) return false;
        if (drag.finish() && onCommit != null) onCommit.accept(lower, upper);
        return true;
    }

    @Override boolean onKeyDown(UiKey key, int modifiers) {
        if (disabled) return false;
        double next = RangeMath.keyValue(key, isRtl(), focusUpper ? upper : lower, min, max, step);
        if (Double.isNaN(next)) return false;
        if (adjust(focusUpper, next)) {
            if (runtime != null) runtime.feedback(UiHost.Feedback.SLIDER_STEP, this);
            if (onCommit != null) onCommit.accept(lower, upper);
        }
        return true;
    }

    @Override void paintSelf(PaintContext context) {
        if (context.visibleBounds().isEmpty()) return;
        if (painter == null) paintControl(context);
        else context.paintWith(painter, null, this::paintControl);
    }

    private void paintControl(PaintContext context) {
        super.paintSelf(context);
        UiRect track = trackBounds();
        UiRect lo = thumbBounds(track, lowerThumb, lower), hi = thumbBounds(track, upperThumb, upper);
        ControlPart.paint(context, this, "track", partStyle("track"), track, context.theme().controlBackground());
        ControlPart.paint(context, this, "fill", partStyle("fill"), fillBounds(track, lo, hi), context.theme().accentColor());
        if (focusUpper) {
            paintThumb(context, lowerThumb, lo);
            paintThumb(context, upperThumb, hi);
        } else {
            paintThumb(context, upperThumb, hi);
            paintThumb(context, lowerThumb, lo);
        }
    }

    private void paintThumb(PaintContext context, StylePart thumb, UiRect box) {
        int color = ControlPart.thumbColor(context, thumb.active());
        Integer outline = style.focusOutlineColor();
        int focus = outline != null ? outline : context.theme().focusOutlineColor();
        ControlPart.paint(context, this, thumb.name(), thumb.style(), box, color, thumb.focusVisible() ? focus : 0);
    }
}
