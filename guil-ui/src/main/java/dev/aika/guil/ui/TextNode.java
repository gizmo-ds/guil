package dev.aika.guil.ui;

import dev.aika.guil.MeasureInput;
import dev.aika.guil.Node;
import dev.aika.guil.Size;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;

/** Retained text leaf supporting plain or {@link RichText} spans and optional width-constrained wrapping. */
public final class TextNode extends FluentNode<TextNode> {
    @Override
    TextNode self() { return this; }

    private RichText richText;
    private boolean wrap;
    private TextHorizontalAlign align = TextHorizontalAlign.START;
    private float scale = 1.0f;
    private float preparedMaxWidth;
    private List<List<TextSpan>> preparedLines;
    private int[][] preparedSpanIndices;
    private int[][] preparedSpanWidths;
    private int[][] preparedRtlOffsets;
    private int[] preparedLineWidths;
    private Size preparedSize;
    private Size unboundedSize;
    private int preparedLineStep;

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
        checkMutation();
        if (richText.equals(value)) return this;
        richText = value;
        invalidate();
        return this;
    }

    public TextNode wrap(boolean wrap) {
        checkMutation();
        if (this.wrap == wrap) return this;
        this.wrap = wrap;
        invalidate();
        return this;
    }

    public TextNode align(TextHorizontalAlign align) {
        Objects.requireNonNull(align, "align must not be null");
        checkMutation();
        this.align = align;
        return this;
    }

    /** Returns the text scale factor, with {@code 1.0} as the default. */
    public float scale() { return scale; }

    /**
     * Scales this text's intrinsic size and glyphs. The value must be positive and finite.
     *
     * <p>Painting a scaled node requires a {@link PaintCanvas} that advertises
     * {@link PaintCanvas#supportsTransforms()}.
     */
    public TextNode scale(double scale) {
        checkMutation();
        float value = TextScale.validate(scale);
        if (this.scale == value) return this;
        this.scale = value;
        invalidate();
        return this;
    }

    /**
     * Returns the index in {@link #richText()}{@code .spans()} rendered at an untransformed layout
     * coordinate (the same space as {@link #bounds()} and pointer handlers), or {@code -1} if the
     * point misses the text or the node is detached or unlaid out. Hit testing is limited to the
     * content box, even when overflowing text is visible in the padding or border.
     */
    public int spanIndexAt(double x, double y) {
        if (runtime == null || !hasLayout() || richText.isEmpty() || !Double.isFinite(x) || !Double.isFinite(y)) {
            return -1;
        }
        UiRect content = contentBounds();
        if (content.isEmpty() || !content.contains(x, y)) return -1;
        float s = scale;
        int contentWidth = content.width();
        float available = contentWidth / s;
        int textWidth = s == 1.0f ? contentWidth : Math.round(available);
        float maxW = wrap ? (contentWidth > 0 ? available : Float.POSITIVE_INFINITY) : Float.NaN;
        prepare(maxW, true);
        int lineCount = preparedLines.size();
        if (lineCount == 0) return -1;

        double localX = (x - content.left()) / s;
        double localY = (y - content.top()) / s;
        if (localY < 0 || localY >= preparedSize.height()) return -1;
        int li = lineCount == 1 ? 0 : Math.min((int) (localY / preparedLineStep), lineCount - 1);

        List<TextSpan> lineSpans = preparedLines.get(li);
        int[] widths = preparedSpanWidths[li];
        boolean rtl = isRtl();
        int left = align.offset(textWidth - preparedLineWidths[li], rtl);
        int[] offsets = rtl && lineSpans.size() > 1 ? rtlOffsets(li) : null;
        int spanX = left;
        for (int i = 0; i < lineSpans.size(); i++) {
            TextSpan span = lineSpans.get(i);
            if (span.text().isEmpty()) continue;
            if (offsets != null) spanX = left + offsets[i];
            if (localX >= spanX && localX < spanX + widths[i]) {
                return preparedSpanIndices != null ? preparedSpanIndices[li][i] : (wrap ? 0 : i);
            }
            spanX += widths[i];
        }
        return -1;
    }

    @Override
    void onMount(UiRuntime owner) {
        super.onMount(owner);
        onInvalidateTextMetrics();
    }

    @Override
    void onInvalidateTextMetrics() {
        preparedSize = null;
        unboundedSize = null;
        layout.invalidateMeasure();
    }

    private void invalidate() {
        onInvalidateTextMetrics();
        markDirty();
    }

    private Size measureContent(MeasureInput input) {
        if (runtime == null) throw new IllegalStateException("Text node has not been mounted");
        float width = wrap ? TextScale.wrapWidth(input, scale) : Float.NaN;
        // Intrinsic probes alternate with finite widths. Keep the wrapped lines ready for paint.
        if (width == Float.POSITIVE_INFINITY) {
            if (unboundedSize == null) unboundedSize = TextScale.size(prepare(width, false), scale);
            return unboundedSize;
        }
        return TextScale.size(prepare(width, true), scale);
    }

    private Size prepare(float maxWidth, boolean retainLines) {
        if (preparedSize != null && Float.floatToIntBits(preparedMaxWidth) == Float.floatToIntBits(maxWidth)) {
            return preparedSize;
        }
        TextMeasurer measurer = runtime.textMeasurer();
        List<TextSpan> spans = richText.spans();
        if (spans.isEmpty()) {
            Size s = validateSize(measurer.measure(""), "TextMeasurer");
            if (!retainLines) return s;
            preparedMaxWidth = maxWidth;
            preparedLines = List.of();
            preparedSpanIndices = null;
            preparedSpanWidths = new int[0][];
            preparedRtlOffsets = null;
            preparedLineWidths = new int[0];
            preparedSize = s;
            preparedLineStep = 1;
            return s;
        }
        List<int[]> spanIndices = wrap && spans.size() > 1 && retainLines ? new ArrayList<>() : null;
        List<List<TextSpan>> wrapped = wrap ? wrapRichSpans(spans, maxWidth, measurer, spanIndices) : List.of(spans);
        int count = wrapped.size();
        boolean plainSingle = count == 1 && spans.size() == 1 && spans.get(0).isPlain();
        float lineH = wrap ? measurer.lineHeight() : 0f;
        int[][] spanWidths = retainLines ? new int[count][] : null;
        int[] lineWidths = retainLines ? new int[count] : null;
        float maxW = 0f;
        for (int li = 0; li < count; li++) {
            List<TextSpan> lineSpans = wrapped.get(li);
            int[] widths = retainLines ? new int[lineSpans.size()] : null;
            float lineWf = 0f, lineMeasuredH = 0f;
            int lineWi = 0;
            for (int i = 0; i < lineSpans.size(); i++) {
                Size s = validateSize(measurer.measure(lineSpans.get(i)), "TextMeasurer");
                lineWf += s.width();
                lineMeasuredH = Math.max(lineMeasuredH, s.height());
                if (retainLines) {
                    widths[i] = Math.round(s.width());
                    lineWi += widths[i];
                }
            }
            if (retainLines) {
                spanWidths[li] = widths;
                lineWidths[li] = lineWi;
            }
            maxW = Math.max(maxW, lineWf);
            if (!wrap || (plainSingle && lineMeasuredH > 0f)) lineH = lineMeasuredH;
        }
        // Only line origins are rounded. The last line keeps its full height.
        int lineStep = Math.max(1, Math.round(lineH));
        float totalH = count == 0 ? 0f : (count - 1) * (float) lineStep + lineH;
        Size size = new Size(maxW, totalH);
        if (!retainLines) return size;
        preparedMaxWidth = maxWidth;
        preparedLines = wrapped;
        preparedSpanIndices = spanIndices == null ? null : spanIndices.toArray(new int[0][]);
        preparedSpanWidths = spanWidths;
        preparedRtlOffsets = null;
        preparedLineWidths = lineWidths;
        preparedSize = size;
        preparedLineStep = lineStep;
        return size;
    }

    @Override
    void paintSelf(PaintContext context) {
        super.paintSelf(context);
        if (context.visibleBounds().isEmpty() || richText.isEmpty()) return;

        UiRect content = contentBounds();
        int startX = content.left();
        int startY = content.top();
        int contentWidth = content.width();
        float s = scale;
        float available = contentWidth / s;
        int textWidth = s == 1.0f ? contentWidth : Math.round(available);
        float maxW = wrap ? (contentWidth > 0 ? available : Float.POSITIVE_INFINITY) : Float.NaN;
        prepare(maxW, true);

        boolean rtl = isRtl();
        int lineCount = preparedLines.size();
        int paintedLeft = lineCount == 0 ? 0 : Integer.MAX_VALUE;
        int paintedRight = lineCount == 0 ? 0 : Integer.MIN_VALUE;
        for (int li = 0; li < lineCount; li++) {
            int lw = preparedLineWidths[li];
            int offset = align.offset(textWidth - lw, rtl);
            paintedLeft = Math.min(paintedLeft, offset);
            paintedRight = Math.max(paintedRight, offset + lw);
        }
        UiRect visible = context.visibleBounds();
        boolean needsClip = visible.left() > startX + Math.floor(paintedLeft * (double) s) || visible.top() > startY
            || startX + Math.ceil(paintedRight * (double) s) > visible.right()
            || startY + Math.ceil(preparedSize.height() * (double) s) > visible.bottom();
        PaintCanvas canvas = context.canvas();
        boolean scaled = s != 1.0f;
        PaintCanvas backend = scaled ? TextScale.requireTransforms(canvas) : canvas;
        if (scaled) backend.pushTransform(TextScale.translate(startX, s), TextScale.translate(startY, s), s, 1.0);
        try {
            if (needsClip) canvas.pushClip(visible.left(), visible.top(), visible.right(), visible.bottom());
            try {
                int fallbackColor = context.textColor();
                boolean shadow = context.textShadow();
                if (!wrap && richText.spans().size() == 1 && richText.spans().get(0).isPlain()) {
                    int x = startX + align.offset(textWidth - preparedLineWidths[0], rtl);
                    canvas.drawText(richText.plainText(), x, startY, fallbackColor, shadow);
                    return;
                }
                int y = startY;
                for (int li = 0; li < lineCount; li++) {
                    List<TextSpan> lineSpans = preparedLines.get(li);
                    int[] widths = preparedSpanWidths[li];
                    int left = startX + align.offset(textWidth - preparedLineWidths[li], rtl);
                    int[] offsets = rtl && lineSpans.size() > 1 ? rtlOffsets(li) : null;
                    paintSpans(canvas, lineSpans, widths, offsets, left, y, fallbackColor, shadow);
                    y += preparedLineStep;
                }
            } finally {
                if (needsClip) canvas.popClip();
            }
        } finally {
            if (scaled) backend.popTransform();
        }
    }

    static void paintSpans(PaintCanvas canvas, List<TextSpan> spans, int[] widths, int[] offsets,
                           int left, int y, int fallbackColor, boolean shadow) {
        int x = left;
        for (int i = 0; i < spans.size(); i++) {
            TextSpan span = spans.get(i);
            if (span.text().isEmpty()) continue;
            if (offsets != null) x = left + offsets[i];
            canvas.drawSpan(span, x, y, fallbackColor, shadow);
            x += widths[i];
        }
    }

    private int[] rtlOffsets(int line) {
        if (preparedRtlOffsets == null) preparedRtlOffsets = new int[preparedLines.size()][];
        if (preparedRtlOffsets[line] != null) return preparedRtlOffsets[line];
        return preparedRtlOffsets[line] = rtlOffsets(preparedLines.get(line), preparedSpanWidths[line], preparedLineWidths[line]);
    }

    // Keep each span intact for host shaping. Place spans from the right, then lay out adjacent
    // Latin/number spans (including intervening punctuation) as one left-to-right run.
    static int[] rtlOffsets(List<TextSpan> spans, int[] widths, int right) {
        int[] offsets = new int[widths.length];
        int firstLtr = -1, lastLtr = -1;
        for (int i = 0; i <= widths.length; i++) {
            if (i < widths.length) {
                right -= widths[i];
                offsets[i] = right;
                String text = spans.get(i).text();
                if (!TextEditing.writesRtl(text, 0, text.length())) {
                    if (hasLetterOrDigit(text)) {
                        if (firstLtr < 0) firstLtr = i;
                        lastLtr = i;
                    }
                    continue;
                }
            }
            if (firstLtr >= 0) {
                int left = offsets[lastLtr];
                for (int j = firstLtr; j <= lastLtr; j++) {
                    offsets[j] = left;
                    left += widths[j];
                }
                firstLtr = -1;
            }
        }
        return offsets;
    }

    private static boolean hasLetterOrDigit(String text) {
        for (int i = 0; i < text.length();) {
            int cp = text.codePointAt(i);
            if (Character.isLetterOrDigit(cp)) return true;
            i += Character.charCount(cp);
        }
        return false;
    }

    static int lastWhitespace(String text, int start, int end) {
        for (int cursor = end; cursor > start; ) {
            int cp = text.codePointBefore(cursor);
            cursor -= Character.charCount(cp);
            if (Character.isWhitespace(cp)) return cursor;
        }
        return -1;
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

    private static List<List<TextSpan>> wrapRichSpans(List<TextSpan> spans, float maxWidth, TextMeasurer measurer,
                                                      List<int[]> outIndices) {
        if (spans.size() == 1) {
            TextSpan only = spans.get(0);
            List<String> lines = measurer.wrapLines(only, maxWidth);
            List<List<TextSpan>> result = new ArrayList<>(lines.size());
            for (String line : lines) result.add(List.of(only.withText(line)));
            return result;
        }
        List<List<TextSpan>> result = new ArrayList<>();
        List<TextSpan> currentLine = new ArrayList<>();
        List<Integer> currentIndices = outIndices != null ? new ArrayList<>() : null;
        float currentWidth = 0f;
        boolean doWrap = Float.isFinite(maxWidth) && maxWidth > 0f;

        for (int spanIndex = 0; spanIndex < spans.size(); spanIndex++) {
            TextSpan span = spans.get(spanIndex);
            String[] parts = span.text().split("\n", -1);
            for (int p = 0; p < parts.length; p++) {
                if (p > 0) {
                    finishLine(result, currentLine, outIndices, currentIndices);
                    currentLine = new ArrayList<>();
                    if (currentIndices != null) currentIndices.clear();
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
                        if (currentIndices != null) currentIndices.add(spanIndex);
                        break;
                    }
                    float remaining = Math.max(0f, maxWidth - currentWidth);
                    int cut = fitPrefix(segment, pos, segment.length(), remaining,
                        candidate -> measurer.measure(span.withText(candidate)).width());
                    if (cut == segment.length()) {
                        TextSpan tail = span.withText(segment.substring(pos));
                        currentLine.add(tail);
                        if (currentIndices != null) currentIndices.add(spanIndex);
                        currentWidth += measurer.measure(tail).width();
                        break;
                    }
                    if (cut == pos && !currentLine.isEmpty()) {
                        finishLine(result, currentLine, outIndices, currentIndices);
                        currentLine = new ArrayList<>();
                        if (currentIndices != null) currentIndices.clear();
                        currentWidth = 0f;
                        continue;
                    }
                    if (cut == pos) cut += Character.charCount(segment.codePointAt(pos));
                    int nextPos = cut;
                    int sp = lastWhitespace(segment, pos, cut);
                    if (sp >= 0) {
                        cut = sp;
                        nextPos = sp + Character.charCount(segment.codePointAt(sp));
                    }
                    currentLine.add(span.withText(segment.substring(pos, cut)));
                    if (currentIndices != null) currentIndices.add(spanIndex);
                    finishLine(result, currentLine, outIndices, currentIndices);
                    currentLine = new ArrayList<>();
                    if (currentIndices != null) currentIndices.clear();
                    currentWidth = 0f;
                    pos = nextPos;
                }
            }
        }
        finishLine(result, currentLine, outIndices, currentIndices);
        return result;
    }

    private static void finishLine(List<List<TextSpan>> result, List<TextSpan> line,
                                   List<int[]> outIndices, List<Integer> lineIndices) {
        result.add(line);
        if (outIndices != null) {
            int[] arr = new int[lineIndices.size()];
            for (int i = 0; i < arr.length; i++) arr[i] = lineIndices.get(i);
            outIndices.add(arr);
        }
    }
}
