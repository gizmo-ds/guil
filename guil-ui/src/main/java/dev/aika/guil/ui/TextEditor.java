package dev.aika.guil.ui;

import dev.aika.guil.MeasureInput;
import dev.aika.guil.Node;
import dev.aika.guil.Size;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Shared state, configuration, and editing primitives for {@link TextField} and {@link TextArea}. */
public abstract sealed class TextEditor<S extends TextEditor<S>> extends FluentNode<S>
        permits TextField, TextArea {
    static final long CARET_BLINK_NANOS = 500_000_000L;

    String text = "";
    private boolean readOnly;
    private Boolean externalValidity;
    private Predicate<String> validator;
    private boolean valid = true;
    private TextContent placeholder = RichText.EMPTY;
    private TextSpan[] placeholderSpans;
    private int[] placeholderWidths;
    private int[] placeholderRtlOffsets;
    private int placeholderWidth;
    private float naturalHeight;
    private float fontScale;
    private int lineHeight;
    private int lineInset;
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
        layout.measure(this::measureContent);
        registerParts("selection", "caret");
        cssState(CssData.READ_WRITE, true);
    }

    abstract int textWidth(TextMeasurer measurer);
    int rows() { return 1; }

    final int lineHeight(TextMeasurer measurer) {
        if (lineHeight == 0) {
            naturalHeight = measurer.lineHeight();
            fontScale = CssTypography.scale(style, measurer);
            lineHeight = Math.max(1, Math.round(CssTypography.lineHeight(style, naturalHeight, fontScale)));
            lineInset = Math.round((lineHeight - naturalHeight * fontScale) / 2);
        }
        return lineHeight;
    }

    final void paintLine(PaintContext context, TextEditing.Line row, UiRect content, int scroll, int top) {
        row.paint(context, content, scroll, top + lineInset, Math.round(naturalHeight));
    }

    private Size measureContent(MeasureInput input) {
        TextMeasurer measurer = runtime.textMeasurer();
        int step = lineHeight(measurer);
        float width = 0;
        if (input.knownWidth().isEmpty()) {
            if (placeholderShown()) {
                if (placeholder instanceof HostText host) {
                    width = validateSize(host.measure(Float.POSITIVE_INFINITY, false, style), "HostText.measure").width() * fontScale;
                } else {
                    preparePlaceholder((RichText) placeholder, measurer, fontScale);
                    width = placeholderWidth * fontScale;
                }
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
        cssState(CssData.READ_WRITE, !value);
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
        cssState(CssData.VALID, participates && valid);
        cssState(CssData.INVALID, participates && !valid);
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
        if (this.placeholder == placeholder) return self();
        boolean shown = placeholderShown();
        this.placeholder = placeholder;
        invalidatePlaceholder();
        if (text.isEmpty()) contentChanged(shown);
        return self();
    }

    final boolean placeholderShown() {
        return text.isEmpty() && (!(placeholder instanceof RichText rich) || !rich.isEmpty());
    }

    private void contentChanged(boolean wasShown) {
        if (validator != null) validateText();
        if (wasShown != placeholderShown()) CssStyleResolver.stateChanged(this, CssData.PLACEHOLDER_SHOWN);
        layout.invalidateMeasure();
        markDirty();
    }

    @Override
    void onInvalidateTextMetrics() {
        lineHeight = 0;
        invalidatePlaceholder();
        layout.invalidateMeasure();
    }

    private void invalidatePlaceholder() {
        placeholderSpans = null;
        placeholderWidths = null;
        placeholderRtlOffsets = null;
    }

    private void preparePlaceholder(RichText rich, TextMeasurer measurer, float scale) {
        if (placeholderSpans != null) return;
        List<TextSpan> spans = rich.spans();
        placeholderSpans = new TextSpan[spans.size()];
        placeholderWidths = new int[spans.size()];
        placeholderWidth = 0;
        boolean wordStart = true;
        for (int i = 0; i < spans.size(); i++) {
            TextSpan span = spans.get(i);
            String value = span.text();
            String transformed = CssTypography.transform(style, value, wordStart);
            if (!value.isEmpty()) wordStart = !Character.isLetterOrDigit(value.codePointBefore(value.length()));
            TextSpan styled = CssTypography.span(style, span.withText(transformed));
            placeholderSpans[i] = styled;
            placeholderWidths[i] = Math.round(CssTypography.measure(measurer, style, styled, scale).width());
            placeholderWidth += placeholderWidths[i];
        }
    }

    final void paintPlaceholder(PaintContext context, UiRect content, int y) {
        if (!placeholderShown()) return;
        int color = style.placeholderColor() != null ? style.placeholderColor() : context.theme().placeholderColor();
        TextHorizontalAlign align = CssTypography.align(style, TextHorizontalAlign.START);
        TextMeasurer measurer = runtime.textMeasurer();
        float scale = fontScale;
        if (scale == 0) return;
        y += lineInset;
        boolean rtl = isRtl();
        PaintCanvas canvas = context.canvas();
        PaintCanvas backend = scale == 1 ? null : TextScale.requireTransforms(canvas);
        int width = Math.round(content.width() / scale);
        if (backend != null) backend.pushTransform(TextScale.translate(content.left(), scale), TextScale.translate(y, scale), scale, 1);
        try {
            if (placeholder instanceof HostText host) {
                VisualGeometry local = scale == 1 ? VisualGeometry.IDENTITY
                    : new VisualGeometry(TextScale.translate(content.left(), scale), TextScale.translate(y, scale), scale);
                PaintCanvas target = backend == null ? canvas : new TransformedPaintCanvas(backend, geometry.append(local));
                PaintContext hint = new PaintContext(target, this, local.localClip(context.bounds()), local.localClip(context.visibleBounds()),
                    context.hovered(), context.focused(), context.pressed(), context.disabled(), local.localX(context.mouseX()),
                    local.localY(context.mouseY()), color, context.textShadow(), context.nanoTime(), context.theme(), context.opacity(),
                    context.focusVisible());
                UiRect box = new UiRect(content.left(), y, content.left() + width, y + Math.round((content.bottom() - y) / scale));
                host.paint(hint, box, false, align.physical(rtl));
                return;
            }
            RichText rich = (RichText) placeholder;
            preparePlaceholder(rich, measurer, scale);
            if (rtl && placeholderRtlOffsets == null) {
                placeholderRtlOffsets = TextNode.rtlOffsets(rich.spans(), placeholderWidths, placeholderWidth);
            }
            int left = content.left() + align.offset(width - placeholderWidth, rtl);
            int x = left;
            for (int i = 0; i < placeholderSpans.length; i++) {
                if (rtl) x = left + placeholderRtlOffsets[i];
                CssTypography.draw(canvas, style, placeholderSpans[i], x, y, placeholderWidths[i],
                    Math.round(naturalHeight), color, context.textShadow(), scale, measurer);
                x += placeholderWidths[i];
            }
        } finally {
            if (backend != null) backend.popTransform();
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
    abstract void commitEdit(int start, int end, String replacement, TextAffinity affinity);

    void onTextUnchanged() { }
    void onFullTextChanged() { }
    void onAfterTextReset() { }
    void onAfterCommit() { }
    void onAfterCursorMove() { }
    void onBeforeCharTyped() { }
    void onBeforeSelectAll() { }

    private void replaceFullText(String next) {
        boolean shown = placeholderShown();
        text = next;
        onFullTextChanged();
        caret = new TextCaret(TextEditing.floorBoundary(text, Math.min(cursor(), text.length())));
        anchor = caret;
        contentChanged(shown);
        onAfterTextReset();
    }

    final void finishCommit(boolean wasShown, int nextCursor, TextAffinity affinity) {
        String next = text;
        int offset = TextEditing.floorBoundary(next, Math.max(0, Math.min(next.length(), nextCursor)));
        TextAffinity resolved = offset == 0 || next.charAt(offset - 1) == '\n' ? TextAffinity.DOWNSTREAM : affinity;
        caret = new TextCaret(offset, resolved);
        anchor = caret;
        resetBlink();
        contentChanged(wasShown);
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
        if (readOnly && (key == UiKey.DELETE || key == UiKey.BACKSPACE
                || command && (key == UiKey.X || key == UiKey.V))) return false;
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
        if (surfacePainter != null) surfacePainter.paint(context);
        else if (surfaceThemePainter != null) surfaceThemePainter.paint(context);
        else {
            super.paintSelf(context);
            UiTheme theme = context.theme();
            boolean focused = context.focused() && !context.disabled();
            if (focused && style.focusOutlineColor() != null) paintFocusOutline(context);
            else if (!hasBorderStyle()) {
                int border = style.borderColor() != null ? style.borderColor()
                    : focused ? theme.controlFocusedBorder() : theme.controlBorder();
                if ((border >>> 24) != 0) drawOutline(context.canvas(), context.bounds(), context.visibleBounds(), border);
                else if (focused && context.focusVisible() && !style.declares("outline-style")) paintFocusOutline(context);
            }
        }
        return true;
    }

    private boolean hasBorderStyle() {
        for (int i = 0; i < 4; i++) {
            if (style.declares(CssBox.STYLES.get(i)) || style.declares(CssBox.WIDTHS.get(i))
                    || style.property(CssBox.COLORS.get(i), Object.class) != null) return true;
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
    @Override void onUnmount() { onInvalidateTextMetrics(); }

    @Override
    boolean onCharTyped(int codePoint) {
        if (disabled || readOnly || !TextEditing.isPrintableCodePoint(codePoint)) return false;
        onBeforeCharTyped();
        replaceSelection(new String(Character.toChars(codePoint)));
        return true;
    }
}
