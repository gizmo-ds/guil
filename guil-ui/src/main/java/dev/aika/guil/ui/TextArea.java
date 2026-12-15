package dev.aika.guil.ui;

import dev.aika.guil.Node;

import java.util.HashMap;

/**
 * A focusable multiline text input with hard line breaks, selection, clipboard support,
 * and independent horizontal and vertical scrolling.
 *
 * <p>Plain Enter inserts a newline. Submission is bound to Ctrl/Cmd+Enter so that Enter
 * remains available for editing.</p>
 */
public final class TextArea extends TextEditor<TextArea> {
    @Override
    TextArea self() { return this; }

    private static final float WHEEL_STEP = 20.0f;

    private int scrollX;
    private int scrollY;
    private int desiredCaretX = -1;
    private int[] lineStarts = {0};
    private int[] lineWidths;
    private final HashMap<Integer, TextEditing.Line> visibleRows = new HashMap<>();
    private String measuredText;
    private TextMeasurer measuredWith;
    private boolean measuredRtl;
    private int widestLineWidth;

    TextArea() {
        super(Node.leaf().minWidth(160).height(60).padding(4, 6));
    }

    /** Current horizontal scroll offset in logical pixels. */
    public int scrollX() { return scrollX; }
    /** Current vertical scroll offset in logical pixels. */
    public int scrollY() { return scrollY; }
    /** Number of hard lines, including a trailing empty line after a final newline. */
    public int lineCount() { return lineStarts().length; }

    @Override String sanitizeText(String value) { return TextEditing.normalizeLineEndings(value); }
    @Override String sanitizePaste(String value) { return TextEditing.normalizeMultiline(value); }
    @Override void onTextUnchanged() { ensureCaretVisible(); }
    @Override void onFullTextChanged() { rebuildLineStarts(); desiredCaretX = -1; }
    @Override void onAfterTextReset() { ensureCaretVisible(); }
    @Override void onAfterCommit() { desiredCaretX = -1; ensureCaretVisible(); }
    @Override void onAfterCursorMove() { ensureCaretVisible(); }
    @Override void onBeforeCharTyped() { desiredCaretX = -1; }
    @Override void onBeforeSelectAll() { desiredCaretX = -1; }

    @Override boolean isScrollable() { return true; }

    @Override
    boolean onMouseDown(double x, double y, int button) {
        if (button != 0 || disabled) return false;
        desiredCaretX = -1;
        moveCursor(cursorAt(x, y), false);
        return true;
    }

    @Override
    boolean onMouseDrag(double x, double y, int button, double deltaX, double deltaY) {
        if (button != 0 || disabled) return false;
        desiredCaretX = -1;
        moveCursor(cursorAt(x, y), true);
        return true;
    }

    @Override
    boolean onMouseScroll(double x, double y, double deltaX, double deltaY) {
        if (disabled || runtime == null) return false;
        int nextX = scrollTarget(scrollX, isRtl() ? -deltaX : deltaX, maxScrollX());
        int nextY = scrollTarget(scrollY, deltaY, maxScrollY());
        if (nextX == scrollX && nextY == scrollY) return false;
        scrollX = nextX;
        scrollY = nextY;
        return true;
    }

    @Override
    boolean onKeyDown(UiKey key, int modifiers) {
        if (disabled) return false;
        boolean shift = KeyModifiers.has(modifiers, KeyModifiers.SHIFT);
        boolean command = KeyModifiers.has(modifiers, KeyModifiers.CONTROL)
            || KeyModifiers.has(modifiers, KeyModifiers.META);
        if (key == UiKey.LEFT || key == UiKey.RIGHT) {
            desiredCaretX = -1;
            moveHorizontally(key, shift, command);
            return true;
        }
        if (command) {
            if (key == UiKey.HOME) { desiredCaretX = -1; moveCursor(0, shift); return true; }
            if (key == UiKey.END) { desiredCaretX = -1; moveCursor(text.length(), shift); return true; }
            if (key == UiKey.ENTER) {
                if (onSubmit != null) onSubmit.accept(text);
                return true;
            }
        }
        if (handleCommonEditKey(key, command)) return true;
        if (key == UiKey.ENTER) { replaceSelection("\n"); return true; }
        if (key == UiKey.UP) { moveVertically(-1, shift); return true; }
        if (key == UiKey.DOWN) { moveVertically(1, shift); return true; }
        if (key == UiKey.PAGE_UP) { moveVertically(-pageLines(), shift); return true; }
        if (key == UiKey.PAGE_DOWN) { moveVertically(pageLines(), shift); return true; }
        if (key == UiKey.HOME) {
            desiredCaretX = -1;
            int[] starts = lineStarts();
            moveCursor(starts[lineIndex(starts, cursor())], shift);
            return true;
        }
        if (key == UiKey.END) {
            desiredCaretX = -1;
            int[] starts = lineStarts();
            int line = lineIndex(starts, cursor());
            moveCursor(lineEnd(starts, line), shift);
            return true;
        }
        return false;
    }

