package dev.aika.guil.ui;

import dev.aika.guil.Direction;

import java.util.List;

/** Shared code-point aware text editing helpers used by text controls. */
final class TextEditing {
    static void highlight(PaintContext context, UiNode owner, String key, UiStyle part, UiRect clip,
                          int left, int top, int right, int bottom, int color) {
        if (part == UiStyle.DEFAULT && !owner.hasPartPainter(context.theme(), key)) {
            UiNode.fillClipped(context.canvas(), clip, left, top, right, bottom, color);
        } else {
            ControlPart.paint(context, owner, key, part, new UiRect(left, top, right, bottom).intersect(clip), color);
        }
    }

    private TextEditing() {
    }

    // TeaVM has no java.text.Bidi. Use one writing direction per hard line,
    // keeping digits and Latin text in logical left-to-right order.
    static boolean writesRtl(String text, int start, int end) {
        for (int i = start; i < end; i = nextBoundary(text, i)) {
            int cp = text.codePointAt(i);
            if (Character.isLetter(cp)) {
                return (cp >= 0x590 && cp <= 0x8ff) || (cp >= 0xfb1d && cp <= 0xfdff)
                    || (cp >= 0xfe70 && cp <= 0xfefc) || (cp >= 0x10800 && cp <= 0x10fff)
                    || (cp >= 0x1e800 && cp <= 0x1eeff);
            }
        }
        return false;
    }

    static UiKey logicalArrow(UiKey key, String text, int start, int end) {
        if (!writesRtl(text, start, end)) return key;
        return key == UiKey.LEFT ? UiKey.RIGHT : UiKey.LEFT;
    }

    // Scroll and vertical navigation use distances from the layout's leading edge.
    static final class Line {
        private final String text;
        private int start;
        private final TextMeasurer measurer;
        private final boolean rtl;
        private final TextLineLayout layout;
        private final UiStyle style;
        private final TextSpan span;
        private final GcssTextPaint.Glyphs glyphs;
        private final float scale;
        private final float naturalWidth;
        private int selectionStart, selectionEnd;
        private List<TextSelectionRange> ranges;

        Line(String text, int start, int end, TextMeasurer measurer, boolean rtl, UiStyle style) {
            this.text = text.substring(start, end);
            this.start = start;
            this.measurer = measurer;
            this.rtl = rtl;
            this.style = style;
            scale = GcssTypography.scale(style, measurer);
            span = GcssTypography.span(style, TextSpan.of(GcssTypography.transform(style, this.text)));
            float spacing = GcssTypography.spacing(style);
            glyphs = spacing == 0 || scale == 0 ? null : new GcssTextPaint.Glyphs(measurer, span, spacing / scale);
            // The host layout API accepts unstyled strings and returns UTF-16 indices into that string.
            // When casing expands a character, keep caret positions in source space via prefix measurement.
            layout = scale > 0 && span.isPlain() && glyphs == null && span.text().length() == this.text.length()
                ? measurer.layoutLine(span.text(), rtl ? Direction.RTL : Direction.LTR) : null;
            naturalWidth = layout != null ? layout.width() : glyphs != null ? glyphs.size().width()
                : GcssTypography.measure(measurer, style, span, scale).width();
        }

        String text() { return text; }
        boolean matches(TextMeasurer measurer, boolean rtl) { return this.measurer == measurer && this.rtl == rtl; }
        boolean visual() { return layout instanceof VisualTextLineLayout; }

        void rebase(int newStart) {
            int delta = newStart - start;
            if (delta == 0) return;
            start = newStart;
            if (ranges != null) {
                selectionStart += delta;
                selectionEnd += delta;
            }
        }

        private List<TextSelectionRange> ranges(int from, int to) {
            if (ranges == null || selectionStart != from || selectionEnd != to) {
                ranges = ((VisualTextLineLayout) layout).selectionRanges(from - start, to - start);
                selectionStart = from;
                selectionEnd = to;
            }
            return ranges;
        }

