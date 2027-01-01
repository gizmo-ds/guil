package dev.aika.guil.ui;

import dev.aika.guil.MeasureInput;
import dev.aika.guil.Node;
import dev.aika.guil.Size;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Shared state, configuration, and editing primitives for single- and multiline editors. */
public abstract class TextEditor<S extends TextEditor<S>> extends FluentNode<S> {
    static final long CARET_BLINK_NANOS = 500_000_000L;

    // Store only the changed range, not a copy of the entire document per keystroke.
    private static final int HISTORY_LIMIT = 100;
    private record Edit(int start, String removed, String inserted, TextCaret caretBefore,
                        TextCaret anchorBefore, TextAffinity affinity, Runnable restoreDraft) { }
    private final ArrayDeque<Edit> undo = new ArrayDeque<>(1);
    private final ArrayDeque<Edit> redo = new ArrayDeque<>(1);

    String text = "";
    private boolean readOnly;
    private Boolean externalValidity;
    private Predicate<String> validator;
    private boolean valid = true;
    private TextContent placeholder = RichText.EMPTY;
    private Label placeholderLabel;
    private float naturalHeight;
    private float fontScale;
    private int lineHeight;
    private int lineInset;
    TextCaret caret = new TextCaret(0);
    TextCaret anchor = caret;
    private int maxLength = Integer.MAX_VALUE;
    private State<String> boundState;
    private Consumer<String> onChange;
    Consumer<String> onSubmit;
    // A composite control may have committed state that cannot be parsed from its draft.
    Runnable restoreDraft;
    CustomPainter painter;
    long lastEditNanos;
    boolean wasFocused;

    TextEditor(Node layout) {
        super(layout, List.of(), false);
        layout.measure(this::measureContent);
        registerParts("selection", "caret");
        gcssState(GcssData.READ_WRITE, true);
    }

    abstract int textWidth(TextMeasurer measurer);
    int rows() { return 1; }

    final int lineHeight(TextMeasurer measurer) {
        if (lineHeight == 0) {
            naturalHeight = measurer.lineHeight();
            fontScale = GcssTypography.scale(style, measurer);
            lineHeight = Math.max(1, Math.round(GcssTypography.lineHeight(style, naturalHeight, fontScale)));
            lineInset = Math.round((lineHeight - naturalHeight * fontScale) / 2);
        }
        return lineHeight;
    }

    final void paintLine(PaintContext context, TextEditing.Line row, UiRect content, int scroll, int top) {
        row.paint(context, content, scroll, top + lineInset, Math.round(naturalHeight));
    }

    Size measureContent(MeasureInput input) {
        TextMeasurer measurer = runtime.textMeasurer();
        int step = lineHeight(measurer);
        float width = 0;
        if (input.knownWidth().isEmpty()) {
            if (placeholderShown()) {
                width = placeholderLabel().measuredWidth;
            } else if (!text.isEmpty()) {
                width = textWidth(measurer) + 1f; // Leave room for the trailing insertion point.
            }
        }
        // An empty editor still needs a target, sized from the font rather than a fixed skin.
        return new Size(Math.max(step, width), (float) step * rows());
    }

    public boolean readOnly() { return readOnly; }

    /** Keep selection and copying available while preventing user edits. */
    public S readOnly(boolean value) {
        checkMutation();
        readOnly = value;
        gcssState(GcssData.READ_WRITE, !value);
        updateValidityStates();
        return self();
    }

    public S readOnly(ReadOnlyState<Boolean> state) {
        bindReplacing("readOnly", state, value -> readOnly(Boolean.TRUE.equals(value)));
        return self();
    }

    public boolean valid() { return valid; }

    /** Supply external validity in addition to any text validator. */
    public S valid(boolean value) {
        checkMutation();
        externalValidity = value;
        validateText();
        return self();
    }

    public S valid(ReadOnlyState<Boolean> state) {
        bindReplacing("valid", state, value -> valid(Boolean.TRUE.equals(value)));
        return self();
    }

