package dev.aika.guil.ui;

import dev.aika.guil.Layout;
import dev.aika.guil.Node;

/** A focusable single-line text input control supporting cursor movement, editing, and submission. */
public final class TextField extends TextEditor<TextField> {
    @Override
    TextField self() { return this; }

    private int scrollOffset;
    private TextEditing.Line cachedLine;

    TextField() {
        super(Node.leaf().minWidth(80).height(20).padding(4, 6));
    }

    @Override String sanitizeText(String value) { return TextEditing.filterSingleLine(value); }
    @Override String sanitizePaste(String value) { return TextEditing.filterSingleLine(value); }

    @Override
    void commitEdit(int start, int end, String replacement, TextAffinity affinity) {
        String next = text.substring(0, start) + replacement + text.substring(end);
        text = next;
        finishCommit(next, start + replacement.length(), affinity);
    }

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
        if (command && (key == UiKey.LEFT || key == UiKey.RIGHT)) {
            moveCursor(TextEditing.wordBoundary(text, cursor(), key == UiKey.LEFT ? -1 : 1), shift);
            return true;
        }
        if (handleCommonEditKey(key, command)) return true;
        if (key == UiKey.LEFT) {
            moveCursor(!shift && cursor() != anchor.index()
                ? Math.min(cursor(), anchor.index()) : TextEditing.previousBoundary(text, cursor()), shift);
            return true;
        }
        if (key == UiKey.RIGHT) {
            moveCursor(!shift && cursor() != anchor.index()
                ? Math.max(cursor(), anchor.index()) : TextEditing.nextBoundary(text, cursor()), shift);
            return true;
        }
        if (key == UiKey.HOME) { moveCursor(0, shift); return true; }
        if (key == UiKey.END) { moveCursor(text.length(), shift); return true; }
        if (key == UiKey.ENTER) { if (onSubmit != null) onSubmit.accept(text); return true; }
        return false;
    }

    private TextEditing.Line line(TextMeasurer measurer) {
        boolean rtl = isRtl();
        if (cachedLine == null || cachedLine.text() != text || !cachedLine.matches(measurer, rtl)) {
            cachedLine = new TextEditing.Line(text, 0, text.length(), measurer, rtl);
        }
        return cachedLine;
    }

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

    @Override
    void paintSelf(PaintContext context) {
        UiRect visible = context.visibleBounds();
        if (visible.isEmpty()) return;
        UiTheme theme = context.theme();
        if (!paintEditorSurface(context, theme.textFieldPainter(), theme.textFieldSurfacePainter())) return;

        Layout l = layout.layout();
        UiRect content = contentBounds();
        UiRect inner = content.intersect(visible);
        if (inner.isEmpty()) return;

        PaintCanvas canvas = context.canvas();
        TextMeasurer measurer = runtime.textMeasurer();
        int padTop = Math.round(l.border().top() + l.padding().top());
        int textY = bounds.top() + Math.max(padTop, (bounds.height() - Math.round(measurer.lineHeight())) / 2);
        TextEditing.Line row = line(measurer);
        int caretOffset = row.offset(caret);
        updateScrollOffset(row, content.width(), caretOffset);
        syncFocusBlink(context);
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
            if (caretBlinkVisible(context)) {
                int caretX = TextEditing.screenX(content, isRtl(), caretOffset, scrollOffset) - (isRtl() ? 1 : 0);
                canvas.fillRect(caretX, inner.top(), caretX + 1, inner.bottom(), color);
            }
        } finally {
            canvas.popClip();
        }
    }
}
