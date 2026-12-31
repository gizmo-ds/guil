package dev.aika.guil.ui;

import dev.aika.guil.Node;
import dev.aika.guil.Size;

import java.util.List;
import java.util.Objects;
import java.util.function.IntConsumer;

/** A focusable HSV plane. Saturation increases to the right and brightness increases upwards. */
public final class ColorArea extends FluentNode<ColorArea> {
    @Override ColorArea self() { return this; }

    @Override String defaultStyleType() { return "color-area"; }

    private static final Size INTRINSIC = new Size(120, 80);
    private int value = 0xff000000;
    private double hue;
    private double saturation;
    private double brightness;
    private State<Integer> boundState;
    private IntConsumer onChange;
    private IntConsumer onCommit;
    private Runnable onHsvChange;
    private double pressX;
    private double pressY;
    private boolean pointerGestureActive;
    private boolean pointerGestureChanged;

    ColorArea() {
        super(Node.leaf(input -> INTRINSIC).height(INTRINSIC.height()), List.of(), false);
        createPart("cursor").bounds(this::cursorBounds);
    }

    public int value() { return value; }
    public double hue() { return hue; }
    public double saturation() { return saturation; }
    public double brightness() { return brightness; }

    public ColorArea value(int argb) {
        checkMutation();
        // An alpha edit or a bound-state echo must not quantize the cursor back to 8-bit RGB.
        if (((value ^ argb) & 0xffffff) != 0) {
            hue = ColorMath.hue(argb, hue);
            saturation = ColorMath.saturation(argb, saturation);
            brightness = ColorMath.brightness(argb);
            if (runtime != null) runtime.invalidateHover();
        }
        value = argb;
        return this;
    }

    public ColorArea value(State<Integer> state) {
        bindReplacing("value", state, color -> { if (color != null) value(color); });
        boundState = state;
        return this;
    }

    /** Sets hue in [0, 360] and saturation and brightness in [0, 1], preserving alpha. */
    public ColorArea hsv(double h, double s, double v) {
        checkMutation();
        if (!Double.isFinite(h) || !Double.isFinite(s) || !Double.isFinite(v)) {
            throw new IllegalArgumentException("HSV components must be finite");
        }
        hue = Math.max(0, Math.min(360, h));
        saturation = Math.max(0, Math.min(1, s));
        brightness = Math.max(0, Math.min(1, v));
        value = ColorMath.argb(hue, saturation, brightness, value >>> 24);
        if (runtime != null) runtime.invalidateHover();
        return this;
    }

    /** Called for user adjustments that change the packed ARGB value. */
    public ColorArea onChange(IntConsumer listener) {
        checkMutation();
        onChange = Objects.requireNonNull(listener, "listener must not be null");
        return this;
    }

    /** Called once on release or immediately after a keyboard change to the ARGB value. */
    public ColorArea onCommit(IntConsumer listener) {
        checkMutation();
        onCommit = Objects.requireNonNull(listener, "listener must not be null");
        return this;
    }

    /** Called for user HSV changes, including saturation changes at zero brightness. */
    public ColorArea onHsvChange(Runnable listener) {
        checkMutation();
        onHsvChange = Objects.requireNonNull(listener, "listener must not be null");
        return this;
    }

    public ColorArea disabled(boolean disabled) { setDisabled(disabled); return this; }
    public ColorArea disabled(ReadOnlyState<Boolean> state) { bindDisabled(state); return this; }
    public boolean disabled() { return disabled; }

    private void updateFromUser(double s, double v, boolean keyboard) {
        s = Math.max(0, Math.min(1, s));
        v = Math.max(0, Math.min(1, v));
        if (saturation == s && brightness == v) return;
        int previous = value;
        hsv(hue, s, v);
        int next = value;
        if (next != previous) {
            if (!keyboard) pointerGestureChanged = true;
            if (boundState != null) boundState.set(next);
        }
        if (onHsvChange != null) onHsvChange.run();
        if (next != previous && onChange != null) onChange.accept(next);
        if (keyboard) {
            if (runtime != null) runtime.feedback(UiHost.Feedback.SLIDER_STEP, this);
            if (next != previous && onCommit != null) onCommit.accept(next);
        }
    }

