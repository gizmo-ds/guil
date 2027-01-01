package dev.aika.guil.ui;

import dev.aika.guil.MeasureInput;
import dev.aika.guil.Node;
import dev.aika.guil.Size;

import java.util.Objects;

/** A focusable single-line text input control supporting cursor movement, editing, and submission. */
public final class TextField extends TextEditor<TextField> {
    @Override
    TextField self() { return this; }

    @Override String defaultStyleType() { return "input"; }

    private int scrollOffset;
    private TextEditing.Line cachedLine;
    private Slot prefix, suffix, clear;
    private UiRect viewport;
    private boolean clearable, clearPressed;

    TextField() { this(Node.leaf()); }

    TextField(Node layout) {
        super(layout);
        registerParts("prefix", "suffix", "clear");
    }

    public TextField prefix(String value) { return prefix(RichText.plain(value)); }
    public TextField suffix(String value) { return suffix(RichText.plain(value)); }

    /** A fixed, non-editable label at the inline start. Empty text removes the label. */
    public TextField prefix(TextContent value) { return decoration("prefix", value); }

    /** A fixed, non-editable label at the inline end, after the optional clear button. */
    public TextField suffix(TextContent value) { return decoration("suffix", value); }

    private TextField decoration(String name, TextContent value) {
        checkMutation();
        Objects.requireNonNull(value, name);
        Slot slot = slot(name);
        if (value instanceof RichText rich && rich.isEmpty()) value = null;
        if (slot.value != value) {
            slot.value = value;
            slot.label = null;
            decorationsChanged();
        }
        return this;
    }

    /** Show an undoable clear action for nonempty, editable text. Reserve its space while hidden. */
    public TextField clearable(boolean value) {
        checkMutation();
        if (clearable != value) {
            clearable = value;
            if (clear == null) clear = new Slot("clear");
            clearPressed = false;
            decorationsChanged();
        }
        return this;
    }

    private Slot slot(String name) {
        if (name.equals("prefix")) {
            if (prefix == null) prefix = new Slot(name);
            return prefix;
        }
        if (suffix == null) suffix = new Slot(name);
        return suffix;
    }

    private void decorationsChanged() {
        layout.invalidateMeasure();
        markDirty();
    }

    @Override void partPainterChanged(String name) {
        if (name.equals("prefix") || name.equals("suffix")) {
            slot(name);
            decorationsChanged();
        }
    }

    @Override void onComputedStyleChanged() {
        if (runtime == null) return;
        // Only fields with styled icon slots need to track theme painter changes.
        boolean start = partStyle("prefix") != UiStyle.DEFAULT;
        boolean end = partStyle("suffix") != UiStyle.DEFAULT;
        if (start) slot("prefix");
        if (end) slot("suffix");
        if (start || end) runtime.trackThemeLayout(this);
    }

    @Override void applyMetrics(UiMetrics metrics) {
        UiTheme theme = runtime.themeFor(this);
        if (prefix != null) prefix.updatePainter(theme);
        if (suffix != null) suffix.updatePainter(theme);
    }

    private boolean canClear() { return clearable && !disabled && !readOnly() && !text.isEmpty(); }

    private final class Slot {
        final StylePart part;
        final CustomPainter glyph = CustomPainter.clipped(this::paintGlyph);
        TextContent value;
        Label label;
        boolean themed;
        UiRect box = UiRect.EMPTY;

        Slot(String name) {
            part = partHandle(name).hitTest(this::contains);
        }

        void updatePainter(UiTheme theme) {
            boolean next = theme.partPainter(styleType(), part.name()) != null;
            if (themed != next) {
                themed = next;
                decorationsChanged();
            }
        }

        boolean contains(double x, double y) {
            return (this != clear || canClear()) && box.contains(x, y);
        }

        UiStyle textStyle() { return part.style() == UiStyle.DEFAULT ? style : part.style(); }

