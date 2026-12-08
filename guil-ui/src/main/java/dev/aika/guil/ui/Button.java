package dev.aika.guil.ui;

import dev.aika.guil.Node;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Set;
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

    private TextNode labelNode;
    private Runnable onClick = () -> { };
    private CustomPainter painter;
    private boolean disabled;

    Button(String label) {
        this(TextNode.plain(Objects.requireNonNull(label, "label must not be null"), false), false);
    }

    Button(RichText label) {
        this(new TextNode(Objects.requireNonNull(label, "label must not be null"), false), false);
    }

    Button(UiNode... content) {
        this(contentList(content), null, true);
    }

    private Button(TextNode labelNode, boolean acceptsChildren) {
        this(List.of(labelNode), labelNode, acceptsChildren);
    }

    private Button(List<UiNode> content, TextNode labelNode, boolean acceptsChildren) {
        super(Node.row(content.stream().map(node -> node.layout).toArray(Node[]::new)).center().padding(4, 8), content,
            acceptsChildren);
        this.labelNode = labelNode;
        UiStyle.Builder buttonStyle = style.toBuilder();
        buttonStyle.padding(4, 8).center();
        applyStyle(buttonStyle.build());
    }

    private static List<UiNode> contentList(UiNode[] content) {
        Objects.requireNonNull(content, "content must not be null");
        List<UiNode> result = new ArrayList<>(content.length);
        Set<UiNode> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (UiNode child : content) {
            Objects.requireNonNull(child, "content node must not be null");
            if (!seen.add(child)) throw new IllegalArgumentException("Duplicate child node in button()");
            if (child.parent != null || child.runtime != null) {
                throw new IllegalArgumentException("UiNode already has a parent");
            }
            result.add(child);
        }
        return result;
    }

    public Button onClick(Runnable action) {
        Objects.requireNonNull(action, "action must not be null");
        if (runtime != null) runtime.checkUserMutation();
        onClick = action;
        return this;
    }

    public Button label(String label) {
        ensureLabelNode().text(label);
        return this;
    }

    public <T> Button label(State<T> state, Function<T, String> formatter) {
        Objects.requireNonNull(formatter, "formatter must not be null");
        bindReplacing("label", state,
            value -> label(Objects.requireNonNull(formatter.apply(value), "formatted label must not be null")));
        return this;
    }

    private TextNode ensureLabelNode() {
        if (labelNode == null) {
            labelNode = TextNode.plain("", false);
            add(labelNode);
        }
        return labelNode;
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
    public Button visible(State<Boolean> state) {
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

    public Button disabled(State<Boolean> state) {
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
    boolean onKeyDown(UiKey key, boolean shift) {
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
        int bg;
        if (context.disabled()) {
            bg = style.disabledBackground() != null ? style.disabledBackground() : theme.buttonDisabledBackground();
        } else if (context.pressed()) {
            bg = style.pressedBackground() != null ? style.pressedBackground() : theme.buttonPressedBackground();
        } else if (context.hovered()) {
            bg = style.hoverBackground() != null ? style.hoverBackground() : theme.buttonHoverBackground();
        } else {
            bg = style.background() != null ? style.background() : theme.buttonBackground();
        }
        UiRect visible = context.visibleBounds();
        context.canvas().fillRect(visible.left(), visible.top(), visible.right(), visible.bottom(), bg);

        if (context.focused() && !context.disabled()) {
            int focusColor = style.focusOutlineColor() != null ? style.focusOutlineColor() : theme.focusOutlineColor();
            drawOutline(context.canvas(), context.bounds(), visible, focusColor);
        }
    }
}