    private void updateFromPointer(double x, double y) {
        UiRect content = contentBounds();
        if (content.isEmpty()) return;
        double s = content.width() == 1 ? saturation : (x - content.left()) / (content.width() - 1);
        double v = content.height() == 1 ? brightness : (content.bottom() - 1 - y) / (content.height() - 1);
        updateFromUser(s, v, false);
    }

    @Override boolean isFocusableNode() { return true; }
    @Override CursorShape defaultCursor(double x, double y) { return CursorShape.POINTER; }
    @Override boolean activatesPart(StylePart part) { return pointerGestureActive; }

    @Override
    boolean onMouseDown(double x, double y, int button) {
        if (button != 0 || disabled) return false;
        pressX = x;
        pressY = y;
        return true;
    }

    @Override
    void onMouseCapture(int button) {
        if (button != 0) return;
        pointerGestureActive = true;
        pointerGestureChanged = false;
        updateFromPointer(pressX, pressY);
    }

    @Override
    boolean onMouseDrag(double x, double y, int button, double deltaX, double deltaY) {
        if (button != 0 || disabled || !pointerGestureActive) return false;
        updateFromPointer(x, y);
        return true;
    }

    @Override
    void onMouseCancel(int button) {
        pointerGestureActive = false;
        pointerGestureChanged = false;
    }

    @Override
    boolean onMouseUp(double x, double y, int button, boolean inside) {
        if (button != 0) return false;
        boolean commit = pointerGestureActive && pointerGestureChanged;
        onMouseCancel(button);
        if (commit && onCommit != null) onCommit.accept(value);
        return true;
    }

    @Override
    boolean onKeyDown(UiKey key, int modifiers) {
        if (disabled) return false;
        double step = KeyModifiers.has(modifiers, KeyModifiers.SHIFT) ? .1 : .01;
        switch (key) {
            case LEFT -> updateFromUser(saturation - step, brightness, true);
            case RIGHT -> updateFromUser(saturation + step, brightness, true);
            case UP -> updateFromUser(saturation, brightness + step, true);
            case DOWN -> updateFromUser(saturation, brightness - step, true);
            case HOME -> updateFromUser(0, brightness, true);
            case END -> updateFromUser(1, brightness, true);
            default -> { return false; }
        }
        return true;
    }

    /** Unclipped cursor in the same coordinate space as {@link #bounds()}. */
    public UiRect cursorBounds() {
        if (bounds.isEmpty()) return UiRect.EMPTY;
        UiRect content = contentBounds();
        if (content.isEmpty()) return UiRect.EMPTY;
        UiStyle cursor = partStyle("cursor");
        int width = ControlPart.size(cursor, true, content.width(), 7);
        int height = ControlPart.size(cursor, false, content.height(), 7);
        int x = content.left() + (int) Math.round(saturation * (content.width() - 1));
        int y = content.top() + (int) Math.round((1 - brightness) * (content.height() - 1));
        int left = Math.max(content.left(), Math.min(content.right() - width, x - width / 2));
        int top = Math.max(content.top(), Math.min(content.bottom() - height, y - height / 2));
        return new UiRect(left, top, left + width, top + height);
    }

    @Override
    void paintSelf(PaintContext context) {
        super.paintSelf(context);
        UiRect content = contentBounds();
        if (!content.isEmpty()) {
            PaintCanvas canvas = context.canvas();
            canvas.fillGradientRect(content.left(), content.top(), content.right(), content.bottom(),
                0xffffffff, ColorMath.argb(hue, 1, 1, 255), true);
            canvas.fillGradientRect(content.left(), content.top(), content.right(), content.bottom(),
                0, 0xff000000, false);
            UiStyle cursor = partStyle("cursor");
            ControlPart.paint(context, this, "cursor", cursor, cursorBounds(), 0xffffffff,
                cursor == UiStyle.DEFAULT ? 0xff000000 : 0);
        }
        paintFocusOutline(context);
    }
}
