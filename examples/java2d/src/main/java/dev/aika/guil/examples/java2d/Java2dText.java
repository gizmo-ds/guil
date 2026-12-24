package dev.aika.guil.examples.java2d;

import dev.aika.guil.Direction;
import dev.aika.guil.Size;
import dev.aika.guil.ui.TextAffinity;
import dev.aika.guil.ui.TextCaret;
import dev.aika.guil.ui.TextMeasurer;
import dev.aika.guil.ui.TextSelectionRange;
import dev.aika.guil.ui.TextSpan;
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
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.LongSupplier;

/** The demo's controls all inherit the startup locale's paragraph direction. */
final class Java2dText implements UiHost, TextMeasurer {
    private final Direction direction = ComponentOrientation.getOrientation(Locale.getDefault()).isLeftToRight()
        ? Direction.LTR : Direction.RTL;
    private final Font font = new Font(Font.SANS_SERIF, Font.PLAIN, 14);
    private final FontRenderContext context = new FontRenderContext(null, true, true);
    private final Map<String, String> families = new HashMap<>();
    private final float height = font.getLineMetrics("Ag", context).getHeight();
    private final LongSupplier clock;

    Java2dText() {
        this(System::nanoTime);
    }

    Java2dText(LongSupplier clock) {
        this.clock = clock;
    }

    @Override public long nanoTime() { return clock.getAsLong(); }
    @Override public Direction defaultDirection() { return direction; }
    @Override public TextMeasurer textMeasurer() { return this; }
    @Override public float lineHeight() { return height; }

    @Override
    public Size measure(String text) {
        return new Size(layoutLine(text, direction).width(), height);
    }

    @Override
    public Size measure(TextSpan span) {
        if (span.text().isEmpty()) return new Size(0, height);
        TextLayout layout = layoutSpan(span);
        return new Size(layout.getAdvance(), layout.getAscent() + layout.getDescent() + layout.getLeading());
    }

    TextLayout layoutSpan(TextSpan span) {
        if (span.fontFamily() == null && span.fontWeight() == 400 && !span.italic()
                && !span.underline() && !span.strikethrough()) {
            return layoutLine(span.text(), direction).layout();
        }
        var attributes = new HashMap<TextAttribute, Object>();
        attributes.put(TextAttribute.FAMILY, span.fontFamily() == null ? Font.SANS_SERIF
            : families.computeIfAbsent(span.fontFamily(), Java2dText::family));
        attributes.put(TextAttribute.SIZE, font.getSize2D());
        attributes.put(TextAttribute.RUN_DIRECTION, direction == Direction.RTL);
        attributes.put(TextAttribute.WEIGHT, weight(span.fontWeight()));
        if (span.italic()) attributes.put(TextAttribute.POSTURE, TextAttribute.POSTURE_OBLIQUE);
        if (span.underline()) attributes.put(TextAttribute.UNDERLINE, TextAttribute.UNDERLINE_ON);
        if (span.strikethrough()) attributes.put(TextAttribute.STRIKETHROUGH, TextAttribute.STRIKETHROUGH_ON);
        return new TextLayout(span.text(), attributes, context);
    }

    private static String family(String families) {
        for (String candidate : families.split(",")) {
            String name = candidate.strip().replace("\"", "").replace("'", "");
            switch (name.toLowerCase(Locale.ROOT)) {
                case "sans-serif", "system-ui": return Font.SANS_SERIF;
                case "serif": return Font.SERIF;
                case "monospace": return Font.MONOSPACED;
                default:
                    Font match = new Font(name, Font.PLAIN, 14);
                    if (!match.getFamily().equals(Font.DIALOG)) return match.getFamily();
            }
        }
        return Font.SANS_SERIF;
    }

    private static float weight(int value) {
        if (value < 300) return TextAttribute.WEIGHT_EXTRA_LIGHT;
        if (value < 400) return TextAttribute.WEIGHT_LIGHT;
        if (value < 500) return TextAttribute.WEIGHT_REGULAR;
        if (value < 600) return TextAttribute.WEIGHT_SEMIBOLD;
        if (value < 700) return TextAttribute.WEIGHT_DEMIBOLD;
        if (value < 800) return TextAttribute.WEIGHT_BOLD;
        if (value < 900) return TextAttribute.WEIGHT_EXTRABOLD;
        return TextAttribute.WEIGHT_ULTRABOLD;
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
