package dev.aika.guil.ui;

import dev.aika.guil.Node;
import dev.aika.guil.ui.animation.UiState;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

/** A focusable, primary-pointer and keyboard-activatable button control. */
public sealed class Button extends UiNode permits IndicatorButton, Dropdown.Option {
    private UiNode labelNode;
    private Runnable internalAction;
    private Runnable onClick;
    private CustomPainter painter;
    private boolean focusable = true;

    Button(String label) {
        this(TextNode.plain(Objects.requireNonNull(label, "label must not be null"), false), false);
    }

    Button(RichText label) {
        this(new TextNode(Objects.requireNonNull(label, "label must not be null"), false), false);
    }

    Button(HostText label) {
        this(new HostTextNode(Objects.requireNonNull(label, "label must not be null")), false);
    }

    Button(UiNode... content) {
        this(validateDetachedChildren(content), Arrays.asList(content), null, true);
    }

    private Button(UiNode labelNode, boolean acceptsChildren) {
        this(new Node[]{labelNode.layout}, List.of(labelNode), labelNode, acceptsChildren);
    }

    Button(Node[] layoutChildren, List<UiNode> content, UiNode labelNode, boolean acceptsChildren) {
        super(Node.row(layoutChildren).center().padding(4, 8), content, acceptsChildren);
        this.labelNode = labelNode;
    }

    /** Installs the composite control's behavior before the replaceable click listener. */
    void internalAction(Runnable action) {
        checkMutation();
        internalAction = Objects.requireNonNull(action, "action must not be null");
    }

    /**
     * Replaces the click listener. On a {@link Dropdown} or {@link CycleButton} trigger,
     * the listener runs after the menu opens or the selection advances.
     */
    @Override
    public Button onClick(Runnable action) {
        Objects.requireNonNull(action, "action must not be null");
        checkMutation();
        onClick = action;
        return this;
    }

    public Button label(String label) {
        Objects.requireNonNull(label, "label must not be null");
        if (labelNode instanceof TextNode textNode) {
            textNode.text(label);
        } else {
            UiNode next = TextNode.plain(label, false);
            if (labelNode == null) add(next);
            else setChildrenInternal(List.of(next));
            labelNode = next;
        }
        return this;
    }

    public <T> Button label(ReadOnlyState<T> state, Function<T, String> formatter) {
        Objects.requireNonNull(formatter, "formatter must not be null");
        bindReplacing("label", state,
            value -> label(Objects.requireNonNull(formatter.apply(value), "formatted label must not be null")));
        return this;
    }

    /** Overrides the theme's surface painter for this button. */
    public Button painter(CustomPainter painter) {
        checkMutation();
        this.painter = painter;
        return this;
    }

    @Override public Button style(Consumer<UiStyle.Builder> editor) { super.style(editor); return this; }
    @Override public Button style(UiStyle style) { super.style(style); return this; }
    @Override public Button visible(boolean visible) { super.visible(visible); return this; }
    @Override public Button visible(ReadOnlyState<Boolean> state) { super.visible(state); return this; }

    public Button disabled(boolean disabled) { setDisabled(disabled); return this; }
    public Button disabled(ReadOnlyState<Boolean> state) { bindDisabled(state); return this; }
    public boolean disabled() { return disabled; }

    /** Lets a composite control manage keyboard focus for its own pointer targets. */
    Button managedFocus() { focusable = false; return this; }

    @Override CursorShape defaultCursor(double x, double y) {
        return CursorShape.POINTER;
    }

    @Override boolean isFocusableNode() { return focusable; }
    @Override boolean isInteractiveHit() { return true; }

    @Override
    boolean onMouseDown(double x, double y, int button) { return button == 0 && !disabled; }

    @Override
    boolean onMouseUp(double x, double y, int button, boolean inside) {
        if (button == 0 && !disabled && inside) { activate(); return true; }
        return false;
    }

    @Override
    boolean onKeyDown(UiKey key, int modifiers) {
        if (!disabled && (key == UiKey.ENTER || key == UiKey.SPACE)) { activate(); return true; }
        return false;
    }

    private void activate() {
        if (runtime != null) runtime.feedback(UiHost.Feedback.BUTTON_CLICK, this);
        if (internalAction != null) internalAction.run();
        if (onClick != null) onClick.run();
    }

    @Override
    void paintSelf(PaintContext context) {
        UiRect visible = context.visibleBounds();
        if (visible.isEmpty()) return;
        CustomPainter delegate = painter != null ? painter : themePainter(context.theme());
        if (delegate != null) { delegate.paint(context); return; }

        UiTheme theme = context.theme();
        UiState state = context.disabled() ? UiState.DISABLED : context.pressed() ? UiState.PRESSED
            : context.hovered() ? UiState.HOVERED : null;
        Integer bg = visuals == null ? backgroundColor(theme, state) : paintedBackground(context);
        if (bg != null) context.canvas().fillRect(visible.left(), visible.top(), visible.right(), visible.bottom(), bg);
        paintFocusOutline(context);
    }

    CustomPainter themePainter(UiTheme theme) { return theme.buttonPainter(); }

    @Override
    Integer backgroundColor(UiTheme theme, UiState state) {
        if (state == UiState.DISABLED) return style.disabledBackgroundColor() != null ? style.disabledBackgroundColor() : theme.buttonDisabledBackground();
        if (state == UiState.PRESSED) return style.pressedBackgroundColor() != null ? style.pressedBackgroundColor() : theme.buttonPressedBackground();
        if (state == UiState.HOVERED) return style.hoverBackgroundColor() != null ? style.hoverBackgroundColor() : theme.buttonHoverBackground();
        return style.backgroundColor() != null ? style.backgroundColor() : theme.buttonBackground();
    }
}