    @Override
    void commitEdit(int start, int end, String replacement, TextAffinity affinity) {
        String prev = text;
        String next = prev.substring(0, start) + replacement + prev.substring(end);
        boolean singleLine = !containsNewline(prev, start, end) && replacement.indexOf('\n') < 0;
        text = next;
        if (singleLine) {
            updateSingleLine(prev, start, replacement.length() - (end - start));
        } else {
            rebuildLineStarts();
        }
        finishCommit(next, start + replacement.length(), affinity);
    }

    private void updateSingleLine(String prev, int start, int delta) {
        int editedLine = lineIndex(lineStarts, start);
        if (delta != 0) {
            for (int i = editedLine + 1; i < lineStarts.length; i++) {
                lineStarts[i] += delta;
            }
        }
        visibleRows.remove(editedLine);
        if (delta != 0) {
            for (var entry : visibleRows.entrySet()) {
                if (entry.getKey() > editedLine) {
                    entry.getValue().rebase(lineStarts[entry.getKey()]);
                }
            }
        }
        if (runtime != null && lineWidths != null && measuredText == prev) {
            TextMeasurer measurer = runtime.textMeasurer();
            boolean rtl = isRtl();
            if (measuredWith == measurer && measuredRtl == rtl) {
                TextEditing.Line updated = new TextEditing.Line(
                    text, lineStarts[editedLine], lineEnd(lineStarts, editedLine), measurer, rtl);
                visibleRows.put(editedLine, updated);
                int oldWidth = lineWidths[editedLine];
                int newWidth = updated.width();
                lineWidths[editedLine] = newWidth;
                if (newWidth >= widestLineWidth) {
                    widestLineWidth = newWidth;
                } else if (oldWidth == widestLineWidth) {
                    int widest = 0;
                    for (int w : lineWidths) {
                        if (w > widest) widest = w;
                    }
                    widestLineWidth = widest;
                }
                measuredText = text;
                return;
            }
        }
        measuredText = null;
        lineWidths = null;
    }

    private static boolean containsNewline(String value, int from, int to) {
        for (int i = from; i < to; i++) {
            if (value.charAt(i) == '\n') return true;
        }
        return false;
    }

    private void moveHorizontally(UiKey key, boolean shift, boolean command) {
        int[] starts = lineStarts();
        int current = lineIndex(starts, cursor());
        boolean rtl = isRtl();
        if (!command && runtime != null) {
            TextMeasurer measurer = runtime.textMeasurer();
            TextEditing.Line row = row(starts, current, measurer, rtl);
            if (row.visual()) {
                boolean forward = (key == UiKey.RIGHT) != rtl;
                if (!shift && lineIndex(starts, anchor.index()) != current) {
                    moveCursor((cursor() > anchor.index()) == forward ? caret : anchor, false);
                    return;
                }
                TextCaret next = row.moveVisual(key, caret, anchor, shift);
                if (next == null) {
                    // Enter the adjacent line at the opposite physical edge, even for a mixed run.
                    int adjacent = current + (forward ? 1 : -1);
                    if (adjacent < 0 || adjacent >= starts.length) return;
                    TextEditing.Line target = row(starts, adjacent, measurer, rtl);
                    next = target.hitTest(forward ? 0 : target.width());
                }
                moveCursor(next, shift);
                return;
            }
        }
        int line = rtl ? current : -1;
        UiKey logical = line < 0 ? key : TextEditing.logicalArrow(key, text, starts[line], lineEnd(starts, line));
        boolean backward = logical == UiKey.LEFT;
        if (!command && !shift && cursor() != anchor.index()) {
            moveCursor(backward ? Math.min(cursor(), anchor.index()) : Math.max(cursor(), anchor.index()), false);
            return;
        }
        int target = command ? TextEditing.wordBoundary(text, cursor(), backward ? -1 : 1)
            : backward ? TextEditing.previousBoundary(text, cursor()) : TextEditing.nextBoundary(text, cursor());
        if (line >= 0 && (target < starts[line] || target > lineEnd(starts, line))) {
            // Crossing into the opposite direction would send the next identical key straight back.
            int next = command ? lineIndex(starts, target) : line + (backward ? -1 : 1);
            if (TextEditing.logicalArrow(key, text, starts[next], lineEnd(starts, next)) != logical) {
                target = backward ? starts[line] : lineEnd(starts, line);
            }
        }
        moveCursor(target, shift);
    }

