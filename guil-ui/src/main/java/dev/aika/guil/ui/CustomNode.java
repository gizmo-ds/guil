package dev.aika.guil.ui;

import dev.aika.guil.Measure;
import dev.aika.guil.Node;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/** Extensible UI node with custom measurement, painting, post-layout callbacks, and input hooks. */
public final class CustomNode extends UiNode {
    private CustomPainter painter;
    private CustomInputHandler inputHandler;
    private Consumer<CustomNode> onLayout;
    private boolean focusable;
    private boolean disabled;

    CustomNode() {
        super(Node.leaf(), List.of(), true);
    }

    CustomNode(Measure measure, CustomPainter painter) {
        super(measure == null ? Node.leaf() : Node.leaf(measure), List.of(), true);
        this.painter = painter;
    }

    /** Sets or clears the measurement callback (requires no children). */
    public CustomNode measure(Measure measure) {
        if (runtime != null) runtime.checkUserMutation();
        if (measure != null && !children.isEmpty()) {
            throw new IllegalArgumentException("Cannot set a Measure on a CustomNode that has children");
        }
        layout.measure(measure);
        if (runtime != null) runtime.markLayoutDirty();
        return this;
    }

    public CustomNode invalidateMeasure() {
        if (runtime != null) runtime.checkUserMutation();
        layout.invalidateMeasure();
        if (runtime != null) runtime.markLayoutDirty();
        return this;
    }

    public CustomNode onPaint(CustomPainter painter) {
        if (runtime != null) runtime.checkUserMutation();
        this.painter = painter;
        return this;
    }

    /** Invoked after layout updates this node's bounds. */
    public CustomNode onLayout(Consumer<CustomNode> callback) {
        if (runtime != null) runtime.checkUserMutation();
        this.onLayout = callback;
        return this;
    }

    public CustomNode onInput(CustomInputHandler handler) {
        if (runtime != null) runtime.checkUserMutation();
        this.inputHandler = handler;
        if (runtime != null) runtime.nodeAvailabilityChanged(this);
        return this;
    }

    /** Controls whether this node participates in Tab focus traversal. */
    public CustomNode focusable(boolean focusable) {
        if (runtime != null) runtime.checkUserMutation();
        if (this.focusable == focusable) return this;
        this.focusable = focusable;
        if (runtime != null) runtime.nodeAvailabilityChanged(this);
        return this;
    }

    public boolean focusable() { return focusable; }

    public CustomNode disabled(boolean disabled) {
        if (runtime != null) runtime.checkUserMutation();
        if (this.disabled == disabled) return this;
        this.disabled = disabled;
        if (runtime != null) runtime.nodeAvailabilityChanged(this);
        return this;
    }

    public CustomNode disabled(ReadOnlyState<Boolean> state) {
        bindReplacing("disabled", state, value -> disabled(Boolean.TRUE.equals(value)));
        return this;
    }

    public boolean disabled() { return disabled; }

    @Override
    public CustomNode style(Consumer<UiStyle.Builder> editor) {
        super.style(editor);
        return this;
    }

    @Override
    public CustomNode style(UiStyle style) {
        super.style(style);
        return this;
    }

    @Override
    public CustomNode visible(boolean visible) {
        super.visible(visible);
        return this;
    }

    @Override
    public CustomNode visible(ReadOnlyState<Boolean> state) {
        super.visible(state);
        return this;
    }

    @Override
    boolean isFocusableNode() { return focusable; }

    @Override
    boolean isEnabled() { return !disabled; }

    @Override
    boolean isInteractiveHit() { return focusable || inputHandler != null; }

    @Override
    boolean isScrollable() { return inputHandler != null; }

    @Override
    void onAfterLayout() {
        if (onLayout != null) {
            onLayout.accept(this);
        }
    }

    @Override
    void paintSelf(PaintContext context) {
        super.paintSelf(context);
        if (painter != null && !context.visibleBounds().isEmpty()) {
            painter.paint(context);
        }
    }

    @Override
    boolean onMouseDown(double x, double y, int button) {
        return inputHandler != null && !disabled && inputHandler.onMouseDown(this, x, y, button);
    }

    @Override
    boolean onMouseUp(double x, double y, int button, boolean inside) {
        return inputHandler != null && inputHandler.onMouseUp(this, x, y, button, inside);
    }

    @Override
    boolean onMouseMove(double x, double y) {
        return inputHandler != null && !disabled && inputHandler.onMouseMove(this, x, y);
    }

    @Override
    boolean onMouseDrag(double x, double y, int button, double deltaX, double deltaY) {
        return inputHandler != null && !disabled && inputHandler.onMouseDrag(this, x, y, button, deltaX, deltaY);
    }

    @Override
    boolean onMouseScroll(double x, double y, double deltaX, double deltaY) {
        return inputHandler != null && !disabled && inputHandler.onMouseScroll(this, x, y, deltaX, deltaY);
    }

    @Override
    boolean onKeyDown(UiKey key, int modifiers) {
        return inputHandler != null && !disabled && inputHandler.onKeyDown(this, key, modifiers);
    }

    @Override
    boolean onCharTyped(int codePoint) {
        return inputHandler != null && !disabled && inputHandler.onCharTyped(this, codePoint);
    }
}
