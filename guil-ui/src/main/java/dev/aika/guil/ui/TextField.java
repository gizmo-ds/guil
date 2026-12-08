package dev.aika.guil.ui;

import dev.aika.guil.Layout;
import dev.aika.guil.Node;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/** A focusable single-line text input control supporting cursor movement, editing, and submission. */
public final class TextField extends UiNode {
    private static final long CARET_BLINK_NANOS = 500_000_000L;
    private String text = "";
    private String placeholder = "";
    private int cursor = 0;
    private int anchor = 0;
    private int scrollOffset;
    private int maxLength = Integer.MAX_VALUE;
    private boolean disabled;
    private State<String> boundState;
    private Consumer<String> onChange = s -> { };
    private Consumer<String> onSubmit = s -> { };
    private CustomPainter painter;
    private long lastEditNanos;
    private boolean wasFocused;

    TextField() {
        super(Node.leaf().minWidth(80).height(20).padding(4, 6), List.of(), false);
        applyStyle(style.toBuilder().minWidth(80).height(20).padding(4, 6).build());
    }

    public String text() { return text; }
    public String placeholder() { return placeholder; }
    public int cursor() { return cursor; }
    /** Maximum input length in Unicode code points. */
    public int maxLength() { return maxLength; }

    public TextField text(String value) {
        Objects.requireNonNull(value, "text must not be null");
        if (runtime != null) runtime.checkUserMutation();
        String trimmed = limitCodePoints(value, maxLength);
        if (this.text.equals(trimmed)) return this;
        this.text = trimmed;
        this.cursor = floorBoundary(this.text, Math.min(this.cursor, this.text.length()));
        this.anchor = cursor;
        return this;
    }

    /** Two-way reactive binding to a string {@link State}. */
    public TextField text(State<String> state) {
        Objects.requireNonNull(state, "state must not be null");
        bindReplacing("text", state, v -> text(v == null ? "" : v));
        this.boundState = state;
        return this;
    }

    public TextField placeholder(String placeholder) {
        this.placeholder = Objects.requireNonNull(placeholder, "placeholder must not be null");
        return this;
    }

