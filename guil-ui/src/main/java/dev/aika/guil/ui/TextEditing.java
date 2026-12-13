package dev.aika.guil.ui;

/** Shared code-point aware text editing helpers used by text controls. */
final class TextEditing {
    static void paintSurface(PaintContext context, UiStyle style) {
        UiTheme theme = context.theme();
        UiRect visible = context.visibleBounds();
        PaintCanvas canvas = context.canvas();
        canvas.fillRect(visible.left(), visible.top(), visible.right(), visible.bottom(),
            style.backgroundColor() != null ? style.backgroundColor() : theme.controlBackground());
        int borderColor = context.focused() && !context.disabled()
            ? (style.focusOutlineColor() != null ? style.focusOutlineColor() : theme.controlFocusedBorder())
            : (style.borderColor() != null ? style.borderColor() : theme.controlBorder());
        UiNode.drawOutline(canvas, context.bounds(), visible, borderColor);
    }

    private TextEditing() {
    }

    static String limitCodePoints(String value, int limit) {
        return value.codePointCount(0, value.length()) <= limit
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