    /** Test the current text and subsequent edits. Pass null to remove this constraint. */
    public S validator(Predicate<String> validator) {
        checkMutation();
        this.validator = validator;
        validateText();
        return self();
    }

    private void validateText() {
        valid = !Boolean.FALSE.equals(externalValidity) && (validator == null || validator.test(text));
        updateValidityStates();
    }

    private void updateValidityStates() {
        boolean participates = !readOnly && (externalValidity != null || validator != null);
        gcssState(GcssData.VALID, participates && valid);
        gcssState(GcssData.INVALID, participates && !valid);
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
        bindReplacing("text", state, ignored -> {
            // An earlier observer may have replaced the value during this notification.
            String current = state.get();
            if (current != text) text(current == null ? "" : current);
        });
        if (boundState != state) clearHistory();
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
        if (this.placeholder == placeholder) return self();
        boolean shown = placeholderShown();
        this.placeholder = placeholder;
        placeholderLabel = null;
        if (text.isEmpty()) contentChanged(shown);
        return self();
    }

    @Override final boolean supportsPlaceholder() { return true; }

    @Override final int gcssStates() {
        return super.gcssStates() | (placeholderShown() ? GcssData.PLACEHOLDER_SHOWN : 0);
    }

    final boolean placeholderShown() {
        return text.isEmpty() && (!(placeholder instanceof RichText rich) || !rich.isEmpty());
    }

    private void contentChanged(boolean wasShown) {
        if (validator != null) validateText();
        if (wasShown != placeholderShown()) GcssStyleResolver.stateChanged(this, GcssData.PLACEHOLDER_SHOWN);
        layout.invalidateMeasure();
        markDirty();
    }

    @Override
    void onInvalidateTextMetrics() {
        lineHeight = 0;
        placeholderLabel = null;
        layout.invalidateMeasure();
    }

    private Label placeholderLabel() {
        if (placeholderLabel == null) placeholderLabel = new Label(placeholder, style, fontScale);
        return placeholderLabel;
    }

    final void paintPlaceholder(PaintContext context, UiRect content, int y) {
        if (!placeholderShown()) return;
        int color = style.placeholderColor() != null ? style.placeholderColor() : context.theme().placeholderColor();
        placeholderLabel().paint(context, style, content, y + lineInset, color);
    }

    // Unwrapped, non-editable text shared by placeholders and virtual input parts.
    final class Label {
        private final TextContent value;
        private final float scale;
        private TextSpan[] spans;
        private int[] widths, rtlOffsets;
        private int width;
        final float measuredWidth, measuredHeight;

        Label(TextContent value, UiStyle style, float scale) {
            this.value = value;
            this.scale = scale;
            if (value instanceof HostText host) {
                Size size = validateSize(host.measure(Float.POSITIVE_INFINITY, false, style), "HostText.measure");
                measuredWidth = size.width() * scale;
                measuredHeight = size.height() * scale;
                return;
            }
            TextMeasurer measurer = runtime.textMeasurer();
            List<TextSpan> source = ((RichText) value).spans();
            spans = new TextSpan[source.size()];
            widths = new int[source.size()];
            boolean wordStart = true;
            for (int i = 0; i < spans.length; i++) {
                TextSpan span = source.get(i);
                String text = span.text();
                String transformed = GcssTypography.transform(style, text, wordStart);
                if (!text.isEmpty()) wordStart = !Character.isLetterOrDigit(text.codePointBefore(text.length()));
                spans[i] = GcssTypography.span(style, span.withText(transformed));
                widths[i] = Math.round(GcssTypography.measure(measurer, style, spans[i], scale).width());
                width += widths[i];
            }
            measuredWidth = width * scale;
            measuredHeight = naturalHeight * scale;
        }

