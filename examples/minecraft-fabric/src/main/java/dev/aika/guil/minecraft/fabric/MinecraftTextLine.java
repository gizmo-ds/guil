package dev.aika.guil.minecraft.fabric;

import com.ibm.icu.text.ArabicShaping;
import com.ibm.icu.text.ArabicShapingException;
import com.ibm.icu.text.Bidi;
import dev.aika.guil.ui.TextAffinity;
import dev.aika.guil.ui.TextCaret;
import dev.aika.guil.ui.TextSelectionRange;
import dev.aika.guil.ui.VisualTextLineLayout;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToDoubleFunction;

/** The same ICU shaping and mirroring as Font.bidirectionalShaping, retaining source offsets. */
final class MinecraftTextLine implements VisualTextLineLayout {
    private record Cell(int start, int end, boolean rtl, float left, float right) {
        TextCaret edge(boolean rightEdge) {
            return rightEdge != rtl ? new TextCaret(end, TextAffinity.UPSTREAM) : new TextCaret(start);
        }
    }

    private final List<Cell> cells = new ArrayList<>();
    private float width;

    static boolean needsShaping(String text, boolean bidi) {
        return bidi || Bidi.requiresBidi(text.toCharArray(), 0, text.length());
    }

    MinecraftTextLine(String text, boolean bidi, ToDoubleFunction<String> advance) {
        String shaped = text;
        Bidi order = null;
        if (needsShaping(text, bidi)) {
            try {
                shaped = new ArabicShaping(ArabicShaping.LETTERS_SHAPE).shape(text);
                order = new Bidi(shaped, Bidi.DIRECTION_DEFAULT_RIGHT_TO_LEFT);
            } catch (ArabicShapingException ignored) {
                // Vanilla draws the original string on failure.
            }
        }
        String drawn = order == null ? text : order.writeReordered(Bidi.DO_MIRRORING);
        int[] source = sourceOffsets(text, shaped);
        for (int x = 0; x < drawn.length();) {
            int next = drawn.offsetByCodePoints(x, 1);
            int logical = order == null ? x : order.getLogicalIndex(x);
            if (logical > 0 && Character.isSurrogatePair(shaped.charAt(logical - 1), shaped.charAt(logical))) {
                logical--;
            }
            boolean rtl = order != null && (order.getLevelAt(logical) & 1) != 0;
            int start = source[logical], end = source[logical + next - x];
            float glyphWidth = (float) advance.applyAsDouble(drawn.substring(x, next));
            // Divide a lam-alef advance across the original logical characters.
            int count = text.codePointCount(start, end);
            int at = rtl ? end : start;
            for (int i = 0; i < count; i++) {
                int to = text.offsetByCodePoints(at, rtl ? -1 : 1);
                cells.add(new Cell(Math.min(at, to), Math.max(at, to), rtl,
                    width + glyphWidth * i / count, width + glyphWidth * (i + 1) / count));
                at = to;
            }
            width += glyphWidth;
            x = next;
        }
    }

    private static int[] sourceOffsets(String text, String shaped) {
        int[] offsets = new int[shaped.length() + 1];
        int original = 0;
        for (int i = 0; i < shaped.length(); i++) {
            offsets[i] = original;
            char glyph = shaped.charAt(i);
            // ICU also normalizes presentation forms. A pre-shaped ligature consumes just one unit.
            char input = text.charAt(original);
            boolean lam = input == '\u0644' || (input >= '\ufedd' && input <= '\ufee0');
            if (glyph >= '\ufef5' && glyph <= '\ufefc' && lam) {
                original++;
            }
            original++;
        }
        offsets[shaped.length()] = original;
        return offsets;
    }

    @Override public float width() { return width; }

    @Override public float caretX(TextCaret caret) {
        float fallback = 0;
        for (Cell cell : cells) {
            if (cell.start == caret.index()) {
                fallback = cell.rtl ? cell.right : cell.left;
                if (caret.affinity() == TextAffinity.DOWNSTREAM) return fallback;
            } else if (cell.end == caret.index()) {
                fallback = cell.rtl ? cell.left : cell.right;
                if (caret.affinity() == TextAffinity.UPSTREAM) return fallback;
            }
        }
        return fallback;
    }

    @Override public TextCaret hitTest(float x) {
        for (Cell cell : cells) {
            if (x < cell.right) return cell.edge(x >= (cell.left + cell.right) / 2);
        }
        return cells.isEmpty() ? new TextCaret(0) : cells.get(cells.size() - 1).edge(true);
    }

    @Override public TextCaret moveLeft(TextCaret caret) {
        float x = caretX(caret);
        for (int i = cells.size() - 1; i >= 0; i--) {
            Cell cell = cells.get(i);
            if (cell.left < x) return cell.edge(false);
        }
        return null;
    }

    @Override public TextCaret moveRight(TextCaret caret) {
        float x = caretX(caret);
        for (Cell cell : cells) if (cell.right > x) return cell.edge(true);
        return null;
    }

    @Override public List<TextSelectionRange> selectionRanges(int start, int end) {
        List<TextSelectionRange> ranges = new ArrayList<>();
        float left = -1, right = 0;
        for (Cell cell : cells) {
            if (cell.start >= start && cell.end <= end) {
                if (left < 0) left = cell.left;
                right = cell.right;
            } else if (left >= 0) {
                ranges.add(new TextSelectionRange(left, right));
                left = -1;
            }
        }
        if (left >= 0) ranges.add(new TextSelectionRange(left, right));
        return ranges;
    }
}
