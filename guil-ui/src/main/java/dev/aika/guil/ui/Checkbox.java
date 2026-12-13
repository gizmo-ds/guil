package dev.aika.guil.ui;

import dev.aika.guil.Align;
import dev.aika.guil.Node;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/** A focusable boolean toggle control with a checkbox indicator and label. */
public final class Checkbox extends UiNode {
    private static final int BOX_SIZE = 12;

    private final UiNode boxNode;
    private UiNode labelNode;
    private boolean checked;
    private State<Boolean> boundState;
    private Consumer<Boolean> onChange;
    private CustomPainter painter;

    Checkbox(String label) {
        this(new UiNode(Node.leaf().size(BOX_SIZE, BOX_SIZE), List.of(), false),
            TextNode.plain(Objects.requireNonNull(label, "label must not be null"), false));
    }

    Checkbox(HostText label) {
        this(new UiNode(Node.leaf().size(BOX_SIZE, BOX_SIZE), List.of(), false),
            new HostTextNode(Objects.requireNonNull(label, "label must not be null")));
    }

    private Checkbox(UiNode boxNode, UiNode labelNode) {
        super(Node.row(boxNode.layout, labelNode.layout).gap(6).alignItems(Align.CENTER).padding(2, 4),
            List.of(boxNode, labelNode), false);
        this.boxNode = boxNode;
        this.labelNode = labelNode;
    }

    public boolean checked() { return checked; }

    /** Unclipped indicator box in the same untransformed space as {@link #bounds()}. */
    public UiRect indicatorBounds() { return boxNode.bounds(); }

    public Checkbox checked(boolean checked) {
        checkMutation();
        this.checked = checked;
        return this;
    }

    /** Two-way reactive binding to a boolean {@link State}. */
    public Checkbox checked(State<Boolean> state) {
        Objects.requireNonNull(state, "state must not be null");
        bindReplacing("checked", state, value -> checked(Boolean.TRUE.equals(value)));
        this.boundState = state;
        return this;
    }

    public Checkbox label(String label) {
        Objects.requireNonNull(label, "label must not be null");
        if (labelNode instanceof TextNode textNode) {
            textNode.text(label);
        } else {
            UiNode next = TextNode.plain(label, false);
            setChildrenInternal(List.of(boxNode, next));
            labelNode = next;
        }
        return this;
    }

    public Checkbox onChange(Consumer<Boolean> listener) {
        Objects.requireNonNull(listener, "listener must not be null");
        checkMutation();
        this.onChange = listener;
        return this;
    }

    public Checkbox disabled(boolean disabled) { setDisabled(disabled); return this; }
    public Checkbox disabled(ReadOnlyState<Boolean> state) { bindDisabled(state); return this; }
    public boolean disabled() { return disabled; }

    public Checkbox painter(CustomPainter painter) {
        checkMutation();
        this.painter = painter;
        return this;
    }

    @Override public Checkbox style(Consumer<UiStyle.Builder> editor) { super.style(editor); return this; }
    @Override public Checkbox style(UiStyle style) { super.style(style); return this; }
    @Override public Checkbox visible(boolean visible) { super.visible(visible); return this; }
    @Override public Checkbox visible(ReadOnlyState<Boolean> state) { super.visible(state); return this; }

    private void toggle() {
        if (disabled) return;
        boolean next = !checked;
        checked = next;
        if (boundState != null) boundState.set(next);
        if (runtime != null) runtime.feedback(UiHost.Feedback.CHECKBOX_TOGGLE, this);
        if (onChange != null) onChange.accept(next);
    }

    @Override CursorShape defaultCursor(double x, double y) {
        return CursorShape.POINTER;
    }

    @Override boolean isFocusableNode() { return true; }

    @Override
    boolean onMouseDown(double x, double y, int button) { return button == 0 && !disabled; }

    @Override
    boolean onMouseUp(double x, double y, int button, boolean inside) {
        if (button == 0 && !disabled && inside) { toggle(); return true; }
        return false;
    }

    @Override
    boolean onKeyDown(UiKey key, int modifiers) {
        if (!disabled && (key == UiKey.ENTER || key == UiKey.SPACE)) { toggle(); return true; }
        return false;
    }

    @Override
    void paintSelf(PaintContext context) {
        super.paintSelf(context);
        if (context.visibleBounds().isEmpty()) return;
        CustomPainter delegate = painter != null ? painter : context.theme().checkboxPainter();
        if (delegate != null) { delegate.paint(context); return; }
        UiRect box = boxNode.visibleBounds;
        if (!box.isEmpty()) {
            UiTheme theme = context.theme();
            PaintCanvas canvas = context.canvas();
            canvas.fillRect(box.left(), box.top(), box.right(), box.bottom(), theme.controlBackground());
            drawOutline(canvas, indicatorBounds(), box,
                context.focused() && !context.disabled() ? theme.controlFocusedBorder() : theme.controlBorder());
            if (checked && box.width() > 4 && box.height() > 4) {
                canvas.fillRect(box.left() + 2, box.top() + 2, box.right() - 2, box.bottom() - 2,
                    context.disabled() ? theme.disabledTextColor() : theme.accentColor());
            }
        }
        paintFocusOutline(context);
    }
}
