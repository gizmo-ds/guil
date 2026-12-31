package dev.aika.guil.ui;

import dev.aika.guil.Align;
import dev.aika.guil.Node;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

/** Shared layout, state binding and activation for checkboxes and switches. */
abstract class ToggleControl<S extends ToggleControl<S>> extends FluentNode<S> {
    private final UiNode slot;
    private UiNode labelNode;
    private boolean checked;
    private State<Boolean> boundState;
    private Consumer<Boolean> onChange;
    private CustomPainter painter;

    ToggleControl(int width, int height, UiNode labelNode) {
        this(new UiNode(Node.leaf().size(width, height), List.of(), false), labelNode);
    }

    private ToggleControl(UiNode slot, UiNode labelNode) {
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

    public boolean checked() { return checked; }
    public boolean disabled() { return disabled; }

    public S checked(boolean value) {
        checkMutation();
        if (checked == value) return self();
        checked = value;
        if (runtime != null) runtime.invalidateHover();
        gcssState(GcssData.CHECKED, value);
        onCheckedChanged();
        return self();
    }

    void onCheckedChanged() { }

    /** Two-way reactive binding to a boolean {@link State}. */
    public S checked(State<Boolean> state) {
        bindReplacing("checked", state, value -> checked(Boolean.TRUE.equals(value)));
        boundState = state;
        return self();
    }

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

    public <T> S label(ReadOnlyState<T> state, Function<? super T, String> formatter) {
        return labelContent(state, Labels.plain(formatter));
    }

    /** Binds a rich or native label, replacing the previous binding for this label. */
    public <T> S labelContent(ReadOnlyState<T> state, Function<? super T, ? extends TextContent> formatter) {
        Objects.requireNonNull(formatter, "formatter must not be null");
        bindReplacing("label", state, value -> label(formatter.apply(value)));
        return self();
    }

    /** Called after a user toggle, not for programmatic changes. */
    public S onChange(Consumer<Boolean> listener) {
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

    void updateFromUser(boolean next) {
        checked(next);
        if (boundState != null) boundState.set(next);
        if (runtime != null) runtime.feedback(UiHost.Feedback.TOGGLE, this);
        if (onChange != null) onChange.accept(next);
    }

    @Override CursorShape defaultCursor(double x, double y) { return CursorShape.POINTER; }
    @Override boolean isFocusableNode() { return true; }
    @Override boolean onMouseDown(double x, double y, int button) { return button == 0 && !disabled; }

    @Override
    boolean onMouseUp(double x, double y, int button, boolean inside) {
        if (button != 0 || disabled || !inside) return false;
        updateFromUser(!checked);
        return true;
    }

    @Override
    boolean onKeyDown(UiKey key, int modifiers) {
        if (disabled || (key != UiKey.ENTER && key != UiKey.SPACE)) return false;
        updateFromUser(!checked);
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