        int size(boolean horizontal, float basis) {
            int step = lineHeight(runtime.textMeasurer());
            int natural = step;
            if (value != null) {
                if (label == null) {
                    UiStyle style = textStyle();
                    label = new Label(value, style, GcssTypography.scale(style, runtime.textMeasurer()));
                }
                natural = Math.round(horizontal ? label.measuredWidth : label.measuredHeight);
            }
            return ControlPart.resolveSize(part.style(), horizontal, basis, natural);
        }

        void place(UiRect area, int offset, int width) {
            int left = isRtl() ? area.right() - offset - width : area.left() + offset;
            int height = Math.min(area.height(), size(false, area.height()));
            int top = area.top() + (area.height() - height) / 2;
            box = new UiRect(left, top, left + width, top + height);
        }

        void paint(PaintContext context) {
            if (!box.isEmpty()) ControlPart.paint(context, TextField.this, part.key, part.style(), box, 0, 0, null, glyph);
        }

        void paintGlyph(PaintContext context) {
            if (this == clear) {
                double x = box.left() + box.width() * .5, y = box.top() + box.height() * .5;
                double r = Math.min(box.width(), box.height()) * .25;
                context.canvas().strokePolyline(new double[]{x - r, y - r, x + r, y + r}, 2, 1, context.textColor());
                context.canvas().strokePolyline(new double[]{x - r, y + r, x + r, y - r}, 2, 1, context.textColor());
            } else if (label != null) {
                int y = box.top() + Math.max(0, (box.height() - Math.round(label.measuredHeight)) / 2);
                label.paint(context, textStyle(), box, y, context.textColor());
            }
        }
    }

    private int slotWidth(Slot slot, float basis) {
        if (slot == null) return 0;
        if (slot == clear ? !clearable : slot.value == null && !slot.themed && localPartPainter(slot.part.name()) == null) return 0;
        return slot.size(true, basis);
    }

    @Override Size measureContent(MeasureInput input) {
        Size body = super.measureContent(input);
        if (prefix == null && suffix == null && !clearable) return body;
        float width = body.width(), height = body.height();
        for (Slot slot : new Slot[]{prefix, suffix, clear}) {
            int w = slotWidth(slot, Float.NaN);
            if (w == 0) continue;
            width += w;
            height = Math.max(height, slot.size(false, Float.NaN));
        }
        return new Size(width, height);
    }

    @Override void onAfterLayout() {
        if (prefix == null && suffix == null && clear == null) return;
        UiRect area = contentBounds();
        int width = area.width();
        int start = slotWidth(prefix, width), end = slotWidth(suffix, width);
        // Keep a caret pixel and the clear action before shrinking the two labels proportionally.
        int available = Math.max(0, width - 1);
        int button = Math.min(available, slotWidth(clear, width));
        available -= button;
        if ((long) start + end > available) {
            start = (int) ((long) available * start / ((long) start + end));
            end = available - start;
        }
        if (prefix != null) prefix.place(area, 0, start);
        if (suffix != null) suffix.place(area, width - end, end);
        if (clear != null) clear.place(area, width - end - button, button);
        int left = isRtl() ? end + button : start;
        int right = isRtl() ? start : end + button;
        viewport = new UiRect(area.left() + left, area.top(), area.right() - right, area.bottom());
    }

    private UiRect editingBounds() { return viewport != null ? viewport : contentBounds(); }

    @Override int textWidth(TextMeasurer measurer) { return line(measurer).width(); }

    @Override String sanitizeText(String value) { return TextEditing.filterSingleLine(value); }
    @Override String sanitizePaste(String value) { return TextEditing.filterSingleLine(value); }

    private boolean hitsClear(double x, double y) {
        return clear != null && clear.contains(x, y) && clear.part.acceptsPointer();
    }

    @Override CursorShape defaultCursor(double x, double y) {
        Slot slot = hitsClear(x, y) ? clear
            : prefix != null && prefix.contains(x, y) && prefix.part.acceptsPointer() ? prefix
            : suffix != null && suffix.contains(x, y) && suffix.part.acceptsPointer() ? suffix : null;
        if (slot == null) return CursorShape.TEXT;
        CursorShape cursor = slot.part.style().property("cursor", CursorShape.class);
        return cursor != null ? cursor : slot == clear ? CursorShape.POINTER : CursorShape.TEXT;
    }

