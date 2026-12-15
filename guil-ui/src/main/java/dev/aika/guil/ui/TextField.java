package dev.aika.guil.ui;

import dev.aika.guil.Layout;
import dev.aika.guil.Node;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/** A focusable single-line text input control supporting cursor movement, editing, and submission. */
public final class TextField extends FluentNode<TextField> {
    @Override
    TextField self() { return this; }

    private static final long CARET_BLINK_NANOS = 500_000_000L;
    private String text = "";
    private String placeholder = "";
    private TextCaret caret = new TextCaret(0);
    private TextCaret anchor = caret;
    private int scrollOffset;
    private TextEditing.Line cachedLine;
    private int maxLength = Integer.MAX_VALUE;
    private State<String> boundState;
    private Consumer<String> onChange;
    private Consumer<String> onSubmit;
    private CustomPainter painter;
    private long lastEditNanos;
    private boolean wasFocused;

    TextField() {
        super(Node.leaf().minWidth(80).height(20).padding(4, 6), List.of(), false);
    }

    public String text() { return text; }
    public String placeholder() { return placeholder; }
    public int cursor() { return caret.index(); }
    /** Current caret in document UTF-16 offsets, including its visual attachment. */
    public TextCaret caret() { return caret; }
    /** Maximum input length in Unicode code points. */
    public int maxLength() { return maxLength; }

    public TextField text(String value) {
        Objects.requireNonNull(value, "text must not be null");
        checkMutation();
        String trimmed = limitCodePoints(TextEditing.filterSingleLine(value), maxLength);
        if (this.text.equals(trimmed)) return this;
        this.text = trimmed;
        caret = new TextCaret(floorBoundary(this.text, Math.min(cursor(), this.text.length())));
        anchor = caret;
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
        Objects.requireNonNull(placeholder, "placeholder must not be null");
        checkMutation();
        this.placeholder = placeholder;
        return this;
    }

    public TextField maxLength(int maxLength) {
        if (maxLength < 0) throw new IllegalArgumentException("maxLength must be non-negative");
        checkMutation();
        this.maxLength = maxLength;
        String limited = limitCodePoints(text, maxLength);
        if (!limited.equals(text)) {
            text = limited;
            caret = new TextCaret(floorBoundary(text, Math.min(cursor(), text.length())));
            anchor = caret;
        }
        return this;
    }

    public TextField onChange(Consumer<String> listener) {
        Objects.requireNonNull(listener, "listener must not be null");
        checkMutation();
        this.onChange = listener;
        return this;
    }

    public TextField onSubmit(Consumer<String> listener) {
        Objects.requireNonNull(listener, "listener must not be null");
        checkMutation();
        this.onSubmit = listener;
        return this;
    }

    public TextField disabled(boolean disabled) { setDisabled(disabled); return this; }
    public TextField disabled(ReadOnlyState<Boolean> state) { bindDisabled(state); return this; }
    public boolean disabled() { return disabled; }

    public TextField painter(CustomPainter painter) {
        checkMutation();
        this.painter = painter;
        return this;
    }

    private void commitText(String next, int nextCursor, TextAffinity affinity) {
        text = next;
        int offset = floorBoundary(next, Math.max(0, Math.min(next.length(), nextCursor)));
        caret = new TextCaret(offset, offset == 0 ? TextAffinity.DOWNSTREAM : affinity);
        anchor = caret;
        resetBlink();
        if (boundState != null) boundState.set(next);
        if (onChange != null) onChange.accept(next);
    }

    @Override CursorShape defaultCursor(double x, double y) {
        return CursorShape.TEXT;
    }

    @Override boolean isFocusableNode() { return true; }
    @Override boolean capturesTextInput() { return true; }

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

    private TextCaret cursorAt(double x) {
        UiRect content = contentBounds();
        TextMeasurer measurer = runtime.textMeasurer();
        TextEditing.Line row = line(measurer);
        updateScrollOffset(row, content.width(), row.offset(caret));
        double localX = (isRtl() ? content.right() - x : x - content.left()) + scrollOffset;
        return row.hitTest(localX);
    }

    @Override
    boolean onMouseUp(double x, double y, int button, boolean inside) { return button == 0; }

    @Override
    boolean onCharTyped(int codePoint) {
        if (disabled || !TextEditing.isPrintableCodePoint(codePoint)) return false;
        replaceSelection(new String(Character.toChars(codePoint)));
        return true;
    }

