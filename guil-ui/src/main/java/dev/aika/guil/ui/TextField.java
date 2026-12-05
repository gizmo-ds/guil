package dev.aika.guil.ui;

import dev.aika.guil.Layout;
import dev.aika.guil.Node;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/** A focusable single-line text input control supporting cursor movement, editing, and submission. */
public final class TextField extends UiNode {
    private String text = "";
    private String placeholder = "";
    private int cursor = 0;
    private int maxLength = Integer.MAX_VALUE;
    private boolean disabled;
    private State<String> boundState;
    private Consumer<String> onChange = s -> { };
    private Consumer<String> onSubmit = s -> { };
    private CustomPainter painter;

    TextField() {
        super(Node.leaf().minWidth(80).height(20).padding(4, 6), List.of(), false);
        applyStyle(style.toBuilder().minWidth(80).height(20).padding(4, 6).build());
    }

    public String text() { return text; }
    public String placeholder() { return placeholder; }
    public int cursor() { return cursor; }
    public int maxLength() { return maxLength; }

    public TextField text(String value) {
        Objects.requireNonNull(value, "text must not be null");
        if (runtime != null) runtime.checkUserMutation();
        String trimmed = value.length() > maxLength ? value.substring(0, maxLength) : value;
        if (this.text.equals(trimmed)) return this;
        this.text = trimmed;
        this.cursor = Math.min(this.cursor, this.text.length());
        return this;
    }

    /** Two-way reactive binding to a string {@link State}. */
    public TextField text(State<String> state) {
        Objects.requireNonNull(state, "state must not be null");
        this.boundState = state;
        bind(state, v -> text(v == null ? "" : v));
        return this;
    }

    public TextField placeholder(String placeholder) {
        this.placeholder = Objects.requireNonNull(placeholder, "placeholder must not be null");
        return this;
    }

    public TextField maxLength(int maxLength) {
        if (maxLength < 0) throw new IllegalArgumentException("maxLength must be non-negative");
        this.maxLength = maxLength;
        if (text.length() > maxLength) {
            text = text.substring(0, maxLength);
            cursor = Math.min(cursor, text.length());
        }
        return this;
    }

    public TextField onChange(Consumer<String> listener) {
        Objects.requireNonNull(listener, "listener must not be null");
        if (runtime != null) runtime.checkUserMutation();
        this.onChange = listener;
        return this;
    }

    public TextField onSubmit(Consumer<String> listener) {
        Objects.requireNonNull(listener, "listener must not be null");
        if (runtime != null) runtime.checkUserMutation();
        this.onSubmit = listener;
        return this;
    }

    public TextField disabled(boolean disabled) {
        if (runtime != null) runtime.checkUserMutation();
        if (this.disabled == disabled) return this;
        this.disabled = disabled;
        if (runtime != null) runtime.nodeAvailabilityChanged(this);
        return this;
    }

    public TextField disabled(State<Boolean> state) {
        bind(state, v -> disabled(Boolean.TRUE.equals(v)));
        return this;
    }

    public boolean disabled() { return disabled; }

    public TextField painter(CustomPainter painter) {
        if (runtime != null) runtime.checkUserMutation();
        this.painter = painter;
        return this;
    }

    @Override
    public TextField style(Consumer<UiStyle.Builder> editor) {
        super.style(editor);
        return this;
    }

    @Override
    public TextField visible(boolean visible) {
        super.visible(visible);
        return this;
    }

    @Override
    public TextField visible(State<Boolean> state) {
        super.visible(state);
        return this;
    }

    private void commitText(String next, int nextCursor) {
        text = next;
        cursor = Math.max(0, Math.min(next.length(), nextCursor));
        if (boundState != null) {
            boundState.set(next);
        }
        onChange.accept(next);
    }

    @Override boolean isFocusableNode() { return true; }
    @Override boolean isEnabled() { return !disabled; }

    @Override
    boolean onMouseDown(double x, double y, int button) {
        if (button != 0 || disabled) return false;
        if (runtime != null) {
            Layout l = layout.layout();
            double localX = x - (bounds.left() + l.border().left() + l.padding().left());
            TextMeasurer measurer = runtime.textMeasurer();
            int bestIndex = 0;
            double bestDist = Math.abs(localX);
            for (int i = 1; i <= text.length(); i++) {
                double w = measurer.measure(text.substring(0, i)).width();
                double dist = Math.abs(localX - w);
                if (dist <= bestDist) {
                    bestDist = dist;
                    bestIndex = i;
                }
            }
            cursor = bestIndex;
        }
        return true;
    }

