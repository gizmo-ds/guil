package dev.aika.guil.ui;

import dev.aika.guil.ui.animation.UiState;

import dev.aika.guil.Node;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

/** A focusable, primary-pointer and keyboard-activatable button control. */
public final class Button extends UiNode {
    public static final int BACKGROUND = UiTheme.DEFAULT.buttonBackground();
    public static final int HOVER_BACKGROUND = UiTheme.DEFAULT.buttonHoverBackground();
    public static final int PRESSED_BACKGROUND = UiTheme.DEFAULT.buttonPressedBackground();
    public static final int DISABLED_BACKGROUND = UiTheme.DEFAULT.buttonDisabledBackground();
    public static final int DISABLED_TEXT = UiTheme.DEFAULT.disabledTextColor();
    public static final int FOCUS_OUTLINE = UiTheme.DEFAULT.focusOutlineColor();

    private UiNode labelNode;
    private Runnable onClick = () -> { };
    private CustomPainter painter;
    private boolean disabled;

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

    private Button(Node[] layoutChildren, List<UiNode> content, UiNode labelNode, boolean acceptsChildren) {
        super(Node.row(layoutChildren).center().padding(4, 8), content, acceptsChildren);
        this.labelNode = labelNode;
    }

    public Button onClick(Runnable action) {
        Objects.requireNonNull(action, "action must not be null");
        if (runtime != null) runtime.checkUserMutation();
        onClick = action;
        return this;
    }

    public Button label(String label) {
        Objects.requireNonNull(label, "label must not be null");
        if (labelNode instanceof TextNode textNode) {
            textNode.text(label);
        } else {
            setLabelNode(TextNode.plain(label, false));
        }
        return this;
    }

    public <T> Button label(ReadOnlyState<T> state, Function<T, String> formatter) {
        Objects.requireNonNull(formatter, "formatter must not be null");
        bindReplacing("label", state,
            value -> label(Objects.requireNonNull(formatter.apply(value), "formatted label must not be null")));
        return this;
    }

    private void setLabelNode(UiNode next) {
        // Only a fixed HostText label reaches the else branch, and it is the sole child.
        if (labelNode == null) {
            add(next);
        } else {
            setChildrenInternal(List.of(next));
        }
        labelNode = next;
    }

    /** Overrides the theme's surface painter for this button. */
    public Button painter(CustomPainter painter) {
        if (runtime != null) runtime.checkUserMutation();
        this.painter = painter;
        return this;
    }

    @Override
    public Button style(Consumer<UiStyle.Builder> editor) {
        super.style(editor);
        return this;
    }

    @Override
    public Button style(UiStyle style) {
        super.style(style);
        return this;
    }

    @Override
    public Button visible(boolean visible) {
        super.visible(visible);
        return this;
    }

    @Override
    public Button visible(ReadOnlyState<Boolean> state) {
        super.visible(state);
        return this;
    }

    public Button disabled(boolean disabled) {
        if (runtime != null) runtime.checkUserMutation();
        if (this.disabled == disabled) return this;
        this.disabled = disabled;
        if (runtime != null) runtime.nodeAvailabilityChanged(this);
        return this;
    }

    public Button disabled(ReadOnlyState<Boolean> state) {
        bindReplacing("disabled", state, value -> disabled(Boolean.TRUE.equals(value)));
        return this;
    }

    public boolean disabled() { return disabled; }

    @Override boolean isFocusableNode() { return true; }
    @Override boolean isEnabled() { return !disabled; }

    @Override
    boolean onMouseDown(double x, double y, int button) {
        return button == 0 && !disabled;
    }

    @Override
    boolean onMouseUp(double x, double y, int button, boolean inside) {
        if (button == 0 && !disabled && inside) {
            if (runtime != null) runtime.feedback(UiHost.Feedback.BUTTON_CLICK, this);
            onClick.run();
            return true;
        }
        return false;
    }

    @Override
    boolean onKeyDown(UiKey key, int modifiers) {
        if (!disabled && (key == UiKey.ENTER || key == UiKey.SPACE)) {
            if (runtime != null) runtime.feedback(UiHost.Feedback.BUTTON_CLICK, this);
            onClick.run();
            return true;
        }
        return false;
    }

    @Override
    void paintSelf(PaintContext context) {
        if (context.visibleBounds().isEmpty()) return;
        CustomPainter delegate = painter != null ? painter : context.theme().buttonPainter();
        if (delegate != null) {
            delegate.paint(context);
            return;
        }

        UiTheme theme = context.theme();
        UiState state = context.disabled() ? UiState.DISABLED : context.pressed() ? UiState.PRESSED
            : context.hovered() ? UiState.HOVERED : null;
        Integer bg = visuals == null ? backgroundColor(theme, state) : paintedBackground(context);
        UiRect visible = context.visibleBounds();
        if (bg != null) context.canvas().fillRect(visible.left(), visible.top(), visible.right(), visible.bottom(), bg);

        if (context.focused() && !context.disabled()) {
            int focusColor = style.focusOutlineColor() != null ? style.focusOutlineColor() : theme.focusOutlineColor();
            drawOutline(context.canvas(), context.bounds(), visible, focusColor);
        }
    }

    @Override
    Integer backgroundColor(UiTheme theme, UiState state) {
        if (state == UiState.DISABLED) {
            return style.disabledBackground() != null ? style.disabledBackground() : theme.buttonDisabledBackground();
        }
        if (state == UiState.PRESSED) {
            return style.pressedBackground() != null ? style.pressedBackground() : theme.buttonPressedBackground();
        }
        if (state == UiState.HOVERED) {
            return style.hoverBackground() != null ? style.hoverBackground() : theme.buttonHoverBackground();
        }
        return style.background() != null ? style.background() : theme.buttonBackground();
    }
}
