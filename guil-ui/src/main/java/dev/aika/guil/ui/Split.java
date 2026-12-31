package dev.aika.guil.ui;

import dev.aika.guil.BoxSizing;
import dev.aika.guil.Edges;
import dev.aika.guil.FlexDirection;
import dev.aika.guil.Layout;
import dev.aika.guil.Length;
import dev.aika.guil.Node;
import dev.aika.guil.Overflow;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Two clipped, retained panes with a focusable resize divider. The first pane starts at the
 * inline start (right in RTL), or at the top in vertical mode. Percentages refer to the
 * space left after the divider and gaps. Give the split a definite size, as for {@link Ui#responsive}.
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
    private float reserved = DEFAULT_DIVIDER_SIZE;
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

    private float extent(Layout box) { return vertical ? box.height() : box.width(); }
    private float extent(Edges edges) { return vertical ? edges.verticalSum() : edges.horizontalSum(); }

    private float contentExtent() {
        Layout box = layout.unroundedLayout();
        return extent(box) - extent(box.padding()) - extent(box.border())
            - (vertical ? box.scrollbarHeight() : box.scrollbarWidth());
    }

    // Only the space outside the two pane border boxes affects the percentage basis.
    // Never derive this from the panes' rounded sizes: those depend on the very ratio we set.
    @Override void onAfterLayout() {
        var axis = style.layoutStyle();
        float gap = (vertical ? axis.gapY() : axis.gapX()).resolve(contentExtent());
        float next = gap + extent(first.layout.unroundedLayout().margin()) + extent(second.layout.unroundedLayout().margin());
        if (divider.isEffectivelyVisible()) {
            Layout bar = divider.layout.unroundedLayout();
            next += gap + extent(bar) + extent(bar.margin());
        }
        if (reserved != next) {
            reserved = next;
            runtime.afterGeometry(this);
        }
    }

    @Override void onGeometryReady() { updateBasis(); }

    // Flex percentages use the whole content box. Keep the min/max expression in layout
    // so a resize can change the winning constraint without feeding pane sizes back into it.
    private Length basis(Length value) {
        return value.isPx() ? value : Length.calc(-value.resolve(reserved), value.percent());
    }

    private void updateBasis() {
        Length preferred = basis(size);
        if (min != Length.ZERO) preferred = preferred.max(basis(min));
        Length constrained = max.percent() == 100 ? preferred : preferred.min(basis(max));
        first.style(s -> s.boxSizing(BoxSizing.BORDER_BOX).flexBasis(constrained));
    }

    private boolean updateFromUser(double pixels, double current) {
        float available = contentExtent() - reserved;
        if (available <= 0) return false;
        double clamped = Math.min(available, Math.min(max.resolve(available), Math.max(min.resolve(available), pixels)));
        // The displayed edge did not move. Keep the original request, even at a fractional limit.
        if (Math.round((clamped - current) * (vertical || !isRtl() ? 1 : -1)) == 0) return false;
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

        // SNAPPED restarts rounding at each whole-pixel box on this axis. Accumulate
        // the displayed edge's rounding error only inside that coordinate system.
        private double currentSize() {
            boolean reverse = !vertical && Split.this.isRtl();
            // In RTL the first pane touches the divider's right edge, not its left.
            double correction = reverse ? layout.layout().width() - layout.unroundedLayout().width() : 0;
            for (Node node = layout; node != null; node = node.parent()) {
                Layout raw = node.unroundedLayout();
                if (node != layout && extent(raw) == Math.rint(extent(raw))) break;
                Layout displayed = node.layout();
                correction += vertical ? displayed.y() - raw.y() : displayed.x() - raw.x();
            }
            return extent(first.layout.unroundedLayout()) + (reverse ? -correction : correction);
        }

        @Override boolean onMouseDown(double x, double y, int button) {
            if (button != 0) return false;
            grabOffset = position(x, y) - currentSize();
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
            changed |= updateFromUser(position(x, y) - grabOffset, currentSize());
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
            double current = currentSize();
            int step = KeyModifiers.has(modifiers, KeyModifiers.SHIFT) ? 10 : 1;
            double next;
            if (key == UiKey.HOME) next = 0;
            else if (key == UiKey.END) next = contentExtent() - reserved;
            else if (vertical && key == UiKey.UP) next = current - step;
            else if (vertical && key == UiKey.DOWN) next = current + step;
            else if (!vertical && key == UiKey.LEFT) next = current + (Split.this.isRtl() ? step : -step);
            else if (!vertical && key == UiKey.RIGHT) next = current + (Split.this.isRtl() ? -step : step);
            else return false;
            if (updateFromUser(next, current) && onCommit != null) onCommit.accept(size);
            return true;
        }

        @Override Integer backgroundColor(UiTheme theme, UiState state) {
            if (style.backgroundColor() != null) return style.backgroundColor();
            return resizing || (gcssStates() & GcssData.HOVER) != 0 ? theme.accentColor() : theme.controlBorder();
        }

        @Override void paintOverlay(PaintContext context) { paintFocusOutline(context); }
    }
}
