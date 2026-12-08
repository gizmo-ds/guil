package dev.aika.guil.ui;

import dev.aika.guil.Layout;
import dev.aika.guil.MeasureInput;
import dev.aika.guil.Node;
import dev.aika.guil.Size;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

/** Retained text leaf supporting plain or {@link RichText} spans and optional width-constrained wrapping. */
public final class TextNode extends UiNode {
    private RichText richText;
    private boolean wrap;
    private TextHorizontalAlign align = TextHorizontalAlign.START;
    private List<List<TextSpan>> cachedLines;
    private float cachedWidth;
    private long contentRevision;
    private long cachedRevision = -1;
    private long paintMeasureRevision = -1;
    private float paintMeasureConstraint;
    private float paintedHeight;
    private Size cachedMeasuredSize;
    private float cachedLineHeight = Float.NaN;
    private List<List<Integer>> cachedLineWidths;
    private List<Integer> cachedLineWidthsTotal;

    TextNode(RichText richText, boolean wrap) {
        super(Node.leaf(), List.of(), false);
        this.richText = Objects.requireNonNull(richText, "richText must not be null");
        this.wrap = wrap;
        this.layout.measure(this::measureContent);
    }

    static TextNode plain(String value, boolean wrap) {
        return new TextNode(RichText.plain(Objects.requireNonNull(value, "text must not be null")), wrap);
    }

    static <T> TextNode plain(State<T> state, Function<T, String> formatter, boolean wrap) {
        Objects.requireNonNull(formatter, "formatter must not be null");
        TextNode node = new TextNode(RichText.EMPTY, wrap);
        node.bind(state, value -> node.text(Objects.requireNonNull(formatter.apply(value), "formatted text must not be null")));
        return node;
    }

    static <T> TextNode rich(State<T> state, Function<T, RichText> formatter, boolean wrap) {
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
        contentRevision++;
        cachedLines = null;
        paintMeasureRevision = -1;
        cachedLineHeight = Float.NaN;
        cachedMeasuredSize = null;
        layout.invalidateMeasure();
        if (runtime != null) runtime.markLayoutDirty();
        return this;
    }

