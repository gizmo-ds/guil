package dev.aika.guil.ui;

import java.util.List;

/** Optional visual editing geometry. All carets use line-local logical UTF-16 offsets. */
public interface VisualTextLineLayout extends TextLineLayout {
    /** Physical X from the left edge. Use the available side at a line endpoint. */
    float caretX(TextCaret caret);

    /** Nearest caret, preserving the clicked side of a bidirectional boundary. */
    TextCaret hitTest(float x);

    /** Next caret to the physical left, or {@code null} at the left edge. */
    TextCaret moveLeft(TextCaret caret);

    /** Next caret to the physical right, or {@code null} at the right edge. */
    TextCaret moveRight(TextCaret caret);

    /**
     * Stable, non-overlapping visual intervals in physical left-to-right order for
     * logical UTF-16 offsets [start, end). Return an empty list for an empty selection.
     */
    List<TextSelectionRange> selectionRanges(int start, int end);

    @Override
    default float caretX(int index) { return caretX(new TextCaret(index)); }

    @Override
    default int indexAt(float x) { return hitTest(x).index(); }
}