        void paintSelection(PaintContext context, UiRect content, UiRect clip, int scroll, int top, int bottom,
                            int from, int to) {
            UiNode owner = context.node();
            UiStyle part = owner.partStyle("selection");
            int color = context.theme().accentColor();
            if ((color >>> 24) == 0) {
                int foreground = context.textColor();
                color = (foreground & 0xffffff) | ((foreground >>> 24) / 3 << 24);
            }
            if (visual()) {
                int origin = left(content, scroll);
                for (TextSelectionRange range : ranges(from, to)) {
                    highlight(context, owner, "selection", part, clip, origin + Math.round(range.left() * scale), top,
                        origin + Math.round(range.right() * scale), bottom, color);
                }
            } else {
                int x1 = screenX(content, rtl, offset(from), scroll);
                int x2 = screenX(content, rtl, offset(to), scroll);
                highlight(context, owner, "selection", part, clip, Math.min(x1, x2), top, Math.max(x1, x2), bottom, color);
            }
        }

        int width() { return Math.round(naturalWidth * scale); }

        int alignment(int available) {
            int spare = available - width();
            if (spare <= 0) return 0;
            int left = GcssTypography.align(style, TextHorizontalAlign.START).offset(spare, rtl);
            return rtl ? spare - left : left;
        }

        void paint(PaintContext context, UiRect content, int scroll, int top, int glyphHeight) {
            if (scale == 0 || text.isEmpty()) return;
            int x = left(content, scroll);
            PaintCanvas canvas = context.canvas();
            PaintCanvas backend = scale == 1 ? null : TextScale.requireTransforms(canvas);
            if (backend != null) backend.pushTransform(TextScale.translate(x, scale), TextScale.translate(top, scale), scale, 1);
            try {
                GcssTextPaint.draw(canvas, style, span, x, top, Math.round(naturalWidth), glyphHeight,
                    context.textColor(), context.textShadow(), scale, glyphs);
            } finally {
                if (backend != null) backend.popTransform();
            }
        }

        int left(UiRect content, int scroll) {
            return rtl ? content.right() - width() + scroll : content.left() - scroll;
        }

        private TextCaret local(TextCaret caret) {
            return new TextCaret(caret.index() - start, caret.affinity());
        }

        private TextCaret document(TextCaret caret) {
            int index = Math.max(0, Math.min(text.length(), caret.index()));
            return new TextCaret(start + floorBoundary(text, index), caret.affinity());
        }

        // Both endpoints must belong to this line when collapsing a selection.
        TextCaret moveVisual(UiKey key, TextCaret caret, TextCaret anchor, boolean extend) {
            VisualTextLineLayout visual = (VisualTextLineLayout) layout;
            boolean left = key == UiKey.LEFT;
            if (!extend && caret.index() != anchor.index()) {
                List<TextSelectionRange> selected = ranges(Math.min(caret.index(), anchor.index()),
                    Math.max(caret.index(), anchor.index()));
                float x = visual.caretX(local(caret)), other = visual.caretX(local(anchor));
                if (!selected.isEmpty()) {
                    float edge = left ? selected.get(0).left() : selected.get(selected.size() - 1).right();
                    if (x == edge) return caret;
                    if (other == edge) return anchor;
                    return document(visual.hitTest(edge));
                }
                return (left ? x < other : x > other) ? caret : anchor;
            }
            TextCaret next = left ? visual.moveLeft(local(caret)) : visual.moveRight(local(caret));
            return next == null ? null : document(next);
        }

        TextCaret hitTest(double distance) {
            if (layout instanceof VisualTextLineLayout visual) {
                return document(visual.hitTest((float) ((rtl ? width() - distance : distance) / scale)));
            }
            return new TextCaret(indexAt(distance));
        }

        int offset(TextCaret caret) {
            if (layout instanceof VisualTextLineLayout visual) {
                int x = Math.round(visual.caretX(local(caret)) * scale);
                return rtl ? width() - x : x;
            }
            return offset(caret.index());
        }

        int offset(int index) {
            if (layout != null) {
                int x = Math.round(layout.caretX(index - start) * scale);
                return rtl ? width() - x : x;
            }
            int prefix = Math.round(prefixWidth(index - start));
            return rtl && !writesRtl(text, 0, text.length()) ? width() - prefix : prefix;
        }

        private float prefixWidth(int end) {
            if (end == 0) return 0;
            if (end == text.length()) return naturalWidth * scale;
            String prefix = span.text().length() == text.length() ? span.text().substring(0, end)
                : GcssTypography.transform(style, text.substring(0, end));
            if (span.isPlain() && glyphs == null) return measurer.measure(prefix).width() * scale;
            return GcssTypography.measure(measurer, style, span.withText(prefix), scale).width() * scale;
        }

