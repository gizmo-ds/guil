package dev.aika.guil.ui;

import dev.aika.guil.MeasureInput;
import dev.aika.guil.Size;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.IntToDoubleFunction;
import java.util.function.ToDoubleFunction;

/** Retained plain, rich or semantic inline text with optional width-constrained wrapping. */
public final class TextNode extends TextLeaf<TextNode> {
    @Override
    TextNode self() { return this; }

    // Null only for non-empty inline text whose source runs have not been projected yet.
    private RichText richText;
    private boolean wrap;
    private TextHorizontalAlign align = TextHorizontalAlign.START;
    private float scale = 1.0f;
    private GcssTextRuns runs;
    private float fontScale = Float.NaN;
    private float glyphHeight;
    private int lineInset;
    private float preparedMaxWidth;
    private List<List<TextSpan>> preparedLines;
    private int[][] preparedSpanIndices;
    private int[][] preparedSpanWidths;
    private GcssTextPaint.Glyphs[][] preparedGlyphs;
    private int[][] preparedRtlOffsets;
    private int[] preparedLineWidths;
    private Size preparedSize;
    private Size unboundedSize;
    private float preparedLineStep;

    TextNode(RichText richText, boolean wrap) {
        this.richText = Objects.requireNonNull(richText, "richText must not be null");
        this.wrap = wrap;
        this.layout.measure(this::measureContent);
    }

