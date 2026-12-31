package dev.aika.guil.ui;

import dev.aika.guil.Node;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/** A focusable, primary-pointer and keyboard-activatable button control. */
public class Button extends FluentNode<Button> {
    @Override
    Button self() { return this; }

    @Override String defaultStyleType() { return "button"; }

    private UiNode labelNode;
    private Runnable internalAction;
    private Runnable onClick;
    private CustomPainter painter;
    private boolean focusable = true;

    Button(String label) {
        this(RichText.plain(label));
    }

    Button(TextContent label) {
        this(Labels.create(label), false);
    }

    Button(UiNode... content) {
        this(validateDetachedChildren(content), Arrays.asList(content), null, true);
    }

    private Button(UiNode labelNode, boolean acceptsChildren) {
        this(new Node[]{labelNode.layout}, List.of(labelNode), labelNode, acceptsChildren);
    }

    Button(Node[] layoutChildren, List<UiNode> content, UiNode labelNode, boolean acceptsChildren) {
        super(Node.row(layoutChildren).center(), content, acceptsChildren);
        this.labelNode = labelNode;
        if (labelNode != null) labelNode.partOf(this, "label");
        else declareChildPart("label");
    }

    /** Installs the composite control's behavior before the replaceable click listener. */
    void internalAction(Runnable action) {
        checkMutation();
        internalAction = Objects.requireNonNull(action, "action must not be null");
    }

    /**
     * Replaces the click listener. On a menu or cycling trigger,
     * the listener runs after the menu opens or the selection advances.
     */
    @Override
    public Button onClick(Runnable action) {
        Objects.requireNonNull(action, "action must not be null");
        checkMutation();
        onClick = action;
        return this;
    }

    public Button label(String label) { return label(RichText.plain(label)); }

    public Button label(TextContent label) {
        labelNode = Labels.update(this, labelNode, label);
        return this;
    }

    public <T> Button label(ReadOnlyState<T> state, Function<? super T, String> formatter) {
        return labelContent(state, Labels.plain(formatter));
    }

    /** Binds a rich or native label, replacing the previous binding for this label. */
    public <T> Button labelContent(ReadOnlyState<T> state, Function<? super T, ? extends TextContent> formatter) {
        Objects.requireNonNull(formatter, "formatter must not be null");
        bindReplacing("label", state, value -> label(formatter.apply(value)));
        return this;
    }

    /** Replaces this button's own painting, not its children. Pass null to restore default painting. */
    public Button painter(CustomPainter painter) {
        checkMutation();
        this.painter = painter;
        return this;
    }

    /** Buttons always keep their own surface. */
    @Override public Button panelBackground(boolean enabled) { return super.panelBackground(false); }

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
        if (context.visibleBounds().isEmpty()) return;
        if (painter == null) paintControl(context);
        else context.paintWith(painter, null, this::paintControl);
    }

    private void paintControl(PaintContext context) {
        super.paintSelf(context);
        paintFocusOutline(context);
    }

    @Override
    Integer paintedBackground(PaintContext context) {
        if (visuals != null) return super.paintedBackground(context);
        UiState state = context.disabled() ? UiState.DISABLED : context.pressed() ? UiState.PRESSED
            : context.hovered() ? UiState.HOVERED : null;
        return backgroundColor(context.theme(), state);
    }

    @Override
    Integer backgroundColor(UiTheme theme, UiState state) {
        if (style.backgroundColor() != null) return style.backgroundColor();
        if (state == UiState.DISABLED) return theme.buttonDisabledBackground();
        if (state == UiState.PRESSED) return theme.buttonPressedBackground();
        if (state == UiState.HOVERED) return theme.buttonHoverBackground();
        return theme.buttonBackground();
    }
}
