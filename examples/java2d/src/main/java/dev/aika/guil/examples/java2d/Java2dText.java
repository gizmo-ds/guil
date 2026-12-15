package dev.aika.guil.examples.java2d;

import dev.aika.guil.Direction;
import dev.aika.guil.Size;
import dev.aika.guil.ui.TextAffinity;
import dev.aika.guil.ui.TextCaret;
import dev.aika.guil.ui.TextMeasurer;
import dev.aika.guil.ui.TextSelectionRange;
import dev.aika.guil.ui.UiHost;
import dev.aika.guil.ui.VisualTextLineLayout;

import java.awt.ComponentOrientation;
import java.awt.Font;
import java.awt.font.FontRenderContext;
import java.awt.font.TextAttribute;
import java.awt.font.TextHitInfo;
import java.awt.font.TextLayout;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The demo's controls all inherit the startup locale's paragraph direction. */
final class Java2dText implements UiHost, TextMeasurer {
    private final Direction direction = ComponentOrientation.getOrientation(Locale.getDefault()).isLeftToRight()
        ? Direction.LTR : Direction.RTL;
    private final Font font = new Font(Font.SANS_SERIF, Font.PLAIN, 14);
    private final FontRenderContext context = new FontRenderContext(null, true, true);
    private final float height = font.getLineMetrics("Ag", context).getHeight();

    @Override public Direction defaultDirection() { return direction; }
    @Override public TextMeasurer textMeasurer() { return this; }
    @Override public float lineHeight() { return height; }

    @Override
    public Size measure(String text) {
        return new Size(layoutLine(text, direction).width(), height);
    }

    @Override
    public Line layoutLine(String text, Direction direction) {
        return new Line(text, text.isEmpty() ? null : new TextLayout(text,
            Map.of(TextAttribute.FONT, font, TextAttribute.RUN_DIRECTION, direction == Direction.RTL), context));
    }

    record Line(String text, TextLayout layout) implements VisualTextLineLayout {
        @Override public float width() { return layout == null ? 0 : layout.getAdvance(); }

        private TextHitInfo hit(TextCaret caret) {
            int i = caret.index();
            return i == text.length() || (i > 0 && caret.affinity() == TextAffinity.UPSTREAM)
                ? TextHitInfo.beforeOffset(i) : TextHitInfo.afterOffset(i);
        }

        private TextCaret caret(TextHitInfo hit) {
            if (hit == null) return null;
            // AWT may use a virtual character outside the paragraph at a visual edge.
            if (hit.getCharIndex() < 0 || hit.getCharIndex() >= text.length()) {
                hit = layout.getVisualOtherHit(hit);
            }
            return new TextCaret(hit.getInsertionIndex(),
                hit.isLeadingEdge() ? TextAffinity.DOWNSTREAM : TextAffinity.UPSTREAM);
        }

        @Override public float caretX(TextCaret caret) {
            return layout == null ? 0 : layout.getCaretInfo(hit(caret))[0];
        }

        @Override public TextCaret hitTest(float x) {
            if (layout == null) return new TextCaret(0);
            if (x <= 0 || x >= width()) {
                return caret((x <= 0) == layout.isLeftToRight()
                    ? TextHitInfo.trailing(-1) : TextHitInfo.leading(text.length()));
            }
            return caret(layout.hitTestChar(x, 0));
        }

        @Override public TextCaret moveLeft(TextCaret caret) {
            return layout == null ? null : caret(layout.getNextLeftHit(hit(caret)));
        }

        @Override public TextCaret moveRight(TextCaret caret) {
            return layout == null ? null : caret(layout.getNextRightHit(hit(caret)));
        }

        @Override public List<TextSelectionRange> selectionRanges(int start, int end) {
            var spans = new ArrayList<TextSelectionRange>();
            for (int i = start; i < end;) {
                float a = caretX(i);
                i += Character.charCount(text.codePointAt(i));
                float b = caretX(new TextCaret(i, TextAffinity.UPSTREAM));
                if (a != b) spans.add(new TextSelectionRange(Math.min(a, b), Math.max(a, b)));
            }
            spans.sort(Comparator.comparingDouble(TextSelectionRange::left));
            var ranges = new ArrayList<TextSelectionRange>();
            for (var span : spans) {
                int last = ranges.size() - 1;
                if (last < 0 || ranges.get(last).right() < span.left()) ranges.add(span);
                else {
                    var prev = ranges.get(last);
                    ranges.set(last, new TextSelectionRange(prev.left(), Math.max(prev.right(), span.right())));
                }
            }
            return List.copyOf(ranges);
        }
    }
}
