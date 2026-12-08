package dev.aika.guil.ui;

import dev.aika.guil.MeasureInput;
import dev.aika.guil.Node;
import dev.aika.guil.Size;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;

/** Retained text leaf supporting plain or {@link RichText} spans and optional width-constrained wrapping. */
public final class TextNode extends UiNode {
    private RichText richText;
    private boolean wrap;
    private TextHorizontalAlign align = TextHorizontalAlign.START;
    private Prepared prepared;

    TextNode(RichText richText, boolean wrap) {
        super(Node.leaf(), List.of(), false);
        this.richText = Objects.requireNonNull(richText, "richText must not be null");
        this.wrap = wrap;
        this.layout.measure(this::measureContent);
    }

    static TextNode plain(String value, boolean wrap) {
        return new TextNode(RichText.plain(Objects.requireNonNull(value, "text must not be null")), wrap);
    }

    static <T> TextNode plain(ReadOnlyState<T> state, Function<T, String> formatter, boolean wrap) {
        Objects.requireNonNull(formatter, "formatter must not be null");
        TextNode node = new TextNode(RichText.EMPTY, wrap);
        node.bind(state, value -> node.text(Objects.requireNonNull(formatter.apply(value), "formatted text must not be null")));
        return node;
    }

    static <T> TextNode rich(ReadOnlyState<T> state, Function<T, RichText> formatter, boolean wrap) {
        Objects.requireNonNull(formatter, "formatter must not be null");
        TextNode node = new TextNode(RichText.EMPTY, wrap);
        node.bind(state, value -> node.richText(Objects.requireNonNull(formatter.apply(value), "formatted richText must not be null")));
        return node;
    }

    public String text() { return richText.plainText(); }
    public RichText richText() { return richText; }
    public boolean wrap() { return wrap; }
    public TextHorizontalAlign align() { return align; }

    public TextNode text(String value) {
        return richText(RichText.plain(Objects.requireNonNull(value, "text must not be null")));
    }

    public TextNode richText(RichText value) {
        Objects.requireNonNull(value, "richText must not be null");
        if (runtime != null) runtime.checkUserMutation();
        if (richText.equals(value)) return this;
        richText = value;
        invalidate();
        return this;
    }

    public TextNode wrap(boolean wrap) {
        if (runtime != null) runtime.checkUserMutation();
        if (this.wrap == wrap) return this;
        this.wrap = wrap;
        invalidate();
        return this;
    }

    public TextNode align(TextHorizontalAlign align) {
        Objects.requireNonNull(align, "align must not be null");
        if (runtime != null) runtime.checkUserMutation();
        this.align = align;
        return this;
    }

    @Override
    public TextNode style(Consumer<UiStyle.Builder> editor) {
        super.style(editor);
        return this;
    }

    @Override
    public TextNode style(UiStyle style) {
        super.style(style);
        return this;
    }

    @Override
    public TextNode visible(boolean visible) {
        super.visible(visible);
        return this;
    }

    @Override
    public TextNode visible(ReadOnlyState<Boolean> state) {
        super.visible(state);
        return this;
    }

    @Override
    void onMount(UiRuntime owner) {
        super.onMount(owner);
        onInvalidateTextMetrics();
    }

    @Override
    void onInvalidateTextMetrics() {
        prepared = null;
        layout.invalidateMeasure();
    }

    private void invalidate() {
        onInvalidateTextMetrics();
        if (runtime != null) runtime.markLayoutDirty();
    }

    private Size measureContent(MeasureInput input) {
        if (runtime == null) throw new IllegalStateException("Text node has not been mounted");
        float maxWidth = wrap ? input.resolvedWidthOr(Float.POSITIVE_INFINITY) : Float.NaN;
        return prepare(runtime.textMeasurer(), maxWidth).size;
    }

