package dev.aika.guil.ui;

import dev.aika.guil.Align;
import dev.aika.guil.Node;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

/** Shared indicator slot, optional label and activation for toggles and radios. */
abstract class ChoiceControl<S extends ChoiceControl<S, T>, T> extends FluentNode<S> {
    private final UiNode slot;
    private UiNode labelNode;
    private Consumer<T> onChange;
    private CustomPainter painter;

    ChoiceControl(int width, int height, UiNode labelNode) {
        this(new UiNode(Node.leaf().size(width, height), List.of(), false), labelNode);
    }

    private ChoiceControl(UiNode slot, UiNode labelNode) {
        super((labelNode == null ? Node.row(slot.layout) : Node.row(slot.layout, labelNode.layout)).alignItems(Align.CENTER),
            labelNode == null ? List.of(slot) : List.of(slot, labelNode), false);
        this.slot = slot;
        if (labelNode != null) this.labelNode = labelNode.partOf(this, "label");
        else declareChildPart("label");
    }

    final UiRect slotBounds() { return slot.isEffectivelyVisible() ? slot.bounds() : UiRect.EMPTY; }

    // Reserve the part's GCSS box in the row without painting a second surface.
    final void sizeSlot(String part, int width, int height) {
        var layout = partStyle(part).layoutStyle();
        var style = layout.toBuilder().border(0);
        if (layout.width().isAuto()) style.width(width);
        if (layout.height().isAuto()) style.height(height);
        slot.applyStyle(UiStyle.fromLayout(style.build()));
    }

    public boolean disabled() { return disabled; }

    public S label(String label) { return label(RichText.plain(label)); }

    public S label(TextContent label) {
        if (labelNode == null) {
            UiNode next = Labels.create(label).partOf(this, "label");
            replaceChildrenInternal(List.of(slot, next));
            labelNode = next;
        } else {
            labelNode = Labels.update(this, labelNode, label);
        }
        return self();
    }

    public <V> S label(ReadOnlyState<V> state, Function<? super V, String> formatter) {
        return labelContent(state, Labels.plain(formatter));
    }

    /** Binds a rich or native label, replacing the previous binding for this label. */
    public <V> S labelContent(ReadOnlyState<V> state, Function<? super V, ? extends TextContent> formatter) {
        return Labels.bind(this, state, formatter, this::label);
    }

    /** Called after a user change, not for programmatic changes. */
    public S onChange(Consumer<T> listener) {
        checkMutation();
        onChange = Objects.requireNonNull(listener, "listener must not be null");
        return self();
    }

    public S disabled(boolean disabled) { setDisabled(disabled); return self(); }
    public S disabled(ReadOnlyState<Boolean> state) { bindDisabled(state); return self(); }

    public S painter(CustomPainter painter) {
        checkMutation();
        this.painter = painter;
        return self();
    }

    final void notifyUserChange(T value) {
        if (runtime != null) runtime.feedback(UiHost.Feedback.TOGGLE, this);
        if (onChange != null) onChange.accept(value);
    }

    abstract void selectFromUser();

    @Override CursorShape defaultCursor(double x, double y) { return CursorShape.POINTER; }
    @Override boolean isFocusableNode() { return true; }
    @Override boolean onMouseDown(double x, double y, int button) { return button == 0 && !disabled; }

    @Override
    boolean onMouseUp(double x, double y, int button, boolean inside) {
        if (button != 0 || disabled || !inside) return false;
        selectFromUser();
        return true;
    }

    @Override
    boolean onKeyDown(UiKey key, int modifiers) {
        if (disabled || (key != UiKey.ENTER && key != UiKey.SPACE)) return false;
        selectFromUser();
        return true;
    }

    abstract void paintIndicator(PaintContext context);

    @Override
    void paintSelf(PaintContext context) {
        if (context.visibleBounds().isEmpty()) return;
        if (painter == null) paintControl(context);
        else context.paintWith(painter, null, this::paintControl);
    }

    private void paintControl(PaintContext context) {
        super.paintSelf(context);
        paintIndicator(context);
        paintFocusOutline(context);
    }
}