    private void moveVertically(int delta, boolean extend) {
        if (runtime == null) return;
        TextMeasurer measurer = runtime.textMeasurer();
        int[] starts = lineStarts();
        int line = lineIndex(starts, cursor());
        int targetLine = clamp(line + delta, 0, starts.length - 1);
        if (targetLine == line) {
            if (!extend && cursor() != anchor.index()) moveCursor(caret, false);
            return;
        }
        int x = desiredCaretX;
        if (x < 0) x = caretX(measurer, isRtl());
        desiredCaretX = x;
        moveCursor(indexAtLineX(starts, targetLine, x, measurer), extend);
    }

    private int pageLines() {
        if (runtime == null) return 1;
        int height = contentBounds().height();
        return Math.max(1, height / lineHeight(runtime.textMeasurer()));
    }

    private TextCaret cursorAt(double x, double y) {
        UiRect content = contentBounds();
        TextMeasurer measurer = runtime.textMeasurer();
        int[] starts = lineStarts();
        int lineHeight = lineHeight(measurer);
        int line = (int) Math.floor((y - content.top() + scrollY) / lineHeight);
        line = clamp(line, 0, starts.length - 1);
        double localX = (isRtl() ? content.right() - x : x - content.left()) + scrollX;
        return indexAtLineX(starts, line, localX, measurer);
    }

    private TextCaret indexAtLineX(int[] starts, int line, double localX, TextMeasurer measurer) {
        return row(starts, line, measurer, isRtl()).hitTest(localX);
    }

    private TextEditing.Line row(int[] starts, int line, TextMeasurer measurer, boolean rtl) {
        TextEditing.Line cached = visibleRows.get(line);
        if (cached != null && cached.matches(measurer, rtl)) return cached;
        return new TextEditing.Line(text, starts[line], lineEnd(starts, line), measurer, rtl);
    }

    private int caretX(TextMeasurer measurer, boolean rtl) {
        int[] starts = lineStarts();
        int line = lineIndex(starts, cursor());
        TextEditing.Line row = row(starts, line, measurer, rtl);
        visibleRows.put(line, row);
        return row.offset(caret);
    }

    private int caretLine() {
        return lineIndex(lineStarts(), cursor());
    }

    private int lineHeight(TextMeasurer measurer) {
        return Math.max(1, Math.round(measurer.lineHeight()));
    }