        void paint(PaintContext context, UiStyle style, UiRect content, int y, int color) {
            if (scale == 0) return;
            TextHorizontalAlign align = GcssTypography.align(style, TextHorizontalAlign.START);
            boolean rtl = isRtl();
            PaintCanvas canvas = context.canvas();
            PaintCanvas backend = scale == 1 ? null : TextScale.requireTransforms(canvas);
            int available = Math.round(content.width() / scale);
            if (backend != null) backend.pushTransform(TextScale.translate(content.left(), scale), TextScale.translate(y, scale), scale, 1);
            try {
                if (value instanceof HostText host) {
                    VisualGeometry local = scale == 1 ? VisualGeometry.IDENTITY
                        : new VisualGeometry(TextScale.translate(content.left(), scale), TextScale.translate(y, scale), scale);
                    PaintCanvas target = backend == null ? canvas : new TransformedPaintCanvas(backend, geometry.append(local));
                    PaintContext label = new PaintContext(target, TextEditor.this, local.localClip(context.bounds()),
                        local.localClip(context.visibleBounds()), context.hovered(), context.focused(), context.pressed(),
                        context.disabled(), local.localX(context.mouseX()), local.localY(context.mouseY()), color,
                        context.textShadow(), context.nanoTime(), context.theme(), context.opacity(), context.focusVisible(), context.part());
                    UiRect box = new UiRect(content.left(), y, content.left() + available, y + Math.round((content.bottom() - y) / scale));
                    host.paint(label, box, false, align.physical(rtl));
                    return;
                }
                if (rtl && rtlOffsets == null) rtlOffsets = TextNode.rtlOffsets(((RichText) value).spans(), widths, width);
                int left = content.left() + align.offset(available - width, rtl);
                int x = left;
                for (int i = 0; i < spans.length; i++) {
                    if (rtl) x = left + rtlOffsets[i];
                    GcssTypography.draw(canvas, style, spans[i], x, y, widths[i], Math.round(naturalHeight),
                        color, context.textShadow(), scale, runtime.textMeasurer());
                    x += widths[i];
                }
            } finally {
                if (backend != null) backend.popTransform();
            }
        }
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
    abstract boolean handleEditorKey(UiKey key, boolean shift, boolean command);
    void onRangeReplaced(String previous, int start, int end, String replacement) { }

    void onTextUnchanged() { }
    void onFullTextChanged() { }
    void onAfterCommit() { }
    void onAfterCursorMove() { }
    void onBeforeCharTyped() { }
    void onBeforeSelectAll() { }

    final void clearHistory() {
        undo.clear();
        redo.clear();
    }

    private void replaceFullText(String next) {
        clearHistory();
        boolean shown = placeholderShown();
        text = next;
        onFullTextChanged();
        caret = new TextCaret(TextEditing.floorBoundary(text, Math.min(cursor(), text.length())));
        anchor = caret;
        contentChanged(shown);
        onAfterCommit();
    }

    /** A formatted value committed by a composite control is a user edit, not a model reset. */
    final void replaceFromUser(String next) {
        if (!text.equals(next)) commitEdit(0, text.length(), next, TextAffinity.UPSTREAM);
    }

    private void commitEdit(int start, int end, String replacement, TextAffinity affinity) {
        String removed = text.substring(start, end);
        if (removed.equals(replacement)) {
            moveCursor(insertionCaret(end, affinity), false);
            // The editor may show a truncated or sanitized version of the model.
            if (boundState != null && !text.equals(boundState.get())) {
                boundState.set(text);
                if (onChange != null) onChange.accept(text);
            }
            return;
        }
        Edit edit = new Edit(start, removed, replacement, caret, anchor, affinity, restoreDraft);
        redo.clear();
        if (undo.size() == HISTORY_LIMIT) undo.removeFirst();
        applyEdit(edit, false);
    }

    private TextCaret insertionCaret(int index, TextAffinity affinity) {
        int offset = TextEditing.floorBoundary(text, index);
        return new TextCaret(offset, offset == 0 || text.charAt(offset - 1) == '\n' ? TextAffinity.DOWNSTREAM : affinity);
    }