        int indexAt(double distance) {
            if (layout != null) {
                int index = layout.indexAt((float) ((rtl ? width() - distance : distance) / scale));
                return start + floorBoundary(text, Math.max(0, Math.min(text.length(), index)));
            }
            if (rtl && !writesRtl(text, 0, text.length())) distance = width() - distance;
            int best = 0;
            double nearest = Math.abs(distance);
            for (int index = 0; index < text.length();) {
                index = nextBoundary(text, index);
                double prefix = prefixWidth(index);
                double delta = Math.abs(distance - prefix);
                if (delta <= nearest) {
                    nearest = delta;
                    best = index;
                } else if (prefix > distance) break;
            }
            return start + best;
        }
    }

    static int screenX(UiRect content, boolean rtl, int offset, int scroll) {
        return rtl ? content.right() - offset + scroll : content.left() + offset - scroll;
    }

    static String limitCodePoints(String value, int limit) {
        return value.length() <= limit || value.codePointCount(0, value.length()) <= limit
            ? value : value.substring(0, value.offsetByCodePoints(0, limit));
    }

    static int floorBoundary(String value, int index) {
        return index > 0 && index < value.length()
            && Character.isSurrogatePair(value.charAt(index - 1), value.charAt(index))
            ? index - 1 : index;
    }

    static int previousBoundary(String value, int index) {
        return index <= 0 ? 0 : index - Character.charCount(value.codePointBefore(index));
    }

    static int nextBoundary(String value, int index) {
        return index >= value.length() ? value.length()
            : index + Character.charCount(value.codePointAt(index));
    }

    static int wordBoundary(String value, int from, int direction) {
        int index = from;
        if (direction < 0) {
            while (index > 0 && Character.isWhitespace(value.codePointBefore(index))) {
                index = previousBoundary(value, index);
            }
            while (index > 0 && !Character.isWhitespace(value.codePointBefore(index))) {
                index = previousBoundary(value, index);
            }
        } else {
            while (index < value.length() && !Character.isWhitespace(value.codePointAt(index))) {
                index = nextBoundary(value, index);
            }
            while (index < value.length() && Character.isWhitespace(value.codePointAt(index))) {
                index = nextBoundary(value, index);
            }
        }
        return index;
    }

    static boolean isSurrogateCodePoint(int codePoint) {
        return codePoint >= Character.MIN_SURROGATE && codePoint <= Character.MAX_SURROGATE;
    }

    static boolean isPrintableCodePoint(int codePoint) {
        return !Character.isISOControl(codePoint) && !isSurrogateCodePoint(codePoint);
    }

    /** Drops line breaks and other controls, matching single-line paste semantics. */
    static String filterSingleLine(String value) {
        StringBuilder clean = new StringBuilder(value.length());
        for (int i = 0; i < value.length();) {
            int codePoint = value.codePointAt(i);
            i += Character.charCount(codePoint);
            if (isPrintableCodePoint(codePoint)) clean.appendCodePoint(codePoint);
        }
        return clean.toString();
    }

    /** Converts CRLF and lone CR to LF while leaving every other code point untouched. */
    static String normalizeLineEndings(String value) {
        if (value.indexOf('\r') < 0) return value;
        StringBuilder normalized = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch != '\r') {
                normalized.append(ch);
            } else {
                normalized.append('\n');
                if (i + 1 < value.length() && value.charAt(i + 1) == '\n') i++;
            }
        }
        return normalized.toString();
    }

    /** Normalizes line endings and drops non-printable controls for multiline paste. */
    static String normalizeMultiline(String value) {
        StringBuilder normalized = new StringBuilder(value.length());
        for (int i = 0; i < value.length();) {
            int codePoint = value.codePointAt(i);
            i += Character.charCount(codePoint);
            if (codePoint == '\r') {
                normalized.append('\n');
                if (i < value.length() && value.charAt(i) == '\n') i++;
            } else if (codePoint == '\n') {
                normalized.append('\n');
            } else if (isPrintableCodePoint(codePoint)) {
                normalized.appendCodePoint(codePoint);
            }
        }
        return normalized.toString();
    }
}
