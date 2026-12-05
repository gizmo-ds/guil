package dev.aika.guil.ui;

import dev.aika.guil.Measure;
import dev.aika.guil.Node;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Extensible UI node supporting custom {@link Measure} callbacks, custom {@link CustomPainter} rendering,
 * layout synchronization hooks (e.g. bridging native host widgets such as Minecraft {@code AbstractWidget}),
 * and custom {@link CustomInputHandler} event handling.
 */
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

    /** Sets or clears the measurement callback on this node (only allowed when it has no children). */
    public CustomNode measure(Measure measure) {
        if (runtime != null) runtime.checkUserMutation();
        if (measure != null && !children.isEmpty()) {
            throw new IllegalArgumentException("Cannot set a Measure on a CustomNode that has children");
        }
        layout.measure(measure);
        if (runtime != null) runtime.markLayoutDirty();
        return this;
    }

    /** Marks this node's measurement as stale. */
    public CustomNode invalidateMeasure() {
        if (runtime != null) runtime.checkUserMutation();
        layout.invalidateMeasure();
        if (runtime != null) runtime.markLayoutDirty();
        return this;
    }

    /** Sets or clears the custom painter invoked when rendering this node. */
    public CustomNode onPaint(CustomPainter painter) {
        if (runtime != null) runtime.checkUserMutation();
        this.painter = painter;
        return this;
    }

    /** Sets or clears a layout callback invoked whenever bounds are updated after layout. */
    public CustomNode onLayout(Consumer<CustomNode> callback) {
        if (runtime != null) runtime.checkUserMutation();
        this.onLayout = callback;
        return this;
    }

    /** Sets or clears the input handler receiving pointer, scroll, and keyboard events. */
    public CustomNode onInput(CustomInputHandler handler) {
        if (runtime != null) runtime.checkUserMutation();
        this.inputHandler = handler;
        return this;
    }

    /** Sets whether this node participates in keyboard Tab focus traversal. */
    public CustomNode focusable(boolean focusable) {
        if (runtime != null) runtime.checkUserMutation();
        if (this.focusable == focusable) return this;
        this.focusable = focusable;
        if (runtime != null) runtime.nodeAvailabilityChanged(this);
        return this;
    }

    public boolean focusable() { return focusable; }

    /** Sets whether this node is disabled. */
    public CustomNode disabled(boolean disabled) {
        if (runtime != null) runtime.checkUserMutation();
        if (this.disabled == disabled) return this;
        this.disabled = disabled;
        if (runtime != null) runtime.nodeAvailabilityChanged(this);
        return this;
    }

    /** Reactively binds disabled state. */
    public CustomNode disabled(State<Boolean> state) {
        bind(state, value -> disabled(Boolean.TRUE.equals(value)));
        return this;
    }

    public boolean disabled() { return disabled; }

    @Override
    public CustomNode style(Consumer<UiStyle.Builder> editor) {
        super.style(editor);
        return this;
    }

    @Override
    public CustomNode visible(boolean visible) {
        super.visible(visible);
        return this;
    }

    @Override
    public CustomNode visible(State<Boolean> state) {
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
        return inputHandler != null && inputHandler.onMouseUp(this, x, y, button);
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
    boolean onKeyDown(UiKey key, boolean shift) {
        return inputHandler != null && !disabled && inputHandler.onKeyDown(this, key, shift);
    }

    @Override
    boolean onCharTyped(char codePoint) {
        return inputHandler != null && !disabled && inputHandler.onCharTyped(this, codePoint);
    }
}
