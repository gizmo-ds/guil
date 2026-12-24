package dev.aika.guil.ui;

import dev.aika.guil.FlexDirection;
import dev.aika.guil.Length;
import dev.aika.guil.Node;
import dev.aika.guil.Overflow;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Two clipped, retained panes with a focusable resize divider. The first pane starts at the
 * inline start (right in RTL), or at the top in vertical mode. Percentages refer to the
 * space left after the divider. Give the split a definite size, as for {@link Ui#responsive}.
 */
public final class Split extends FluentNode<Split> {
    @Override Split self() { return this; }

    private static final int DEFAULT_DIVIDER_SIZE = 3;

    private final UiNode first, second;
    private final Divider divider = new Divider();
    private boolean vertical;
    private int dividerSize = DEFAULT_DIVIDER_SIZE;
    private Length size = Length.percent(50);
    private Length min = Length.ZERO;
    private Length max = Length.percent(100);
    private State<Length> boundState;
    private Consumer<Length> onChange, onCommit, onDragStart, onDragMove, onDragEnd;

    Split(UiNode first, UiNode second) {
        super(Node.row().fill().minWidth(0).minHeight(0).overflow(Overflow.HIDDEN), List.of(), false);
        Node[] content = validateDetachedChildren(new UiNode[]{first, second});
        this.first = new UiNode(Node.column(content[0]).overflow(Overflow.HIDDEN), List.of(first)).partOf(this, "first");
        this.second = new UiNode(Node.column(content[1]).overflow(Overflow.HIDDEN).flexBasis(0).flexGrow(1),
            List.of(second)).partOf(this, "second");
        divider.partOf(this, "divider").dragCursor(CursorShape.RESIZE_EW);
        styleType("split").attribute("orientation", "horizontal");
        replaceChildrenInternal(List.of(this.first, divider, this.second));
        updateBasis();
    }

    public UiNode firstPane() { return first; }
    public UiNode secondPane() { return second; }
    /** Add custom content or install a surface painter here. The divider owns pointer input. */
    public UiNode divider() { return divider; }
    public boolean vertical() { return vertical; }
    public int dividerSize() { return dividerSize; }
    public boolean disabled() { return disabled; }
    /** Requested first pane size. Layout constraints never overwrite the request. */
    public Length size() { return size; }
    public Length min() { return min; }
    public Length max() { return max; }

    public Split vertical(boolean vertical) {
        checkMutation();
        if (this.vertical == vertical) return this;
        this.vertical = vertical;
        // The main axis can change without a style change on the divider.
        if (divider.style.layoutStyle().flexBasis().isAuto()) updateBasis();
        style(s -> s.flexDirection(vertical ? FlexDirection.COLUMN : FlexDirection.ROW));
        attribute("orientation", vertical ? "vertical" : "horizontal");
        divider.dragCursor(vertical ? CursorShape.RESIZE_NS : CursorShape.RESIZE_EW);
        return this;
    }

    public Split dividerSize(int pixels) {
        checkMutation();
        if (pixels <= 0) throw new IllegalArgumentException("dividerSize must be positive");
        if (dividerSize == pixels) return this;
        dividerSize = pixels;
        divider.defaultStyle(s -> s.flexBasis(pixels));
        return this;
    }

    /** Hides the divider without disabling input in either pane. */
    public Split disabled(boolean disabled) {
        checkMutation();
        if (this.disabled == disabled) return this;
        setDisabled(disabled);
        divider.visible(!disabled);
        updateBasis();
        return this;
    }

    public Split disabled(ReadOnlyState<Boolean> state) {
        bindReplacing("disabled", state, value -> disabled(Boolean.TRUE.equals(value)));
        return this;
    }

    /** Sets the request in logical pixels or percent (0–100), without notifying listeners. */
    public Split size(Length size) {
        checkMutation();
        if (this.size.equals(size)) return this;
        this.size = checked(Objects.requireNonNull(size, "size must not be null"));
        updateBasis();
        return this;
    }

    /** Two-way binding. Dragging and keyboard adjustments preserve the current unit. */
    public Split size(State<Length> state) {
        bindReplacing("size", state, this::size);
        boundState = state;
        return this;
    }

    public Split min(Length min) {
        checkMutation();
        this.min = checked(Objects.requireNonNull(min, "min must not be null"));
        updateBasis();
        return this;
    }

    /** The upper limit wins if mixed units leave too little space for the lower limit. */
    public Split max(Length max) {
        checkMutation();
        this.max = checked(Objects.requireNonNull(max, "max must not be null"));
        updateBasis();
        return this;
    }

    /** Called only when the user changes the size. */
    public Split onChange(Consumer<Length> listener) {
        checkMutation();
        onChange = Objects.requireNonNull(listener);
        return this;
    }

    /** Called once on release after a change, or immediately after each keyboard adjustment. */
    public Split onCommit(Consumer<Length> listener) {
        checkMutation();
        onCommit = Objects.requireNonNull(listener);
        return this;
    }

    public Split onDragStart(Consumer<Length> listener) {
        checkMutation();
        onDragStart = Objects.requireNonNull(listener);
        return this;
    }

    /** Called after each captured drag movement, even when a limit prevents a change. */
    public Split onDragMove(Consumer<Length> listener) {
        checkMutation();
        onDragMove = Objects.requireNonNull(listener);
        return this;
    }

    /** Called once on release or loss of capture. Cancellation does not commit the size. */
    public Split onDragEnd(Consumer<Length> listener) {
        checkMutation();
        onDragEnd = Objects.requireNonNull(listener);
        return this;
    }

    private static Length checked(Length value) {
        if (value.isPx() && value.pixels() >= 0) return value;
        if (value.isPercent() && value.percent() >= 0 && value.percent() <= 100) return value;
        throw new IllegalArgumentException("Split requires non-negative pixels or 0–100 percent: " + value);
    }

    private Length dividerThickness(UiStyle style) {
        var layout = style.layoutStyle();
        if (!layout.flexBasis().isAuto()) return layout.flexBasis();
        return vertical ? layout.height() : layout.width();
    }

    // Flex percentages include the divider. Keep the adjustment in the layout expression so
    // resizing a parent (including another split) never needs a second layout pass.
    private Length basis(Length value) {
        if (disabled || value.isPx()) return value;
        Length thickness = dividerThickness(divider.style);
        if (thickness.isPercent() || thickness.isCalc()) return value.plus(thickness.times(-value.percent() / 100));
        return Length.calc(-value.resolve(thickness.isPx() ? thickness.pixels() : dividerSize), value.percent());
    }

    private void updateBasis() {
        Length preferred = basis(size);
        if (min != Length.ZERO) preferred = preferred.max(basis(min));
        // A non-growing first pane already shrinks to fit when its request exceeds 100%.
        Length constrained = max.percent() == 100 ? preferred : preferred.min(basis(max));
        first.style(s -> s.flexBasis(constrained));
    }

    private int extent(UiRect rect) { return vertical ? rect.height() : rect.width(); }

    private boolean updateFromUser(double pixels) {
        int available = extent(first.bounds) + extent(second.bounds);
        if (available == 0) return false;
        double clamped = Math.min(available, Math.min(max.resolve(available), Math.max(min.resolve(available), pixels)));
        // A cross-axis drag must not turn a rounded or constrained layout back into a new request.
        if (clamped == extent(first.bounds)) return false;
        Length next = size.isPx() ? Length.px((float) clamped) : Length.percent((float) (100 * clamped / available));
        if (size.equals(next)) return false;
        size(next);
        if (boundState != null) boundState.set(next);
        if (onChange != null) onChange.accept(next);
        return true;
    }

    private final class Divider extends UiNode {
        private double grabOffset;
        private boolean resizing, changed;

        Divider() {
            super(Node.column().center().overflow(Overflow.HIDDEN).flexBasis(DEFAULT_DIVIDER_SIZE).flexShrink(0), List.of());
        }

        @Override void onStyleChanged(UiStyle previous) {
            if (!dividerThickness(previous).equals(dividerThickness(style))) updateBasis();
        }

        @Override boolean isFocusableNode() { return true; }
        @Override boolean interceptsPointer(double x, double y) { return true; }
        @Override CursorShape defaultCursor(double x, double y) {
            return vertical ? CursorShape.RESIZE_NS : CursorShape.RESIZE_EW;
        }

        private double position(double x, double y) {
            UiRect content = Split.this.contentBounds();
            if (vertical) return y - content.top();
            return Split.this.isRtl() ? content.right() - x : x - content.left();
        }

        @Override boolean onMouseDown(double x, double y, int button) {
            if (button != 0) return false;
            grabOffset = position(x, y) - extent(first.bounds);
            return true;
        }

        @Override void onMouseCapture(int button) {
            if (button != 0) return;
            resizing = true;
            changed = false;
            if (onDragStart != null) onDragStart.accept(size);
        }

        @Override boolean onMouseDrag(double x, double y, int button, double dx, double dy) {
            if (!resizing) return false;
            changed |= updateFromUser(position(x, y) - grabOffset);
            if (resizing && onDragMove != null) onDragMove.accept(size);
            return true;
        }

        @Override boolean onMouseUp(double x, double y, int button, boolean inside) {
            if (!resizing) return false;
            finish(true);
            return true;
        }

        @Override void onMouseCancel(int button) {
            if (resizing) finish(false);
        }

        private void finish(boolean released) {
            resizing = false;
            try {
                if (released && changed && onCommit != null) onCommit.accept(size);
            } finally {
                if (onDragEnd != null) onDragEnd.accept(size);
            }
        }

        @Override boolean onKeyDown(UiKey key, int modifiers) {
            int current = extent(first.bounds);
            int step = KeyModifiers.has(modifiers, KeyModifiers.SHIFT) ? 10 : 1;
            int next;
            if (key == UiKey.HOME) next = 0;
            else if (key == UiKey.END) next = current + extent(second.bounds);
            else if (vertical && key == UiKey.UP) next = current - step;
            else if (vertical && key == UiKey.DOWN) next = current + step;
            else if (!vertical && key == UiKey.LEFT) next = current + (Split.this.isRtl() ? step : -step);
            else if (!vertical && key == UiKey.RIGHT) next = current + (Split.this.isRtl() ? -step : step);
            else return false;
            if (updateFromUser(next) && onCommit != null) onCommit.accept(size);
            return true;
        }

        @Override Integer backgroundColor(UiTheme theme, UiState state) {
            if (style.backgroundColor() != null) return style.backgroundColor();
            return resizing || (cssStates() & CssData.HOVER) != 0 ? theme.accentColor() : theme.controlBorder();
        }

        @Override void paintOverlay(PaintContext context) { paintFocusOutline(context); }
    }
}