    private void replayEdit(boolean backwards) {
        Edit edit = (backwards ? undo : redo).pollLast();
        if (edit != null) applyEdit(edit, backwards);
    }

    private void applyEdit(Edit edit, boolean backwards) {
        int start = edit.start;
        int end = start + (backwards ? edit.inserted : edit.removed).length();
        String replacement = backwards ? edit.removed : edit.inserted;
        // A lower maxLength can make older edits unreachable. Never replay a partial edit.
        if (limitInsertion(start, end, replacement).length() != replacement.length()) {
            (backwards ? undo : redo).clear();
            return;
        }
        (backwards ? redo : undo).addLast(edit);
        boolean wasShown = placeholderShown();
        String previous = text;
        String next = previous.substring(0, start) + replacement + previous.substring(end);
        text = next;
        onRangeReplaced(previous, start, end, replacement);
        caret = backwards ? edit.caretBefore : insertionCaret(start + replacement.length(), edit.affinity);
        anchor = backwards ? edit.anchorBefore : caret;
        resetBlink();
        contentChanged(wasShown);
        onAfterCommit();
        if (boundState != null) boundState.set(next);
        if (backwards && edit.restoreDraft != null) {
            restoreDraft = edit.restoreDraft;
            restoreDraft.run();
        } else if (onChange != null) {
            onChange.accept(text);
        }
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

    private boolean deleteSelection(TextAffinity affinity) {
        if (cursor() == anchor.index()) return false;
        int start = Math.min(cursor(), anchor.index()), end = Math.max(cursor(), anchor.index());
        commitEdit(start, end, "", affinity);
        return true;
    }

    final void replaceSelection(String insertion) {
        int start = Math.min(cursor(), anchor.index()), end = Math.max(cursor(), anchor.index());
        String accepted = limitInsertion(start, end, insertion);
        if (accepted.isEmpty()) return;
        commitEdit(start, end, accepted, TextAffinity.UPSTREAM);
    }

    private String limitInsertion(int start, int end, String insertion) {
        // The UTF-16 length is an upper bound; most edits need no code point scan.
        if (insertion.length() <= maxLength - (text.length() - (end - start))) return insertion;
        int available = maxLength - text.codePointCount(0, start) - text.codePointCount(end, text.length());
        return TextEditing.limitCodePoints(insertion, Math.max(0, available));
    }

    private void copySelection(boolean cut) {
        if (cursor() == anchor.index()) return;
        int start = Math.min(cursor(), anchor.index()), end = Math.max(cursor(), anchor.index());
        runtime.clipboardText(text.substring(start, end));
        resetBlink();
        if (cut) deleteSelection(TextAffinity.DOWNSTREAM);
    }

    private void paste(String value) {
        if (value == null || value.isEmpty()) return;
        String clean = sanitizePaste(value);
        if (!clean.isEmpty()) replaceSelection(clean);
    }

    @Override
    final boolean onKeyDown(UiKey key, int modifiers) {
        if (disabled) return false;
        boolean shift = KeyModifiers.has(modifiers, KeyModifiers.SHIFT);
        boolean command = KeyModifiers.has(modifiers, KeyModifiers.CONTROL | KeyModifiers.META);
        // Some layouts report AltGr text input as Ctrl+Alt. Never treat it as a shortcut.
        if (command && KeyModifiers.has(modifiers, KeyModifiers.ALT)) return false;
        if (readOnly && (key == UiKey.DELETE || key == UiKey.BACKSPACE
                || command && (key == UiKey.X || key == UiKey.V))) return false;
        if (command) {
            if (key == UiKey.Z || key == UiKey.Y) {
                if (readOnly || key == UiKey.Y && shift) return false;
                replayEdit(key == UiKey.Z && !shift);
                return true;
            }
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
        return handleEditorKey(key, shift, command);
    }

    final void resetBlink() { lastEditNanos = nanoTime(); }

    final void syncFocusBlink(PaintContext context) {
        if (context.focused() && !wasFocused) resetBlink();
        wasFocused = context.focused();
    }

    final boolean caretBlinkVisible(PaintContext context) {
        if (!context.focused() || context.disabled()) return false;
        if (motionPreference() == MotionPreference.OFF) return true;
        long elapsed = context.nanoTime() - lastEditNanos;
        return elapsed < 0 || (elapsed / CARET_BLINK_NANOS) % 2 == 0;
    }

    abstract CustomPainter editorPainter(UiTheme theme);
    abstract void paintContent(PaintContext context);

    @Override
    final void paintSelf(PaintContext context) {
        if (context.visibleBounds().isEmpty()) return;
        CustomPainter themed = editorPainter(context.theme());
        if (painter == null && themed == null) paintControl(context);
        else context.paintWith(painter, themed, this::paintControl);
    }

    private void paintControl(PaintContext context) {
        super.paintSelf(context);
        if (context.focused() && !context.disabled() && needsFocusOutline(context)) paintFocusOutline(context);
        paintContent(context);
    }

    private boolean needsFocusOutline(PaintContext context) {
        if (style.focusOutlineColor() != null) return true;
        if (!context.focusVisible() || style.declares("outline-style")) return false;
        if (surfacePainter != null || context.theme().surfacePainter(styleType()) != null) return true;
        return !hasBorderStyle() && (borderColor(context.theme(), true) >>> 24) == 0;
    }

    @Override
    void paintDefaultSurface(PaintContext context) {
        super.paintDefaultSurface(context);
        boolean focused = context.focused() && !context.disabled();
        if (focused && style.focusOutlineColor() != null || hasBorderStyle()) return;
        int border = borderColor(context.theme(), focused);
        if ((border >>> 24) != 0) drawOutline(context.canvas(), context.bounds(), context.visibleBounds(), border);
    }

    private int borderColor(UiTheme theme, boolean focused) {
        if (style.borderColor() != null) return style.borderColor();
        return focused ? theme.controlFocusedBorder() : theme.controlBorder();
    }

    private boolean hasBorderStyle() {
        for (int i = 0; i < 4; i++) {
            if (style.declares(GcssBox.STYLES.get(i)) || style.declares(GcssBox.WIDTHS.get(i))
                    || style.property(GcssBox.COLORS.get(i), Object.class) != null) return true;
        }
        return false;
    }

    @Override Integer backgroundColor(UiTheme theme, UiState state) {
        return style.backgroundColor() != null ? style.backgroundColor() : theme.controlBackground();
    }

    final void paintCaret(PaintContext context, UiRect content, UiRect clip, int offset, int scroll, int top, int bottom) {
        if (!caretBlinkVisible(context)) return;
        boolean rtl = isRtl();
        int x = TextEditing.screenX(content, rtl, offset, scroll) - (rtl ? 1 : 0);
        if (offset - scroll == content.width()) x += rtl ? 1 : -1;
        TextEditing.highlight(context, this, "caret", partStyle("caret"), clip, x, top, x + 1, bottom, context.textColor());
    }

    @Override CursorShape defaultCursor(double x, double y) { return CursorShape.TEXT; }
    @Override boolean isFocusableNode() { return true; }
    @Override boolean capturesTextInput() { return !readOnly; }
    @Override int defaultTextColor(UiTheme theme) { return theme.inputTextColor(); }
    @Override boolean onMouseUp(double x, double y, int button, boolean inside) { return button == 0; }
    @Override void onUnmount() {
        clearHistory();
        onInvalidateTextMetrics();
    }

    @Override
    boolean onCharTyped(int codePoint) {
        if (disabled || readOnly || !TextEditing.isPrintableCodePoint(codePoint)) return false;
        onBeforeCharTyped();
        replaceSelection(new String(Character.toChars(codePoint)));
        return true;
    }
}