    @Override
    boolean onKeyDown(UiKey key, int modifiers) {
        if (disabled) return false;
        boolean shift = KeyModifiers.has(modifiers, KeyModifiers.SHIFT);
        boolean command = KeyModifiers.has(modifiers, KeyModifiers.CONTROL)
            || KeyModifiers.has(modifiers, KeyModifiers.META);
        if (key == UiKey.LEFT || key == UiKey.RIGHT) {
            if (!command && runtime != null) {
                TextEditing.Line row = line(runtime.textMeasurer());
                if (row.visual()) {
                    TextCaret next = row.moveVisual(key, caret, anchor, shift);
                    if (next != null) moveCursor(next, shift);
                    return true;
                }
            }
            if (isRtl()) key = TextEditing.logicalArrow(key, text, 0, text.length());
        }
        if (command) {
            if (key == UiKey.LEFT || key == UiKey.RIGHT) {
                moveCursor(wordBoundary(cursor(), key == UiKey.LEFT ? -1 : 1), shift);
                return true;
            }
            if (key == UiKey.A) { anchor = new TextCaret(0); moveCursor(text.length(), true); return true; }
            if (key == UiKey.C || key == UiKey.X) {
                if (cursor() != anchor.index()) {
                    runtime.clipboardText(text.substring(Math.min(cursor(), anchor.index()), Math.max(cursor(), anchor.index())));
                    resetBlink();
                    if (key == UiKey.X) deleteSelection(TextAffinity.DOWNSTREAM);
                }
                return true;
            }
            if (key == UiKey.V) { paste(runtime.clipboardText()); return true; }
        }
        if (key == UiKey.BACKSPACE) {
            if (!deleteSelection(TextAffinity.UPSTREAM) && cursor() > 0) {
                int prev = previousBoundary(text, cursor());
                commitText(text.substring(0, prev) + text.substring(cursor()), prev, TextAffinity.UPSTREAM);
            }
            return true;
        }
        if (key == UiKey.DELETE) {
            if (!deleteSelection(TextAffinity.DOWNSTREAM) && cursor() < text.length()) {
                commitText(text.substring(0, cursor()) + text.substring(nextBoundary(text, cursor())),
                    cursor(), TextAffinity.DOWNSTREAM);
            }
            return true;
        }
        if (key == UiKey.LEFT) {
            moveCursor(!shift && cursor() != anchor.index() ? Math.min(cursor(), anchor.index()) : previousBoundary(text, cursor()), shift);
            return true;
        }
        if (key == UiKey.RIGHT) {
            moveCursor(!shift && cursor() != anchor.index() ? Math.max(cursor(), anchor.index()) : nextBoundary(text, cursor()), shift);
            return true;
        }
        if (key == UiKey.HOME) { moveCursor(0, shift); return true; }
        if (key == UiKey.END) { moveCursor(text.length(), shift); return true; }
        if (key == UiKey.ENTER) { if (onSubmit != null) onSubmit.accept(text); return true; }
        return false;
    }

    private static String limitCodePoints(String value, int limit) {
        return TextEditing.limitCodePoints(value, limit);
    }

    private static int floorBoundary(String value, int index) {
        return TextEditing.floorBoundary(value, index);
    }

    private static int previousBoundary(String value, int index) {
        return TextEditing.previousBoundary(value, index);
    }

    private static int nextBoundary(String value, int index) {
        return TextEditing.nextBoundary(value, index);
    }

    private void moveCursor(int target, boolean extend) {
        moveCursor(new TextCaret(TextEditing.floorBoundary(text, Math.max(0, Math.min(text.length(), target)))), extend);
    }

    private void moveCursor(TextCaret target, boolean extend) {
        caret = target;
        if (!extend) anchor = caret;
        resetBlink();
    }

    private boolean deleteSelection(TextAffinity affinity) {
        if (cursor() == anchor.index()) return false;
        int start = Math.min(cursor(), anchor.index()), end = Math.max(cursor(), anchor.index());
        commitText(text.substring(0, start) + text.substring(end), start, affinity);
        return true;
    }