    private void rebuildLineStarts() {
        int count = 1;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\n') count++;
        }
        int[] starts = new int[count];
        int line = 1;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\n') starts[line++] = i + 1;
        }
        lineStarts = starts;
        lineWidths = null;
        visibleRows.clear();
        measuredText = null;
    }

    private int[] lineStarts() {
        return lineStarts;
    }

    private int lineEnd(int[] starts, int line) {
        return line + 1 < starts.length ? starts[line + 1] - 1 : text.length();
    }

    private int lineIndex(int[] starts, int index) {
        int low = 0, high = starts.length - 1;
        while (low < high) {
            int middle = (low + high + 1) >>> 1;
            if (starts[middle] <= index) low = middle;
            else high = middle - 1;
        }
        return low;
    }

    private int maxScrollX() {
        if (runtime == null) return 0;
        int contentWidth = contentBounds().width();
        if (contentWidth <= 0) return 0;
        TextMeasurer measurer = runtime.textMeasurer();
        boolean rtl = isRtl();
        if (measuredText != text || measuredWith != measurer || measuredRtl != rtl) {
            if (measuredRtl != rtl || measuredWith != measurer) desiredCaretX = -1;
            measuredRtl = rtl;
            int[] starts = lineStarts();
            int[] widths = new int[starts.length];
            int widest = 0;
            for (int line = 0; line < starts.length; line++) {
                int width = row(starts, line, measurer, rtl).width();
                widths[line] = width;
                if (width > widest) widest = width;
            }
            lineWidths = widths;
            widestLineWidth = widest;
            measuredText = text;
            measuredWith = measurer;
        }
        return Math.max(0, widestLineWidth - contentWidth + 1);
    }

    private int maxScrollY() {
        if (runtime == null) return 0;
        int contentHeight = contentBounds().height();
        if (contentHeight <= 0) return 0;
        int lineHeight = lineHeight(runtime.textMeasurer());
        long max = (long) lineStarts().length * lineHeight - contentHeight;
        return (int) Math.max(0, Math.min(Integer.MAX_VALUE, max));
    }

    private void ensureCaretVisible() {
        if (runtime == null || !hasLayout()) return;
        UiRect content = contentBounds();
        if (content.width() <= 0 || content.height() <= 0) return;
        TextMeasurer measurer = runtime.textMeasurer();
        int lineHeight = lineHeight(measurer);
        int caretX = caretX(measurer, isRtl());
        int caretTop = caretLine() * lineHeight;
        int caretBottom = caretTop + lineHeight;
        int nextX = scrollX;
        if (caretX < nextX) nextX = caretX;
        else if (caretX + 1 > nextX + content.width()) nextX = caretX + 1 - content.width();
        int nextY = scrollY;
        if (caretTop < nextY) nextY = caretTop;
        else if (caretBottom > nextY + content.height()) nextY = caretBottom - content.height();
        nextX = clamp(nextX, 0, maxScrollX());
        nextY = clamp(nextY, 0, maxScrollY());
        if (nextX != scrollX || nextY != scrollY) {
            scrollX = nextX;
            scrollY = nextY;
        }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static int scrollTarget(int current, double delta, int max) {
        double target = current - delta * WHEEL_STEP;
        if (!(target > 0.0)) return 0;
        if (target >= max) return max;
        return (int) Math.round(target);
    }

    @Override
    void onInvalidateTextMetrics() {
        visibleRows.clear();
        lineWidths = null;
        measuredText = null;
        measuredWith = null;
        desiredCaretX = -1;
        widestLineWidth = 0;
    }

    @Override
    void onAfterLayout() {
        if (runtime == null || !hasLayout()) return;
        scrollX = clamp(scrollX, 0, maxScrollX());
        scrollY = clamp(scrollY, 0, maxScrollY());
    }

    @Override
    void paintSelf(PaintContext context) {
        UiRect visible = context.visibleBounds();
        if (visible.isEmpty()) return;
        UiTheme theme = context.theme();
        if (!paintEditorSurface(context, theme.textAreaPainter(), theme.textAreaSurfacePainter())) return;

        UiRect content = contentBounds();
        UiRect inner = content.intersect(visible);
        if (inner.isEmpty()) return;

        PaintCanvas canvas = context.canvas();
        TextMeasurer measurer = runtime.textMeasurer();
        int lineHeight = lineHeight(measurer);
        int[] starts = lineStarts();
        int color = context.disabled() ? theme.disabledTextColor() : context.textColor();
        syncFocusBlink(context);

        boolean rtl = isRtl();
        int cursorLine = caretLine();
        TextEditing.Line cursorRow = null;
        canvas.pushClip(inner.left(), inner.top(), inner.right(), inner.bottom());
        try {
            if (text.isEmpty() && !placeholder.isEmpty()) {
                int x = rtl ? content.right() - Math.round(measurer.measure(placeholder).width()) : content.left();
                canvas.drawText(placeholder, x, content.top(), theme.placeholderColor(), context.textShadow());
            } else {
                int selectionStart = Math.min(cursor(), anchor.index()), selectionEnd = Math.max(cursor(), anchor.index());
                int firstLine = clamp((inner.top() - content.top() + scrollY) / lineHeight, 0, starts.length - 1);
                int lastLine = clamp((inner.bottom() - 1 - content.top() + scrollY) / lineHeight,
                    firstLine, starts.length - 1);
                visibleRows.keySet().removeIf(i -> i < firstLine || i > lastLine);
                for (int line = firstLine; line <= lastLine; line++) {
                    int lineTop = content.top() + line * lineHeight - scrollY;
                    int start = starts[line], end = lineEnd(starts, line);
                    TextEditing.Line row = row(starts, line, measurer, rtl);
                    visibleRows.put(line, row);
                    if (line == cursorLine) cursorRow = row;
                    if (selectionStart != selectionEnd) {
                        int selectedStart = Math.max(selectionStart, start);
                        int selectedEnd = Math.min(selectionEnd, end);
                        if (selectedStart < selectedEnd) {
                            row.paintSelection(canvas, content, inner, scrollX, lineTop, lineTop + lineHeight,
                                selectedStart, selectedEnd, theme.accentColor());
                        }
                    }
                    if (start < end) {
                        canvas.drawText(row.text(), row.left(content, scrollX), lineTop,
                            color, context.textShadow());
                    }
                }
            }
            if (caretBlinkVisible(context)) {
                if (cursorRow == null && !text.isEmpty()) return;
                int offset = cursorRow == null ? 0 : cursorRow.offset(caret);
                int caretX = TextEditing.screenX(content, rtl, offset, scrollX) - (rtl ? 1 : 0);
                int caretTop = content.top() + cursorLine * lineHeight - scrollY;
                fillClipped(canvas, inner, caretX, caretTop, caretX + 1, caretTop + lineHeight, color);
            }
        } finally {
            canvas.popClip();
        }
    }
}