    @Override public TextField readOnly(boolean value) {
        super.readOnly(value);
        if (clearable && runtime != null) runtime.invalidateHover();
        return this;
    }

    @Override
    boolean onMouseDown(double x, double y, int button) {
        if (button != 0 || disabled) return false;
        clearPressed = hitsClear(x, y);
        if (!clearPressed) moveCursor(cursorAt(x), false);
        return true;
    }

    @Override
    boolean onMouseDrag(double x, double y, int button, double deltaX, double deltaY) {
        if (button != 0 || disabled) return false;
        if (!clearPressed) moveCursor(cursorAt(x), true);
        return true;
    }

    @Override boolean onMouseUp(double x, double y, int button, boolean inside) {
        if (button != 0 || !clearPressed) return false;
        clearPressed = false;
        if (inside && hitsClear(x, y)) replaceFromUser("");
        return true;
    }

    @Override void onMouseCancel(int button) { clearPressed = false; }

    private TextCaret cursorAt(double x) {
        UiRect content = editingBounds();
        TextMeasurer measurer = runtime.textMeasurer();
        TextEditing.Line row = line(measurer);
        updateScrollOffset(row, content.width(), row.offset(caret));
        double localX = (isRtl() ? content.right() - x : x - content.left()) + scrollOffset;
        return row.hitTest(localX - row.alignment(content.width()));
    }

    @Override
    boolean handleEditorKey(UiKey key, boolean shift, boolean command) {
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
            cachedLine = new TextEditing.Line(text, 0, text.length(), measurer, rtl, style);
        }
        return cachedLine;
    }

    @Override
    void onInvalidateTextMetrics() {
        super.onInvalidateTextMetrics();
        cachedLine = null;
        if (prefix != null) prefix.label = null;
        if (suffix != null) suffix.label = null;
    }

    private void updateScrollOffset(TextEditing.Line row, int contentWidth, int caretX) {
        if (text.isEmpty()) { scrollOffset = 0; return; }
        int textWidth = row.width();
        int visibleCaretWidth = Math.max(0, contentWidth - 1);
        if (caretX < scrollOffset) scrollOffset = caretX;
        else if (caretX > scrollOffset + visibleCaretWidth) scrollOffset = caretX - visibleCaretWidth;
        scrollOffset = Math.max(0, Math.min(scrollOffset, Math.max(0, textWidth - visibleCaretWidth)));
    }

    @Override CustomPainter editorPainter(UiTheme theme) { return theme.textFieldPainter(); }

    @Override
    void paintContent(PaintContext context) {
        if (prefix != null) prefix.paint(context);
        if (suffix != null) suffix.paint(context);
        if (canClear()) clear.paint(context);
        UiRect content = editingBounds();
        UiRect inner = content.intersect(context.visibleBounds());
        if (inner.isEmpty()) return;

        PaintCanvas canvas = context.canvas();
        TextMeasurer measurer = runtime.textMeasurer();
        int textY = content.top() + Math.max(0, (content.height() - lineHeight(measurer)) / 2);
        TextEditing.Line row = line(measurer);
        int caretOffset = row.offset(caret);
        updateScrollOffset(row, content.width(), caretOffset);
        syncFocusBlink(context);
        int scroll = scrollOffset - row.alignment(content.width());

        canvas.pushClip(inner.left(), inner.top(), inner.right(), inner.bottom());
        try {
            if (text.isEmpty()) {
                paintPlaceholder(context, content, textY);
            } else {
                if (cursor() != anchor.index()) {
                    row.paintSelection(context, content, inner, scroll, inner.top(), inner.bottom(),
                        Math.min(cursor(), anchor.index()), Math.max(cursor(), anchor.index()));
                }
                paintLine(context, row, content, scroll, textY);
            }
            paintCaret(context, content, inner, caretOffset, scroll, inner.top(), inner.bottom());
        } finally {
            canvas.popClip();
        }
    }
}
