package dev.aika.guil.ui;

import dev.aika.guil.Node;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/** Preserves the concrete control type across UiNode operations that return this node. */
public abstract class FluentNode<S extends FluentNode<S>> extends UiNode {
    FluentNode(Node layout, List<UiNode> initialChildren, boolean acceptsChildren) {
        super(layout, initialChildren, acceptsChildren);
    }

    abstract S self();

    @Override
    public S theme(UiTheme theme) {
        super.theme(theme);
        return self();
    }

    @Override
    public S style(Consumer<UiStyle.Builder> editor) {
        super.style(editor);
        return self();
    }

    @Override
    public S style(UiStyle style) {
        super.style(style);
        return self();
    }

    @Override
    public S clip() {
        super.clip();
        return self();
    }

    @Override
    public S tooltip(Supplier<UiNode> content) {
        super.tooltip(content);
        return self();
    }

    @Override
    public S hostTooltip(TooltipPainter painter) {
        super.hostTooltip(painter);
        return self();
    }

    @Override
    public S tooltipDelay(long milliseconds) {
        super.tooltipDelay(milliseconds);
        return self();
    }

    @Override
    public S cursor(CursorShape shape) {
        super.cursor(shape);
        return self();
    }

    @Override
    public S cursorResolver(CursorResolver resolver) {
        super.cursorResolver(resolver);
        return self();
    }

    @Override
    public S dragCursor(CursorShape shape) {
        super.dragCursor(shape);
        return self();
    }

    @Override
    public S onClick(Runnable action) {
        super.onClick(action);
        return self();
    }

    @Override
    public S onClick(int button, Runnable action) {
        super.onClick(button, action);
        return self();
    }

    @Override
    public S onRightClick(Runnable action) {
        super.onRightClick(action);
        return self();
    }

    @Override
    public S onHover(Consumer<Boolean> listener) {
        super.onHover(listener);
        return self();
    }

    @Override
    public S onDrag(int button, DragHandler handler) {
        super.onDrag(button, handler);
        return self();
    }

    @Override
    public S visible(boolean visible) {
        super.visible(visible);
        return self();
    }

    @Override
    public S visible(ReadOnlyState<Boolean> state) {
        super.visible(state);
        return self();
    }

    @Override
    public S panelBackground(boolean enabled) {
        super.panelBackground(enabled);
        return self();
    }

    @Override
    public S inputEnabled(boolean enabled) {
        super.inputEnabled(enabled);
        return self();
    }

    @Override
    public S inputEnabled(ReadOnlyState<Boolean> state) {
        super.inputEnabled(state);
        return self();
    }

    @Override
    public <T> S bindStyle(ReadOnlyState<T> state, BiConsumer<T, UiStyle.Builder> updater) {
        super.bindStyle(state, updater);
        return self();
    }

    @Override
    public S visual(Consumer<Visual.Builder> editor) {
        super.visual(editor);
        return self();
    }

    @Override
    public S transformOrigin(double x, double y) {
        super.transformOrigin(x, y);
        return self();
    }

    @Override
    public S visualWhen(UiState state, Consumer<Visual.Builder> editor) {
        super.visualWhen(state, editor);
        return self();
    }

    @Override
    public <T> S bindVisual(ReadOnlyState<T> state, BiConsumer<T, Visual.Builder> updater) {
        super.bindVisual(state, updater);
        return self();
    }

    @Override
    public S transition(Transition transition) {
        super.transition(transition);
        return self();
    }

    @Override
    public <T> S bindChildren(ReadOnlyState<T> state, Function<T, List<? extends UiNode>> builder) {
        super.bindChildren(state, builder);
        return self();
    }

    @Override
    public <T> S bind(ReadOnlyState<T> state, Consumer<T> onChange) {
        super.bind(state, onChange);
        return self();
    }

    @Override
    public S add(UiNode... nodes) {
        super.add(nodes);
        return self();
    }

    @Override
    public S remove(UiNode child) {
        super.remove(child);
        return self();
    }

    @Override
    public S replaceChildren(UiNode... nodes) {
        super.replaceChildren(nodes);
        return self();
    }

    @Override
    public S replaceChildren(List<? extends UiNode> nodes) {
        super.replaceChildren(nodes);
        return self();
    }

    @Override
    public S clearChildren() {
        super.clearChildren();
        return self();
    }
}
