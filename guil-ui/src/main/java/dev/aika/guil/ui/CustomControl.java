package dev.aika.guil.ui;

import dev.aika.guil.Node;

import java.util.List;
import java.util.function.Consumer;

abstract class CustomControl<S extends CustomControl<S>> extends FluentNode<S> {
    private CustomPainter painter;
    private CustomInputHandler inputHandler;
    private Consumer<S> onLayout;
    private boolean focusable;

    CustomControl(Node layout, CustomPainter painter) {
        super(layout, List.of(), true);
        this.painter = painter;
    }

    /** Sets or clears the painter for this node. */
    public S painter(CustomPainter painter) { checkMutation(); this.painter = painter; return self(); }

    /** Invoked after layout updates this node's bounds. */
    public S onLayout(Consumer<S> callback) { checkMutation(); onLayout = callback; return self(); }

    public S onInput(CustomInputHandler handler) {
        checkMutation();
        inputHandler = handler;
        notifyAvailability();
        return self();
    }

    /** Controls whether this node participates in Tab focus traversal. */
    public S focusable(boolean focusable) {
        checkMutation();
        if (this.focusable != focusable) { this.focusable = focusable; notifyAvailability(); }
        return self();
    }

    public boolean focusable() { return focusable; }
    public S disabled(boolean disabled) { setDisabled(disabled); return self(); }
    public S disabled(ReadOnlyState<Boolean> state) { bindDisabled(state); return self(); }
    public boolean disabled() { return disabled; }

    @Override boolean isFocusableNode() { return focusable; }
    @Override boolean capturesTextInput() { return inputHandler != null && inputHandler.capturesTextInput(this); }
    @Override boolean isInteractiveHit() { return focusable || inputHandler != null; }
    @Override boolean isScrollable() { return inputHandler != null; }
    @Override void onAfterLayout() { if (onLayout != null) onLayout.accept(self()); }

    @Override
    void paintSelf(PaintContext context) {
        super.paintSelf(context);
        if (painter != null && !context.visibleBounds().isEmpty()) painter.paint(context);
    }

    @Override boolean onMouseDown(double x, double y, int button) { return inputHandler != null && !disabled && inputHandler.onMouseDown(this, x, y, button); }
    @Override boolean onMouseUp(double x, double y, int button, boolean inside) { return inputHandler != null && inputHandler.onMouseUp(this, x, y, button, inside); }
    @Override boolean onMouseMove(double x, double y) { return inputHandler != null && !disabled && inputHandler.onMouseMove(this, x, y); }
    @Override boolean onMouseDrag(double x, double y, int button, double deltaX, double deltaY) { return inputHandler != null && !disabled && inputHandler.onMouseDrag(this, x, y, button, deltaX, deltaY); }
    @Override boolean onMouseScroll(double x, double y, double deltaX, double deltaY) { return inputHandler != null && !disabled && inputHandler.onMouseScroll(this, x, y, deltaX, deltaY); }
    @Override boolean onKeyDown(UiKeyEvent event) { return inputHandler != null && !disabled && inputHandler.onKeyDown(this, event); }
    @Override boolean onKeyUp(UiKeyEvent event) { return inputHandler != null && !disabled && inputHandler.onKeyUp(this, event); }
    @Override boolean onCharTyped(int codePoint) { return inputHandler != null && !disabled && inputHandler.onCharTyped(this, codePoint); }
}