    public TextField maxLength(int maxLength) {
        if (maxLength < 0) throw new IllegalArgumentException("maxLength must be non-negative");
        this.maxLength = maxLength;
        String limited = limitCodePoints(text, maxLength);
        if (!limited.equals(text)) {
            text = limited;
            cursor = floorBoundary(text, Math.min(cursor, text.length()));
            anchor = cursor;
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
        bindReplacing("disabled", state, v -> disabled(Boolean.TRUE.equals(v)));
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
    public TextField style(UiStyle style) {
        super.style(style);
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
        cursor = floorBoundary(next, cursor);
        anchor = cursor;
        resetBlink();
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
        moveCursor(cursorAt(x), false);
        return true;
    }

    @Override
    boolean onMouseDrag(double x, double y, int button, double deltaX, double deltaY) {
        if (button != 0 || disabled) return false;
        moveCursor(cursorAt(x), true);
        return true;
    }

    private int cursorAt(double x) {
        UiRect content = contentRect(layout.layout());
        TextMeasurer measurer = runtime.textMeasurer();
        updateScrollOffset(measurer, content.width(), caretOffset(measurer));
        double localX = x - content.left() + scrollOffset;
        int bestIndex = 0;
        double bestDistance = Math.abs(localX);
        for (int index = 0; index < text.length();) {
            index = nextBoundary(text, index);
            double width = measurer.measure(text.substring(0, index)).width();
            double distance = Math.abs(localX - width);
            if (distance <= bestDistance) {
                bestDistance = distance;
                bestIndex = index;
            } else if (width > localX) {
                break;
            }
        }
        return bestIndex;
    }

    @Override
    boolean onMouseUp(double x, double y, int button, boolean inside) {
        return button == 0;
    }

    @Override
    boolean onCharTyped(int codePoint) {
        if (disabled || !Character.isValidCodePoint(codePoint)
            || (codePoint >= Character.MIN_SURROGATE && codePoint <= Character.MAX_SURROGATE)
            || Character.isISOControl(codePoint)) return false;
        replaceSelection(new String(Character.toChars(codePoint)));
        return true;
    }

    @Override
    boolean onKeyDown(UiKey key, int modifiers) {
        if (disabled) return false;
        boolean shift = KeyModifiers.has(modifiers, KeyModifiers.SHIFT);
        boolean command = KeyModifiers.has(modifiers, KeyModifiers.CONTROL) || KeyModifiers.has(modifiers, KeyModifiers.META);
        if (command) {
            if (key == UiKey.LEFT || key == UiKey.RIGHT) {
                moveCursor(wordBoundary(cursor, key == UiKey.LEFT ? -1 : 1), shift);
                return true;
            }
            if (key == UiKey.A) {
                anchor = 0;
                moveCursor(text.length(), true);
                return true;
            }
            if (key == UiKey.C || key == UiKey.X) {
                if (hasSelection()) {
                    String selected = selectedText();
                    runtime.clipboardText(selected);
                    resetBlink();
                    if (key == UiKey.X) deleteSelection();
                }
                return true;
            }
            if (key == UiKey.V) {
                paste(runtime.clipboardText());
                return true;
            }
        }
        return switch (key) {
            case BACKSPACE -> {
                if (!deleteSelection() && cursor > 0) {
                    int previous = previousBoundary(text, cursor);
                    commitText(text.substring(0, previous) + text.substring(cursor), previous);
                }
                yield true;
            }
            case DELETE -> {
                if (!deleteSelection() && cursor < text.length()) {
                    int nextIndex = nextBoundary(text, cursor);
                    String next = text.substring(0, cursor) + text.substring(nextIndex);
                    commitText(next, cursor);
                }
                yield true;
            }
            case LEFT -> {
                moveCursor(!shift && hasSelection() ? selectionStart() : previousBoundary(text, cursor), shift);
                yield true;
            }
            case RIGHT -> {
                moveCursor(!shift && hasSelection() ? selectionEnd() : nextBoundary(text, cursor), shift);
                yield true;
            }
            case HOME -> { moveCursor(0, shift); yield true; }
            case END -> { moveCursor(text.length(), shift); yield true; }
            case ENTER -> { onSubmit.accept(text); yield true; }
            default -> false;
        };
    }

    private static String limitCodePoints(String value, int limit) {
        int count = value.codePointCount(0, value.length());
        return count <= limit ? value : value.substring(0, value.offsetByCodePoints(0, limit));
    }
    private static int floorBoundary(String value, int index) {
        return index > 0 && index < value.length()
            && Character.isSurrogatePair(value.charAt(index - 1), value.charAt(index))
            ? index - 1
            : index;
    }

    private static int previousBoundary(String value, int index) {
        return index <= 0 ? 0 : index - Character.charCount(value.codePointBefore(index));
    }

    private static int nextBoundary(String value, int index) {
        return index >= value.length() ? value.length() : index + Character.charCount(value.codePointAt(index));
    }

    private boolean hasSelection() {
        return cursor != anchor;
    }

    private int selectionStart() {
        return Math.min(cursor, anchor);
    }

    private int selectionEnd() {
        return Math.max(cursor, anchor);
    }

    private String selectedText() {
        return text.substring(selectionStart(), selectionEnd());
    }
    private void moveCursor(int target, boolean extend) {
        cursor = floorBoundary(text, Math.max(0, Math.min(text.length(), target)));
        if (!extend) anchor = cursor;
        resetBlink();
    }
    private boolean deleteSelection() {
        if (!hasSelection()) return false;
        int start = selectionStart(), end = selectionEnd();
        commitText(text.substring(0, start) + text.substring(end), start);
        return true;
    }
    private void replaceSelection(String insertion) {
        int start = selectionStart(), end = selectionEnd();
        int available = maxLength - (text.codePointCount(0, start) + text.codePointCount(end, text.length()));
        String accepted = limitCodePoints(insertion, Math.max(0, available));
        if (accepted.isEmpty()) return;
        commitText(text.substring(0, start) + accepted + text.substring(end), start + accepted.length());
    }
    private void paste(String value) {
        if (value == null || value.isEmpty()) return;
        StringBuilder clean = new StringBuilder();
        value.codePoints()
            .filter(cp -> !Character.isISOControl(cp)
                && !(cp >= Character.MIN_SURROGATE && cp <= Character.MAX_SURROGATE))
            .forEach(clean::appendCodePoint);
        if (clean.isEmpty()) return;
        replaceSelection(clean.toString());
    }
    private int wordBoundary(int from, int direction) {
        int i = from;
        if (direction < 0) {
            while (i > 0 && Character.isWhitespace(text.codePointBefore(i))) i = previousBoundary(text, i);
            while (i > 0 && !Character.isWhitespace(text.codePointBefore(i))) i = previousBoundary(text, i);
        } else {
            while (i < text.length() && !Character.isWhitespace(text.codePointAt(i))) i = nextBoundary(text, i);
            while (i < text.length() && Character.isWhitespace(text.codePointAt(i))) i = nextBoundary(text, i);
        }
        return i;
    }
    private UiRect contentRect(Layout l) {
        int left = Math.round(l.border().left() + l.padding().left());
        int right = Math.round(l.border().right() + l.padding().right());
        int top = Math.round(l.border().top() + l.padding().top());
        int bottom = Math.round(l.border().bottom() + l.padding().bottom());
        return new UiRect(bounds.left() + left, bounds.top() + top,
            bounds.right() - right, bounds.bottom() - bottom);
    }

    private int caretOffset(TextMeasurer measurer) {
        return cursor == 0 ? 0 : Math.round(measurer.measure(text.substring(0, cursor)).width());
    }

    private void updateScrollOffset(TextMeasurer measurer, int contentWidth, int caretX) {
        if (text.isEmpty()) {
            scrollOffset = 0;
            return;
        }
        int textWidth = Math.round(measurer.measure(text).width());
        int visibleCaretWidth = Math.max(0, contentWidth - 1);
        if (caretX < scrollOffset) scrollOffset = caretX;
        else if (caretX > scrollOffset + visibleCaretWidth) scrollOffset = caretX - visibleCaretWidth;
        scrollOffset = Math.max(0, Math.min(scrollOffset, Math.max(0, textWidth - visibleCaretWidth)));
    }

    private void resetBlink() {
        lastEditNanos = runtime == null
            ? System.nanoTime()
            : runtime.nanoTime();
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
        drawOutline(canvas, context.bounds(), visible, borderColor);

        Layout l = layout.layout();
        UiRect content = contentRect(l);
        UiRect inner = content.intersect(visible);
        if (inner.isEmpty()) return;

        TextMeasurer measurer = runtime.textMeasurer();
        int padTop = Math.round(l.border().top() + l.padding().top());
        int textY = bounds.top() + Math.max(padTop, (bounds.height() - Math.round(measurer.lineHeight())) / 2);
        int caretOffset = caretOffset(measurer);
        updateScrollOffset(measurer, content.width(), caretOffset);
        if (context.focused() && !wasFocused) resetBlink();
        wasFocused = context.focused();
        int color = context.disabled() ? theme.disabledTextColor() : context.textColor();

        canvas.pushClip(inner.left(), inner.top(), inner.right(), inner.bottom());
        try {
            if (text.isEmpty() && !placeholder.isEmpty()) {
                canvas.drawText(placeholder, content.left(), textY, theme.placeholderColor(), context.textShadow());
            } else if (!text.isEmpty()) {
                if (hasSelection()) {
                    int left = content.left() + Math.round(measurer.measure(text.substring(0, selectionStart())).width()) - scrollOffset;
                    int right = content.left() + Math.round(measurer.measure(text.substring(0, selectionEnd())).width()) - scrollOffset;
                    canvas.fillRect(left, inner.top(), right, inner.bottom(), theme.accentColor());
                }
                canvas.drawText(text, content.left() - scrollOffset, textY, color, context.textShadow());
            }
            if (context.focused() && !context.disabled()) {
                long elapsed = context.nanoTime() - lastEditNanos;
                if (elapsed < 0 || (elapsed / CARET_BLINK_NANOS) % 2 == 0) {
                    int caretX = content.left() + caretOffset - scrollOffset;
                    canvas.fillRect(caretX, inner.top(), caretX + 1, inner.bottom(), color);
                }
            }
        } finally {
            canvas.popClip();
        }
    }
}