    @Override
    boolean onMouseUp(double x, double y, int button, boolean inside) {
        return button == 0;
    }

    @Override
    boolean onCharTyped(char codePoint) {
        if (disabled || codePoint < 0x20 || codePoint == 0x7F) return false;
        if (text.length() >= maxLength) return true;
        String next = text.substring(0, cursor) + codePoint + text.substring(cursor);
        commitText(next, cursor + 1);
        return true;
    }

    @Override
    boolean onKeyDown(UiKey key, boolean shift) {
        if (disabled) return false;
        return switch (key) {
            case BACKSPACE -> {
                if (cursor > 0) {
                    String next = text.substring(0, cursor - 1) + text.substring(cursor);
                    commitText(next, cursor - 1);
                }
                yield true;
            }
            case DELETE -> {
                if (cursor < text.length()) {
                    String next = text.substring(0, cursor) + text.substring(cursor + 1);
                    commitText(next, cursor);
                }
                yield true;
            }
            case LEFT -> { cursor = Math.max(0, cursor - 1); yield true; }
            case RIGHT -> { cursor = Math.min(text.length(), cursor + 1); yield true; }
            case HOME -> { cursor = 0; yield true; }
            case END -> { cursor = text.length(); yield true; }
            case ENTER -> { onSubmit.accept(text); yield true; }
            default -> false;
        };
    }

    @Override
    void paintSelf(PaintContext context) {
        if (context.visibleBounds().isEmpty()) return;
        CustomPainter delegate = painter != null ? painter : context.theme().textFieldPainter();
        if (delegate != null) {
            delegate.paint(context);
            return;
        }
        UiTheme theme = context.theme();
        PaintCanvas canvas = context.canvas();
        UiRect visible = context.visibleBounds();
        int bg = style.background() != null ? style.background() : theme.controlBackground();
        canvas.fillRect(visible.left(), visible.top(), visible.right(), visible.bottom(), bg);

        int borderColor = context.focused() && !context.disabled()
            ? (style.focusOutlineColor() != null ? style.focusOutlineColor() : theme.controlFocusedBorder())
            : (style.borderColor() != null ? style.borderColor() : theme.controlBorder());
        drawOutline(canvas, visible, borderColor);

        Layout l = layout.layout();
        int padLeft = Math.round(l.border().left() + l.padding().left());
        int padRight = Math.round(l.border().right() + l.padding().right());
        int padTop = Math.round(l.border().top() + l.padding().top());
        int padBottom = Math.round(l.border().bottom() + l.padding().bottom());
        UiRect inner = new UiRect(
            bounds.left() + padLeft,
            bounds.top() + padTop,
            bounds.right() - padRight,
            bounds.bottom() - padBottom
        ).intersect(visible);
        if (inner.isEmpty()) return;

        TextMeasurer measurer = runtime.textMeasurer();
        int textY = bounds.top() + Math.max(padTop, (bounds.height() - Math.round(measurer.lineHeight())) / 2);

        canvas.pushClip(inner.left(), inner.top(), inner.right(), inner.bottom());
        try {
            if (text.isEmpty() && !placeholder.isEmpty()) {
                canvas.drawText(placeholder, inner.left(), textY, theme.placeholderColor());
            } else if (!text.isEmpty()) {
                int caretOffset = Math.round(measurer.measure(text.substring(0, cursor)).width());
                int scrollOffset = Math.max(0, caretOffset - Math.max(0, inner.width() - 2));
                int color = context.disabled() ? theme.disabledTextColor() : context.textColor();
                canvas.drawText(text, inner.left() - scrollOffset, textY, color);
                if (context.focused() && !context.disabled()) {
                    int caretX = inner.left() + caretOffset - scrollOffset;
                    canvas.fillRect(caretX, inner.top(), caretX + 1, inner.bottom(), color);
                }
            } else if (context.focused() && !context.disabled()) {
                canvas.fillRect(inner.left(), inner.top(), inner.left() + 1, inner.bottom(), context.textColor());
            }
        } finally {
            canvas.popClip();
        }
    }
}
