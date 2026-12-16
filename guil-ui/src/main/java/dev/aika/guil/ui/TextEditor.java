package dev.aika.guil.ui;

import dev.aika.guil.Node;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/** Shared state, configuration, and editing primitives for {@link TextField} and {@link TextArea}. */
public abstract sealed class TextEditor<S extends TextEditor<S>> extends FluentNode<S>
        permits TextField, TextArea {
    static final long CARET_BLINK_NANOS = 500_000_000L;

    String text = "";
    private TextContent placeholder = RichText.EMPTY;
    private int[] placeholderWidths;
    private int[] placeholderRtlOffsets;
    private int placeholderWidth;
    TextCaret caret = new TextCaret(0);
    TextCaret anchor = caret;
    int maxLength = Integer.MAX_VALUE;
    State<String> boundState;
    Consumer<String> onChange;
    Consumer<String> onSubmit;
    CustomPainter painter;
    long lastEditNanos;
    boolean wasFocused;

    TextEditor(Node layout) {
        super(layout, List.of(), false);
    }

    public String text() { return text; }
    public TextContent placeholder() { return placeholder; }
    public int cursor() { return caret.index(); }
    /** Current caret in document UTF-16 offsets, including its visual attachment. */
    public TextCaret caret() { return caret; }
    /** Maximum input length in Unicode code points. */
    public int maxLength() { return maxLength; }

    public S text(String value) {
        Objects.requireNonNull(value, "text must not be null");
        checkMutation();
        String trimmed = TextEditing.limitCodePoints(sanitizeText(value), maxLength);
        if (this.text.equals(trimmed)) {
            onTextUnchanged();
            return self();
        }
        replaceFullText(trimmed);
        return self();
    }

    /** Two-way reactive binding to a string {@link State}. */
    public S text(State<String> state) {
        Objects.requireNonNull(state, "state must not be null");
        bindReplacing("text", state, v -> text(v == null ? "" : v));
        this.boundState = state;
        return self();
    }

    public S placeholder(String placeholder) {
        return placeholder(RichText.plain(placeholder));
    }

    /** Displays unwrapped content while the editor is empty. */
    public S placeholder(TextContent placeholder) {
        Objects.requireNonNull(placeholder, "placeholder must not be null");
        checkMutation();
        this.placeholder = placeholder;
        invalidatePlaceholder();
        return self();
    }

    @Override
    void onInvalidateTextMetrics() {
        invalidatePlaceholder();
    }

    private void invalidatePlaceholder() {
        placeholderWidths = null;
        placeholderRtlOffsets = null;
    }

    final void paintPlaceholder(PaintContext context, UiRect content, int y) {
        int color = context.theme().placeholderColor();
        boolean rtl = isRtl();
        if (placeholder instanceof HostText host) {
            PaintContext hint = new PaintContext(context.canvas(), this, context.bounds(), context.visibleBounds(),
                context.hovered(), context.focused(), context.pressed(), context.disabled(), context.mouseX(),
                context.mouseY(), color, context.textShadow(), context.nanoTime(), context.theme(), context.opacity(),
                context.focusVisible());
            UiRect box = y == content.top() ? content : new UiRect(content.left(), y, content.right(), content.bottom());
            host.paint(hint, box, false, TextHorizontalAlign.START.physical(rtl));
            return;
        }
        RichText rich = (RichText) placeholder;
        if (rich.isEmpty()) return;
        List<TextSpan> spans = rich.spans();
        TextMeasurer measurer = runtime.textMeasurer();
        if (spans.size() == 1 && spans.get(0).isPlain()) {
            int x = rtl ? content.right() - Math.round(measurer.measure(rich.plainText()).width()) : content.left();
            context.canvas().drawText(rich.plainText(), x, y, color, context.textShadow());
            return;
        }
        if (placeholderWidths == null) {
            placeholderWidths = new int[spans.size()];
            placeholderWidth = 0;
            for (int i = 0; i < spans.size(); i++) {
                placeholderWidths[i] = Math.round(measurer.measure(spans.get(i)).width());
                placeholderWidth += placeholderWidths[i];
            }
        }
        if (rtl && placeholderRtlOffsets == null) {
            placeholderRtlOffsets = TextNode.rtlOffsets(spans, placeholderWidths, placeholderWidth);
        }
        TextNode.paintSpans(context.canvas(), spans, placeholderWidths, rtl ? placeholderRtlOffsets : null,
            rtl ? content.right() - placeholderWidth : content.left(), y, color, context.textShadow());
    }

    public S maxLength(int maxLength) {
        if (maxLength < 0) throw new IllegalArgumentException("maxLength must be non-negative");
        checkMutation();
        this.maxLength = maxLength;
        String limited = TextEditing.limitCodePoints(text, maxLength);
        if (!limited.equals(text)) replaceFullText(limited);
        return self();
    }

    public S onChange(Consumer<String> listener) {
        Objects.requireNonNull(listener, "listener must not be null");
        checkMutation();
        this.onChange = listener;
        return self();
    }

    public S onSubmit(Consumer<String> listener) {
        Objects.requireNonNull(listener, "listener must not be null");
        checkMutation();
        this.onSubmit = listener;
        return self();
    }

    public S disabled(boolean disabled) { setDisabled(disabled); return self(); }
    public S disabled(ReadOnlyState<Boolean> state) { bindDisabled(state); return self(); }
    public boolean disabled() { return disabled; }

    /** Replaces all editor painting. Pass null to restore the editor and its themed surface. */
    public S painter(CustomPainter painter) {
        checkMutation();
        this.painter = painter;
        return self();
    }

    abstract String sanitizeText(String value);
    abstract String sanitizePaste(String value);
    abstract void commitEdit(int start, int end, String replacement, TextAffinity affinity);

    void onTextUnchanged() { }
    void onFullTextChanged() { }
    void onAfterTextReset() { }
    void onAfterCommit() { }
    void onAfterCursorMove() { }
    void onBeforeCharTyped() { }
    void onBeforeSelectAll() { }

    private void replaceFullText(String next) {
        text = next;
        onFullTextChanged();
        caret = new TextCaret(TextEditing.floorBoundary(text, Math.min(cursor(), text.length())));
        anchor = caret;
        onAfterTextReset();
    }

    final void finishCommit(String next, int nextCursor, TextAffinity affinity) {
        int offset = TextEditing.floorBoundary(next, Math.max(0, Math.min(next.length(), nextCursor)));
        TextAffinity resolved = offset == 0 || next.charAt(offset - 1) == '\n' ? TextAffinity.DOWNSTREAM : affinity;
        caret = new TextCaret(offset, resolved);
        anchor = caret;
        resetBlink();
        onAfterCommit();
        if (boundState != null) boundState.set(next);
        if (onChange != null) onChange.accept(next);
    }

    final void moveCursor(int target, boolean extend) {
        moveCursor(new TextCaret(TextEditing.floorBoundary(text, Math.max(0, Math.min(text.length(), target)))), extend);
    }

    final void moveCursor(TextCaret target, boolean extend) {
        caret = target;
        if (!extend) anchor = caret;
        resetBlink();
        onAfterCursorMove();
    }

    final boolean deleteSelection(TextAffinity affinity) {
        if (cursor() == anchor.index()) return false;
        int start = Math.min(cursor(), anchor.index()), end = Math.max(cursor(), anchor.index());
        commitEdit(start, end, "", affinity);
        return true;
    }

    final void replaceSelection(String insertion) {
        int start = Math.min(cursor(), anchor.index()), end = Math.max(cursor(), anchor.index());
        int available = maxLength - (text.codePointCount(0, start) + text.codePointCount(end, text.length()));
        String accepted = TextEditing.limitCodePoints(insertion, Math.max(0, available));
        if (accepted.isEmpty()) return;
        commitEdit(start, end, accepted, TextAffinity.UPSTREAM);
    }

    final void copySelection(boolean cut) {
        if (cursor() == anchor.index()) return;
        int start = Math.min(cursor(), anchor.index()), end = Math.max(cursor(), anchor.index());
        runtime.clipboardText(text.substring(start, end));
        resetBlink();
        if (cut) deleteSelection(TextAffinity.DOWNSTREAM);
    }

    final void paste(String value) {
        if (value == null || value.isEmpty()) return;
        String clean = sanitizePaste(value);
        if (!clean.isEmpty()) replaceSelection(clean);
    }

    final boolean handleCommonEditKey(UiKey key, boolean command) {
        if (command) {
            if (key == UiKey.A) {
                onBeforeSelectAll();
                anchor = new TextCaret(0);
                moveCursor(text.length(), true);
                return true;
            }
            if (key == UiKey.C || key == UiKey.X) {
                copySelection(key == UiKey.X);
                return true;
            }
            if (key == UiKey.V) {
                paste(runtime.clipboardText());
                return true;
            }
        }
        if (key == UiKey.BACKSPACE) {
            if (!deleteSelection(TextAffinity.UPSTREAM) && cursor() > 0) {
                commitEdit(TextEditing.previousBoundary(text, cursor()), cursor(), "", TextAffinity.UPSTREAM);
            }
            return true;
        }
        if (key == UiKey.DELETE) {
            if (!deleteSelection(TextAffinity.DOWNSTREAM) && cursor() < text.length()) {
                commitEdit(cursor(), TextEditing.nextBoundary(text, cursor()), "", TextAffinity.DOWNSTREAM);
            }
            return true;
        }
        return false;
    }

    final void resetBlink() { lastEditNanos = nanoTime(); }

    final void syncFocusBlink(PaintContext context) {
        if (context.focused() && !wasFocused) resetBlink();
        wasFocused = context.focused();
    }

    final boolean caretBlinkVisible(PaintContext context) {
        if (!context.focused() || context.disabled()) return false;
        long elapsed = context.nanoTime() - lastEditNanos;
        return elapsed < 0 || (elapsed / CARET_BLINK_NANOS) % 2 == 0;
    }

    final boolean paintEditorSurface(PaintContext context, CustomPainter fullThemePainter,
                                     CustomPainter surfaceThemePainter) {
        CustomPainter delegate = painter != null ? painter : fullThemePainter;
        if (delegate != null) {
            delegate.paint(context);
            return false;
        }
        if (surfaceThemePainter != null) surfaceThemePainter.paint(context);
        else TextEditing.paintSurface(context, style);
        return true;
    }

    @Override CursorShape defaultCursor(double x, double y) { return CursorShape.TEXT; }
    @Override boolean isFocusableNode() { return true; }
    @Override boolean capturesTextInput() { return true; }
    @Override int defaultTextColor(UiTheme theme) { return theme.inputTextColor(); }
    @Override boolean onMouseUp(double x, double y, int button, boolean inside) { return button == 0; }
    @Override void onUnmount() { onInvalidateTextMetrics(); }

    @Override
    boolean onCharTyped(int codePoint) {
        if (disabled || !TextEditing.isPrintableCodePoint(codePoint)) return false;
        onBeforeCharTyped();
        replaceSelection(new String(Character.toChars(codePoint)));
        return true;
    }
}