    public TextNode wrap(boolean wrap) {
        if (runtime != null) runtime.checkUserMutation();
        if (this.wrap == wrap) return this;
        this.wrap = wrap;
        contentRevision++;
        cachedLines = null;
        paintMeasureRevision = -1;
        cachedLineHeight = Float.NaN;
        cachedMeasuredSize = null;
        layout.invalidateMeasure();
        if (runtime != null) runtime.markLayoutDirty();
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
    public TextNode visible(State<Boolean> state) {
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
        cachedLines = null;
        paintMeasureRevision = -1;
        cachedLineHeight = Float.NaN;
        cachedMeasuredSize = null;
        layout.invalidateMeasure();
    }

    private Size measureContent(MeasureInput input) {
        if (runtime == null) throw new IllegalStateException("Text node has not been mounted");
        TextMeasurer measurer = runtime.textMeasurer();
        String plain = richText.plainText();
        TextSpan measurementSpan = richText.spans().size() == 1 ? richText.spans().get(0) : TextSpan.of(plain);
        boolean styled = richText.spans().stream().anyMatch(span -> !isPlainStyle(span));
        Size measured;
        if (wrap) {
            float maxWidth = input.resolvedWidthOr(Float.POSITIVE_INFINITY);
            if (styled) {
                List<List<TextSpan>> lines = wrapRichSpans(richText.spans(), maxWidth, measurer);
                float width = 0f;
                float height = 0f;
                for (List<TextSpan> line : lines) {
                    float lineWidth = 0f;
                    for (TextSpan span : line) lineWidth += measurer.measure(span).width();
                    width = Math.max(width, lineWidth);
                    height += measurer.lineHeight();
                }
                measured = new Size(width, height);
            } else measured = measurer.measure(plain, maxWidth);
        } else {
            if (richText.spans().size() <= 1) measured = measurer.measure(measurementSpan);
            else {
                float width = 0f;
                float height = 0f;
                for (TextSpan span : richText.spans()) {
                    Size spanSize = measurer.measure(span);
                    width += spanSize.width();
                    height = Math.max(height, spanSize.height());
                }
                measured = new Size(width, height);
            }
        }
        Objects.requireNonNull(measured, "TextMeasurer returned null");
        if (!Float.isFinite(measured.width()) || measured.width() < 0
            || !Float.isFinite(measured.height()) || measured.height() < 0) {
            throw new IllegalArgumentException("TextMeasurer must return a finite non-negative size");
        }
        cachedMeasuredSize = measured;
        return measured;
    }

    @Override
    void paintSelf(PaintContext context) {
        super.paintSelf(context);
        if (context.visibleBounds().isEmpty() || richText.isEmpty()) return;
        PaintCanvas canvas = context.canvas();
        UiRect visible = context.visibleBounds();
        Layout l = layout.layout();
        int startX = bounds.left() + Math.round(l.border().left() + l.padding().left());
        int startY = bounds.top() + Math.round(l.border().top() + l.padding().top());
        int contentWidth = Math.max(0, bounds.width()
            - Math.round(l.border().left() + l.border().right() + l.padding().left() + l.padding().right()));
        TextMeasurer measurer = runtime.textMeasurer();
        int fallbackColor = context.textColor();

        float maxW = contentWidth > 0 ? contentWidth : Float.POSITIVE_INFINITY;
        List<List<TextSpan>> wrappedLines = null;
        if (wrap) {
            if (cachedLines != null && cachedRevision == contentRevision && cachedWidth == maxW) {
                wrappedLines = cachedLines;
            } else {
                wrappedLines = wrapRichSpans(richText.spans(), maxW, measurer);
                cachedLines = wrappedLines;
                cachedWidth = maxW;
                cachedRevision = contentRevision;
            }
        }
        if (paintMeasureRevision != contentRevision || paintMeasureConstraint != (wrap ? maxW : -1f)) {
            cachedLineWidths = new ArrayList<>();
            cachedLineWidthsTotal = new ArrayList<>();
            if (!wrap && richText.spans().size() == 1 && cachedMeasuredSize != null) {
                paintedHeight = cachedMeasuredSize.height();
                cachedLineWidths.add(List.of(Math.round(cachedMeasuredSize.width())));
                cachedLineWidthsTotal.add(Math.round(cachedMeasuredSize.width()));
            } else {
                List<List<TextSpan>> lines = wrap ? wrappedLines : List.of(richText.spans());
                for (List<TextSpan> line : lines) {
                    int lineWidth = 0;
                    List<Integer> widths = new ArrayList<>(line.size());
                    for (TextSpan span : line) {
                        int spanWidth = Math.round(measurer.measure(span).width());
                        widths.add(spanWidth);
                        lineWidth += spanWidth;
                    }
                    cachedLineWidths.add(widths);
                    cachedLineWidthsTotal.add(lineWidth);
                }
                float lineHeight = lineHeight(measurer);
                int lineCount = wrap ? wrappedLines.size() : Math.max(1, richText.plainText().split("\n", -1).length);
                paintedHeight = (lineCount - 1) * Math.round(lineHeight) + lineHeight;
            }
            paintMeasureRevision = contentRevision;
            paintMeasureConstraint = wrap ? maxW : -1f;
        }
        int paintedLeft = Integer.MAX_VALUE;
        int paintedRight = Integer.MIN_VALUE;
        for (int i = 0; i < cachedLineWidthsTotal.size(); i++) {
            int lineWidth = cachedLineWidthsTotal.get(i);
            int lineX = startX + alignmentOffset(lineWidth, contentWidth);
            paintedLeft = Math.min(paintedLeft, lineX);
            paintedRight = Math.max(paintedRight, lineX + lineWidth);
        }
        if (cachedLineWidthsTotal.isEmpty()) {
            paintedLeft = startX;
            paintedRight = startX;
        }
        boolean needsClip = visible.left() > paintedLeft || visible.top() > startY
            || paintedRight > visible.right()
            || startY + Math.ceil(paintedHeight) > visible.bottom();
        if (needsClip) canvas.pushClip(visible.left(), visible.top(), visible.right(), visible.bottom());
        try {
            if (!wrap && richText.spans().size() == 1 && richText.spans().get(0).color() == null
                && !richText.spans().get(0).bold() && !richText.spans().get(0).italic()
                && !richText.spans().get(0).underline() && !richText.spans().get(0).strikethrough()) {
                int lineWidth = cachedLineWidthsTotal.get(0);
                canvas.drawText(richText.plainText(), startX + alignmentOffset(lineWidth, contentWidth), startY,
                    fallbackColor, context.textShadow());
                return;
            }
            if (!wrap) {
                int lineWidth = cachedLineWidthsTotal.get(0);
                drawRichLine(canvas, richText.spans(), cachedLineWidths.get(0),
                    startX, startY, fallbackColor, context.textShadow(), alignmentOffset(lineWidth, contentWidth));
                return;
            }
            float lineH = lineHeight(measurer);
            int y = startY;
            for (int lineIndex = 0; lineIndex < wrappedLines.size(); lineIndex++) {
                int lineWidth = cachedLineWidthsTotal.get(lineIndex);
                drawRichLine(canvas, wrappedLines.get(lineIndex), cachedLineWidths.get(lineIndex), startX, y,
                    fallbackColor, context.textShadow(), alignmentOffset(lineWidth, contentWidth));
                y += Math.round(lineH);
            }
        } finally {
            if (needsClip) canvas.popClip();
        }
    }

    private static void drawRichLine(
        PaintCanvas canvas,
        List<TextSpan> spans,
        List<Integer> widths,
        int startX,
        int y,
        int fallbackColor,
        boolean shadow,
        int offsetX
    ) {
        int x = startX + offsetX;
        for (int i = 0; i < spans.size(); i++) {
            TextSpan span = spans.get(i);
            if (span.text().isEmpty()) continue;
            canvas.drawSpan(span, x, y, fallbackColor, shadow);
            x += widths.get(i);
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

    private float lineHeight(TextMeasurer measurer) {
        if (Float.isNaN(cachedLineHeight)) cachedLineHeight = measurer.lineHeight();
        return cachedLineHeight;
    }

    private static List<List<TextSpan>> wrapRichSpans(List<TextSpan> spans, float maxWidth, TextMeasurer measurer) {
        if (spans.size() == 1) {
            TextSpan only = spans.get(0);
            List<String> lines = measurer.wrapLines(only, maxWidth);
            List<List<TextSpan>> result = new ArrayList<>(lines.size());
            for (String line : lines) result.add(List.of(copyWithText(only, line)));
            return result;
        }
        // Multi-span wrapping: split spans at newlines and greedy-wrap tokens across span boundaries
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
                        TextSpan remainder = copyWithText(span, segment.substring(pos));
                        currentWidth += measurer.measure(remainder).width();
                        currentLine.add(remainder);
                        break;
                    }
                    float remaining = Math.max(0f, maxWidth - currentWidth);
                    TextPrefixFit.Result fit = TextPrefixFit.fit(segment, pos, segment.length(), remaining,
                        candidate -> measurer.measure(copyWithText(span, candidate)).width());
                    if (fit.complete()) {
                        currentLine.add(copyWithText(span, segment.substring(pos, fit.end())));
                        currentWidth += (float) fit.width();
                        break;
                    }
                    int cut = fit.end();
                    if (cut == pos && !currentLine.isEmpty()) {
                        result.add(currentLine);
                        currentLine = new ArrayList<>();
                        currentWidth = 0f;
                        continue;
                    }
                    if (cut == pos) cut += Character.charCount(segment.codePointAt(pos));
                    int nextPos = cut;
                    int space = cut;
                    while (space > pos) {
                        int codePoint = segment.codePointBefore(space);
                        if (Character.isWhitespace(codePoint)) {
                            cut = space - Character.charCount(codePoint);
                            nextPos = space;
                            break;
                        }
                        space -= Character.charCount(codePoint);
                    }
                    String head = segment.substring(pos, cut);
                    currentLine.add(copyWithText(span, head));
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

    private static boolean isPlainStyle(TextSpan span) {
        return span.color() == null && !span.bold() && !span.italic()
            && !span.underline() && !span.strikethrough();
    }

    private static TextSpan copyWithText(TextSpan span, String text) {
        return new TextSpan(text, span.color(), span.bold(), span.italic(), span.underline(), span.strikethrough());
    }
}