    private Prepared prepare(TextMeasurer measurer, float maxWidth) {
        if (prepared != null && Float.floatToIntBits(prepared.maxWidth) == Float.floatToIntBits(maxWidth)) {
            return prepared;
        }
        List<TextSpan> spans = richText.spans();
        if (spans.isEmpty()) {
            Size s = validateSize(measurer.measure(""));
            prepared = new Prepared(maxWidth, List.of(), s, s.height());
            return prepared;
        }
        if (!wrap) {
            if (spans.size() == 1) {
                Size s = validateSize(measurer.measure(spans.get(0)));
                int w = Math.round(s.width());
                prepared = new Prepared(maxWidth, List.of(new Line(spans, new int[]{w}, w)), s, s.height());
                return prepared;
            }
            int[] widths = new int[spans.size()];
            float totalW = 0f;
            float maxH = 0f;
            int lineW = 0;
            for (int i = 0; i < spans.size(); i++) {
                Size s = validateSize(measurer.measure(spans.get(i)));
                totalW += s.width();
                maxH = Math.max(maxH, s.height());
                widths[i] = Math.round(s.width());
                lineW += widths[i];
            }
            prepared = new Prepared(maxWidth, List.of(new Line(spans, widths, lineW)), new Size(totalW, maxH), maxH);
            return prepared;
        }

        List<List<TextSpan>> wrapped = wrapRichSpans(spans, maxWidth, measurer);
        boolean plainSingle = spans.size() == 1 && spans.get(0).isPlain();
        float lineH = measurer.lineHeight();
        List<Line> lines = new ArrayList<>(wrapped.size());
        float maxW = 0f;
        float totalH = 0f;
        for (List<TextSpan> lineSpans : wrapped) {
            int[] widths = new int[lineSpans.size()];
            float lineWf = 0f;
            float lineMeasuredH = 0f;
            int lineWi = 0;
            for (int i = 0; i < lineSpans.size(); i++) {
                Size s = validateSize(measurer.measure(lineSpans.get(i)));
                lineWf += s.width();
                lineMeasuredH = Math.max(lineMeasuredH, s.height());
                widths[i] = Math.round(s.width());
                lineWi += widths[i];
            }
            maxW = Math.max(maxW, lineWf);
            totalH += plainSingle && lineMeasuredH > 0f ? lineMeasuredH : lineH;
            lines.add(new Line(lineSpans, widths, lineWi));
        }
        prepared = new Prepared(maxWidth, lines, new Size(maxW, totalH), lineH);
        return prepared;
    }

    private static Size validateSize(Size measured) {
        Objects.requireNonNull(measured, "TextMeasurer returned null");
        if (!Float.isFinite(measured.width()) || measured.width() < 0f
            || !Float.isFinite(measured.height()) || measured.height() < 0f) {
            throw new IllegalArgumentException("TextMeasurer must return a finite non-negative size");
        }
        return measured;
    }

    @Override
    void paintSelf(PaintContext context) {
        super.paintSelf(context);
        if (context.visibleBounds().isEmpty() || richText.isEmpty()) return;

        UiRect content = contentBounds();
        int startX = content.left();
        int startY = content.top();
        int contentWidth = content.width();
        float maxW = wrap ? (contentWidth > 0 ? contentWidth : Float.POSITIVE_INFINITY) : Float.NaN;
        Prepared p = prepare(runtime.textMeasurer(), maxW);

        int paintedLeft = p.lines.isEmpty() ? startX : Integer.MAX_VALUE;
        int paintedRight = p.lines.isEmpty() ? startX : Integer.MIN_VALUE;
        for (Line line : p.lines) {
            int lineX = startX + alignmentOffset(line.width, contentWidth);
            paintedLeft = Math.min(paintedLeft, lineX);
            paintedRight = Math.max(paintedRight, lineX + line.width);
        }
        float paintedHeight = p.lines.size() <= 1
            ? p.size.height()
            : (p.lines.size() - 1) * Math.round(p.lineHeight) + p.lineHeight;

        UiRect visible = context.visibleBounds();
        boolean needsClip = visible.left() > paintedLeft || visible.top() > startY
            || paintedRight > visible.right()
            || startY + Math.ceil(paintedHeight) > visible.bottom();
        PaintCanvas canvas = context.canvas();
        if (needsClip) canvas.pushClip(visible.left(), visible.top(), visible.right(), visible.bottom());
        try {
            int fallbackColor = context.textColor();
            boolean shadow = context.textShadow();
            if (!wrap && richText.spans().size() == 1 && richText.spans().get(0).isPlain()) {
                int x = startX + alignmentOffset(p.lines.get(0).width, contentWidth);
                canvas.drawText(richText.plainText(), x, startY, fallbackColor, shadow);
                return;
            }
            int y = startY;
            int stepY = Math.round(p.lineHeight);
            for (Line line : p.lines) {
                int x = startX + alignmentOffset(line.width, contentWidth);
                for (int i = 0; i < line.spans.size(); i++) {
                    TextSpan span = line.spans.get(i);
                    if (span.text().isEmpty()) continue;
                    canvas.drawSpan(span, x, y, fallbackColor, shadow);
                    x += line.spanWidths[i];
                }
                y += stepY;
            }
        } finally {
            if (needsClip) canvas.popClip();
        }
    }