    private void replaceSelection(String insertion) {
        int start = Math.min(cursor(), anchor.index()), end = Math.max(cursor(), anchor.index());
        int available = maxLength - (text.codePointCount(0, start) + text.codePointCount(end, text.length()));
        String accepted = limitCodePoints(insertion, Math.max(0, available));
        if (accepted.isEmpty()) return;
        commitText(text.substring(0, start) + accepted + text.substring(end),
            start + accepted.length(), TextAffinity.UPSTREAM);
    }

    private void paste(String value) {
        if (value == null || value.isEmpty()) return;
        String clean = TextEditing.filterSingleLine(value);
        if (!clean.isEmpty()) replaceSelection(clean);
    }

    private int wordBoundary(int from, int direction) {
        return TextEditing.wordBoundary(text, from, direction);
    }

    private TextEditing.Line line(TextMeasurer measurer) {
        boolean rtl = isRtl();
        if (cachedLine == null || cachedLine.text() != text || !cachedLine.matches(measurer, rtl)) {
            cachedLine = new TextEditing.Line(text, 0, text.length(), measurer, rtl);
        }
        return cachedLine;
    }

    @Override
    void onUnmount() { onInvalidateTextMetrics(); }

    @Override
    void onInvalidateTextMetrics() {
        cachedLine = null;
    }

    private void updateScrollOffset(TextEditing.Line row, int contentWidth, int caretX) {
        if (text.isEmpty()) { scrollOffset = 0; return; }
        int textWidth = row.width();
        int visibleCaretWidth = Math.max(0, contentWidth - 1);
        if (caretX < scrollOffset) scrollOffset = caretX;
        else if (caretX > scrollOffset + visibleCaretWidth) scrollOffset = caretX - visibleCaretWidth;
        scrollOffset = Math.max(0, Math.min(scrollOffset, Math.max(0, textWidth - visibleCaretWidth)));
    }

    private void resetBlink() { lastEditNanos = nanoTime(); }

    @Override int defaultTextColor(UiTheme theme) { return theme.inputTextColor(); }

    @Override
    void paintSelf(PaintContext context) {
        UiRect visible = context.visibleBounds();
        if (visible.isEmpty()) return;
        UiTheme theme = context.theme();
        CustomPainter delegate = painter != null ? painter : theme.textFieldPainter();
        if (delegate != null) { delegate.paint(context); return; }

        PaintCanvas canvas = context.canvas();
        CustomPainter surface = theme.textFieldSurfacePainter();
        if (surface != null) surface.paint(context);
        else TextEditing.paintSurface(context, style);

        Layout l = layout.layout();
        UiRect content = contentBounds();
        UiRect inner = content.intersect(visible);
        if (inner.isEmpty()) return;

        TextMeasurer measurer = runtime.textMeasurer();
        int padTop = Math.round(l.border().top() + l.padding().top());
        int textY = bounds.top() + Math.max(padTop, (bounds.height() - Math.round(measurer.lineHeight())) / 2);
        TextEditing.Line row = line(measurer);
        int caretOffset = row.offset(caret);
        updateScrollOffset(row, content.width(), caretOffset);
        if (context.focused() && !wasFocused) resetBlink();
        wasFocused = context.focused();
        int color = context.disabled() ? theme.disabledTextColor() : context.textColor();

        canvas.pushClip(inner.left(), inner.top(), inner.right(), inner.bottom());
        try {
            if (text.isEmpty() && !placeholder.isEmpty()) {
                int x = isRtl() ? content.right() - Math.round(measurer.measure(placeholder).width()) : content.left();
                canvas.drawText(placeholder, x, textY, theme.placeholderColor(), context.textShadow());
            } else if (!text.isEmpty()) {
                if (cursor() != anchor.index()) {
                    row.paintSelection(canvas, content, inner, scrollOffset, inner.top(), inner.bottom(),
                        Math.min(cursor(), anchor.index()), Math.max(cursor(), anchor.index()), theme.accentColor());
                }
                canvas.drawText(text, row.left(content, scrollOffset), textY, color, context.textShadow());
            }
            if (context.focused() && !context.disabled()) {
                long elapsed = context.nanoTime() - lastEditNanos;
                if (elapsed < 0 || (elapsed / CARET_BLINK_NANOS) % 2 == 0) {
                    int caretX = TextEditing.screenX(content, isRtl(), caretOffset, scrollOffset) - (isRtl() ? 1 : 0);
                    canvas.fillRect(caretX, inner.top(), caretX + 1, inner.bottom(), color);
                }
            }
        } finally {
            canvas.popClip();
        }
    }
}