    TextNode(InlineContent content) {
        inline = Objects.requireNonNull(content, "inline content must not be null");
        richText = content.initialProjection(null);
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

    static <T> TextNode inline(ReadOnlyState<T> state, Function<T, InlineContent> formatter) {
        Objects.requireNonNull(formatter, "formatter must not be null");
        TextNode node = new TextNode(RichText.EMPTY, false);
        node.bind(state, value -> node.inlineContent(formatter.apply(value)));
        return node;
    }

    public String text() {
        if (richText == null && inline.runs().size() == 1) return inline.runs().get(0).span().text();
        return richText().plainText();
    }
    public RichText richText() {
        if (richText == null) richText = inline.richText();
        return richText;
    }
    /** The semantic source, or null for plain or rich text. */
    public InlineContent inlineContent() { return inline; }
    public boolean wrap() { return wrap; }
    public TextHorizontalAlign align() { return align; }

    public TextNode text(String value) {
        Objects.requireNonNull(value, "text must not be null");
        checkMutation();
        if (inline == null && richText.isPlain(value)) return this;
        return replaceRichText(RichText.plain(value));
    }

    public TextNode richText(RichText value) {
        Objects.requireNonNull(value, "richText must not be null");
        checkMutation();
        if (inline == null && richText.equals(value)) return this;
        return replaceRichText(value);
    }

    private TextNode replaceRichText(RichText value) {
        richText = value;
        replaceInlineContent(null);
        invalidate();
        return this;
    }

    /** Replaces the source runs and their element tree. Setting plain or rich text clears that tree. */
    public TextNode inlineContent(InlineContent content) {
        Objects.requireNonNull(content, "inline content must not be null");
        checkMutation();
        if (content.equals(inline)) return this;
        richText = content.initialProjection(richText);
        replaceInlineContent(content);
        invalidate();
        return this;
    }

    private boolean textEmpty() { return richText != null && richText.isEmpty(); }

    private float fontScale() {
        if (Float.isNaN(fontScale)) fontScale = GcssTypography.scale(style, runtime.textMeasurer());
        return fontScale;
    }

    private float paintWidth(float available) {
        if ("ellipsis".equals(style.property("text-overflow", String.class))) return available;
        return GcssTypography.wrap(style, wrap) ? (available > 0 ? available : Float.POSITIVE_INFINITY) : Float.NaN;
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
    public TextNode scale(float scale) {
        checkMutation();
        TextScale.validate(scale);
        if (this.scale == scale) return this;
        this.scale = scale;
        invalidate();
        return this;
    }

    /**
     * Returns the source run index at an untransformed layout coordinate (the same space as
     * {@link #bounds()} and pointer handlers), or {@code -1} for a miss or a detached or unlaid
     * out node. For rich text, this is the index in {@link #richText()}{@code .spans()}, even
     * when a span wraps across lines. Hit testing is limited to the content box, even when
     * overflowing text is visible in the padding or border.
     */
    @Override
    public int runIndexAt(double x, double y) {
        if (runtime == null || !hasLayout() || textEmpty() || !Double.isFinite(x) || !Double.isFinite(y)) {
            return -1;
        }
        UiRect content = contentBounds();
        if (!content.contains(x, y) || !visibleBounds.contains(x, y)) return -1;
        float s = scale * fontScale();
        if (s == 0) return -1;
        int contentWidth = content.width();
        float available = contentWidth / s;
        int textWidth = s == 1.0f ? contentWidth : Math.round(available);
        prepare(paintWidth(available), true);
        int lineCount = preparedLines.size();
        if (lineCount == 0) return -1;

        double localX = (x - content.left()) / s;
        double localY = (y - content.top()) / s;
        if (localY < 0 || localY >= preparedSize.height()) return -1;
        int li = lineCount == 1 ? 0 : Math.min((int) (localY / preparedLineStep), lineCount - 1);

        List<TextSpan> lineSpans = preparedLines.get(li);
        int[] widths = preparedSpanWidths[li];
        boolean rtl = isRtl();
        int left = GcssTypography.align(style, align).offset(textWidth - preparedLineWidths[li], rtl);
        int[] offsets = rtl && lineSpans.size() > 1 ? rtlOffsets(li) : null;
        int spanX = left;
        for (int i = 0; i < lineSpans.size(); i++) {
            TextSpan span = lineSpans.get(i);
            if (span.text().isEmpty()) continue;
            if (offsets != null) spanX = left + offsets[i];
            if (localX >= spanX && localX < spanX + widths[i]) {
                return sourceIndex(li, i);
            }
            spanX += widths[i];
        }
        return -1;
    }

    private int sourceIndex(int line, int fragment) {
        return preparedSpanIndices == null ? fragment : preparedSpanIndices[line][fragment];
    }

    @Override
    void clearMeasurements() {
        preparedSize = null;
        unboundedSize = null;
        runs = null;
        preparedGlyphs = null;
        fontScale = Float.NaN;
        layout.invalidateMeasure();
    }

    private void invalidate() {
        onInvalidateTextMetrics();
        markDirty();
    }

    private Size measureContent(MeasureInput input) {
        if (runtime == null) throw new IllegalStateException("Text node has not been mounted");
        float s = scale * fontScale();
        if (s == 0) return Size.ZERO;
        float width = GcssTypography.wrap(style, wrap) ? TextScale.wrapWidth(input, s) : Float.NaN;
        // Intrinsic probes alternate with finite widths. Keep the wrapped lines ready for paint.
        if (width == Float.POSITIVE_INFINITY) {
            if (unboundedSize == null) unboundedSize = TextScale.size(prepare(width, false), s);
            return unboundedSize;
        }
        return TextScale.size(prepare(width, true), s);
    }

    private Size prepare(float maxWidth, boolean retainLines) {
        if (preparedSize != null && Float.floatToIntBits(preparedMaxWidth) == Float.floatToIntBits(maxWidth)) {
            return preparedSize;
        }
        TextMeasurer measurer = runtime.textMeasurer();
        List<TextSpan> source = richText == null ? null : richText.spans();
        int spanCount = source == null ? inline.runs().size() : source.size();
        if (spanCount == 0) {
            Size s = validateSize(measurer.measure(""), "TextMeasurer");
            if (style.property("line-height", Object.class) != null) {
                s = new Size(s.width(), GcssTypography.lineHeight(style, s.height(), fontScale()) / fontScale());
            }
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
        if (runs == null) runs = new GcssTextRuns(this, source, measurer, fontScale());
        boolean wrapping = GcssTypography.wrap(style, wrap);
        boolean fragmented = wrapping || style.property("white-space", String.class) != null || Float.isFinite(maxWidth);
        List<int[]> spanIndices = fragmented && spanCount > 1 ? new ArrayList<>() : null;
        List<List<TextSpan>> wrapped = runs.lines(wrapping, maxWidth, spanIndices);
        int count = wrapped.size();
        boolean plainSingle = count == 1 && spanCount == 1
            && (source == null ? inline.runs().get(0).span() : source.get(0)).isPlain();
        boolean multiline = wrapping || count > 1;
        float lineH = multiline ? measurer.lineHeight() : 0f;
        float tallest = 0f;
        int[][] spanWidths = retainLines ? new int[count][] : null;
        GcssTextPaint.Glyphs[][] glyphs = null;
        int[] lineWidths = retainLines ? new int[count] : null;
        float maxW = 0f;
        for (int li = 0; li < count; li++) {
            List<TextSpan> lineSpans = wrapped.get(li);
            int[] widths = retainLines ? new int[lineSpans.size()] : null;
            float lineWf = 0f, lineMeasuredH = 0f;
            int lineWi = 0;
            for (int i = 0; i < lineSpans.size(); i++) {
                int index = spanIndices == null || spanIndices.isEmpty() ? i : spanIndices.get(li)[i];
                TextSpan span = lineSpans.get(i);
                float spacing = GcssTypography.spacing(runs.style(index));
                float ratio = runs.ratio(index);
                Size s;
                if (retainLines && spacing != 0 && ratio > 0 && !span.text().isEmpty()) {
                    if (glyphs == null) glyphs = new GcssTextPaint.Glyphs[count][];
                    if (glyphs[li] == null) glyphs[li] = new GcssTextPaint.Glyphs[lineSpans.size()];
                    var positions = new GcssTextPaint.Glyphs(measurer, span, spacing / (fontScale() * ratio));
                    glyphs[li][i] = positions;
                    s = TextScale.size(positions.size(), ratio);
                } else s = runs.measure(span, index);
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
            tallest = Math.max(tallest, lineMeasuredH);
            if (!multiline || (plainSingle && lineMeasuredH > 0f)) lineH = lineMeasuredH;
        }
        lineH = Math.max(lineH, tallest);
        float natural = lineH;
        if (style.property("line-height", Object.class) != null) {
            lineH = GcssTypography.lineHeight(style, natural, fontScale()) / fontScale();
        }
        // Only line origins are rounded. The last line keeps its full height.
        float lineStep = style.property("line-height", Object.class) == null ? Math.max(1, Math.round(lineH)) : lineH;
        float totalH = count == 0 ? 0f : (count - 1) * lineStep + lineH;
        Size size = new Size(maxW, totalH);
        if (!retainLines) return size;
        preparedMaxWidth = maxWidth;
        preparedLines = wrapped;
        preparedSpanIndices = spanIndices == null || spanIndices.isEmpty() ? null : spanIndices.toArray(new int[0][]);
        glyphHeight = natural;
        lineInset = Math.round((lineH - natural) / 2);
        preparedSpanWidths = spanWidths;
        preparedGlyphs = glyphs;
        preparedRtlOffsets = null;
        preparedLineWidths = lineWidths;
        preparedSize = size;
        preparedLineStep = lineStep;
        return size;
    }

    @Override
    void paintSelf(PaintContext context) {
        super.paintSelf(context);
        if (context.visibleBounds().isEmpty() || textEmpty()) return;

        UiRect content = contentBounds();
        int startX = content.left();
        int startY = content.top();
        int contentWidth = content.width();
        float s = scale * fontScale();
        if (s == 0) return;
        TextHorizontalAlign align = GcssTypography.align(style, this.align);
        float available = contentWidth / s;
        int textWidth = s == 1.0f ? contentWidth : Math.round(available);
        prepare(paintWidth(available), true);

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
        if (style.property("text-overflow", String.class) != null) visible = visible.intersect(content);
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
                for (int li = 0; li < lineCount; li++) {
                    int y = startY + lineInset + Math.round(li * preparedLineStep);
                    List<TextSpan> lineSpans = preparedLines.get(li);
                    int[] widths = preparedSpanWidths[li];
                    int left = startX + align.offset(textWidth - preparedLineWidths[li], rtl);
                    int[] offsets = rtl && lineSpans.size() > 1 ? rtlOffsets(li) : null;
                    int x = left;
                    for (int i = 0; i < lineSpans.size(); i++) {
                        TextSpan span = lineSpans.get(i);
                        if (offsets != null) x = left + offsets[i];
                        if (!span.text().isEmpty()) {
                            int index = sourceIndex(li, i);
                            UiStyle run = runs.style(index);
                            float ratio = runs.ratio(index);
                            GcssTextPaint.Glyphs glyphs = preparedGlyphs == null || preparedGlyphs[li] == null ? null : preparedGlyphs[li][i];
                            if (ratio > 0) drawRun(canvas, span, run, ratio, x, y, widths[i], runs.color(index, fallbackColor), shadow, glyphs);
                        }
                        x += widths[i];
                    }
                }
            } finally {
                if (needsClip) canvas.popClip();
            }
        } finally {
            if (scaled) backend.popTransform();
        }
    }

    private void drawRun(PaintCanvas canvas, TextSpan span, UiStyle run, float ratio, int x, int y,
                         int width, int color, boolean shadow, GcssTextPaint.Glyphs glyphs) {
        PaintCanvas backend = ratio == 1 ? null : TextScale.requireTransforms(canvas);
        if (backend != null) backend.pushTransform(TextScale.translate(x, ratio), TextScale.translate(y, ratio), ratio, 1);
        try {
            GcssTextPaint.draw(canvas, run, span, x, y, Math.round(width / ratio), Math.round(glyphHeight / ratio),
                color, shadow, fontScale() * ratio, glyphs);
        } finally {
            if (backend != null) backend.popTransform();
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

    // TeaVM has no java.text.Bidi. Use one writing direction per hard line,
    // keeping digits and Latin text in logical left-to-right order.
    static boolean writesRtl(String text, int start, int end) {
        for (int i = start; i < end;) {
            int cp = text.codePointAt(i);
            if (Character.isLetter(cp)) {
                return (cp >= 0x590 && cp <= 0x8ff) || (cp >= 0xfb1d && cp <= 0xfdff)
                    || (cp >= 0xfe70 && cp <= 0xfefc) || (cp >= 0x10800 && cp <= 0x10fff)
                    || (cp >= 0x1e800 && cp <= 0x1eeff);
            }
            i += Character.charCount(cp);
        }
        return false;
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
                if (!writesRtl(text, 0, text.length())) {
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
        return fitRange(text, start, limit, maxWidth, end -> measure.applyAsDouble(text.substring(start, end)));
    }

    static int fitRange(String text, int start, int limit, float maxWidth, IntToDoubleFunction measure) {
        int lowCount = 0;
        int highCount = 1;
        int scannedCount = 0;
        int scannedOffset = start;
        while (true) {
            while (scannedCount < highCount && scannedOffset < limit) {
                scannedOffset += Character.charCount(text.codePointAt(scannedOffset));
                scannedCount++;
            }
            if (measure.applyAsDouble(scannedOffset) > maxWidth) {
                int upper = scannedCount - 1;
                while (lowCount < upper) {
                    int mid = (lowCount + upper + 1) >>> 1;
                    if (measure.applyAsDouble(text.offsetByCodePoints(start, mid)) <= maxWidth) {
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

}