    private int alignmentOffset(int lineWidth, int contentWidth) {
        int spare = Math.max(0, contentWidth - lineWidth);
        return switch (align) {
            case START -> 0;
            case CENTER -> spare / 2;
            case END -> spare;
        };
    }

    static int fitPrefix(String text, int start, int limit, float maxWidth, ToDoubleFunction<String> measure) {
        int lowCount = 0;
        int highCount = 1;
        int scannedCount = 0;
        int scannedOffset = start;
        while (true) {
            while (scannedCount < highCount && scannedOffset < limit) {
                scannedOffset += Character.charCount(text.codePointAt(scannedOffset));
                scannedCount++;
            }
            if (measure.applyAsDouble(text.substring(start, scannedOffset)) > maxWidth) {
                int upper = scannedCount - 1;
                while (lowCount < upper) {
                    int mid = (lowCount + upper + 1) >>> 1;
                    if (measure.applyAsDouble(text.substring(start, text.offsetByCodePoints(start, mid))) <= maxWidth) {
                        lowCount = mid;
                    } else {
                        upper = mid - 1;
                    }
                }
                return text.offsetByCodePoints(start, lowCount);
            }
            lowCount = scannedCount;
            if (scannedOffset == limit) return limit;
            highCount = highCount > Integer.MAX_VALUE / 2 ? Integer.MAX_VALUE : highCount * 2;
        }
    }

    private static List<List<TextSpan>> wrapRichSpans(List<TextSpan> spans, float maxWidth, TextMeasurer measurer) {
        if (spans.size() == 1) {
            TextSpan only = spans.get(0);
            List<String> lines = measurer.wrapLines(only, maxWidth);
            List<List<TextSpan>> result = new ArrayList<>(lines.size());
            for (String line : lines) result.add(List.of(only.withText(line)));
            return result;
        }
        List<List<TextSpan>> result = new ArrayList<>();
        List<TextSpan> currentLine = new ArrayList<>();
        float currentWidth = 0f;
        boolean doWrap = Float.isFinite(maxWidth) && maxWidth > 0f;

        for (TextSpan span : spans) {
            String[] parts = span.text().split("\n", -1);
            for (int p = 0; p < parts.length; p++) {
                if (p > 0) {
                    result.add(currentLine);
                    currentLine = new ArrayList<>();
                    currentWidth = 0f;
                }
                String segment = parts[p];
                if (segment.isEmpty()) continue;
                int pos = 0;
                while (pos < segment.length()) {
                    if (!doWrap) {
                        TextSpan remainder = span.withText(segment.substring(pos));
                        currentWidth += measurer.measure(remainder).width();
                        currentLine.add(remainder);
                        break;
                    }
                    float remaining = Math.max(0f, maxWidth - currentWidth);
                    int cut = fitPrefix(segment, pos, segment.length(), remaining,
                        candidate -> measurer.measure(span.withText(candidate)).width());
                    if (cut == segment.length()) {
                        TextSpan tail = span.withText(segment.substring(pos));
                        currentLine.add(tail);
                        currentWidth += measurer.measure(tail).width();
                        break;
                    }
                    if (cut == pos && !currentLine.isEmpty()) {
                        result.add(currentLine);
                        currentLine = new ArrayList<>();
                        currentWidth = 0f;
                        continue;
                    }
                    if (cut == pos) cut += Character.charCount(segment.codePointAt(pos));
                    int nextPos = cut;
                    for (int space = cut; space > pos; ) {
                        int cp = segment.codePointBefore(space);
                        if (Character.isWhitespace(cp)) {
                            cut = space - Character.charCount(cp);
                            nextPos = space;
                            break;
                        }
                        space -= Character.charCount(cp);
                    }
                    currentLine.add(span.withText(segment.substring(pos, cut)));
                    result.add(currentLine);
                    currentLine = new ArrayList<>();
                    currentWidth = 0f;
                    pos = nextPos;
                }
            }
        }
        result.add(currentLine);
        return result;
    }

    private record Line(List<TextSpan> spans, int[] spanWidths, int width) { }
    private record Prepared(float maxWidth, List<Line> lines, Size size, float lineHeight) { }
}
