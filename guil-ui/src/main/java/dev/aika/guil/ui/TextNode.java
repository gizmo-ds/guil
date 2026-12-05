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

/**
 * Retained text leaf supporting single-line text, width-constrained multi-line wrapping,
 * and styled {@link RichText} spans.
 */
public final class TextNode extends UiNode {
    private RichText richText;
    private boolean wrap;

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

    /** Returns the plain text string of this node. */
    public String text() { return richText.plainText(); }

    /** Returns the current {@link RichText} value. */
    public RichText richText() { return richText; }

    /** Returns whether multi-line wrapping is enabled. */
    public boolean wrap() { return wrap; }

    /** Updates this node's plain text and invalidates layout measurement if changed. */
    public TextNode text(String value) {
        return richText(RichText.plain(Objects.requireNonNull(value, "text must not be null")));
    }

    /** Updates this node's {@link RichText} content and invalidates layout measurement if changed. */
    public TextNode richText(RichText value) {
        Objects.requireNonNull(value, "richText must not be null");
        if (runtime != null) runtime.checkUserMutation();
        if (richText.equals(value)) return this;
        richText = value;
        layout.invalidateMeasure();
        if (runtime != null) runtime.markLayoutDirty();
        return this;
    }

    /** Enables or disables width-constrained multi-line wrapping. */
    public TextNode wrap(boolean wrap) {
        if (runtime != null) runtime.checkUserMutation();
        if (this.wrap == wrap) return this;
        this.wrap = wrap;
        layout.invalidateMeasure();
        if (runtime != null) runtime.markLayoutDirty();
        return this;
    }

    @Override
    public TextNode style(Consumer<UiStyle.Builder> editor) {
        super.style(editor);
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
    void onInvalidateTextMetrics() {
        layout.invalidateMeasure();
    }

    private Size measureContent(MeasureInput input) {
        if (runtime == null) throw new IllegalStateException("Text node has not been mounted");
        TextMeasurer measurer = runtime.textMeasurer();
        String plain = richText.plainText();
        Size measured;
        if (wrap) {
            float maxWidth = input.resolvedWidthOr(Float.POSITIVE_INFINITY);
            measured = measurer.measure(plain, maxWidth);
        } else {
            measured = measurer.measure(plain);
        }
        Objects.requireNonNull(measured, "TextMeasurer returned null");
        if (!Float.isFinite(measured.width()) || measured.width() < 0
            || !Float.isFinite(measured.height()) || measured.height() < 0) {
            throw new IllegalArgumentException("TextMeasurer must return a finite non-negative size");
        }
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

        canvas.pushClip(visible.left(), visible.top(), visible.right(), visible.bottom());
        try {
            if (!wrap && richText.spans().size() == 1 && richText.spans().get(0).color() == null
                && !richText.spans().get(0).bold() && !richText.spans().get(0).italic()
                && !richText.spans().get(0).underline() && !richText.spans().get(0).strikethrough()) {
                canvas.drawText(richText.plainText(), startX, startY, fallbackColor);
                return;
            }
            if (!wrap) {
                drawRichLine(canvas, richText.spans(), startX, startY, fallbackColor, measurer);
                return;
            }
            float maxW = contentWidth > 0 ? contentWidth : Float.POSITIVE_INFINITY;
            List<List<TextSpan>> wrappedLines = wrapRichSpans(richText.spans(), maxW, measurer);
            float lineH = measurer.lineHeight();
            int y = startY;
            for (List<TextSpan> line : wrappedLines) {
                drawRichLine(canvas, line, startX, y, fallbackColor, measurer);
                y += Math.round(lineH);
            }
        } finally {
            canvas.popClip();
        }
    }

    private static void drawRichLine(
        PaintCanvas canvas,
        List<TextSpan> spans,
        int startX,
        int y,
        int fallbackColor,
        TextMeasurer measurer
    ) {
        int x = startX;
        for (TextSpan span : spans) {
            if (span.text().isEmpty()) continue;
            canvas.drawSpan(span, x, y, fallbackColor);
            Size s = measurer.measure(span.text());
            x += Math.round(s.width());
        }
    }

    private static List<List<TextSpan>> wrapRichSpans(List<TextSpan> spans, float maxWidth, TextMeasurer measurer) {
        if (spans.size() == 1) {
            TextSpan single = spans.get(0);
            List<String> lines = measurer.wrapLines(single.text(), maxWidth);
            List<List<TextSpan>> result = new ArrayList<>(lines.size());
            for (String line : lines) {
                result.add(List.of(new TextSpan(line, single.color(), single.bold(), single.italic(),
                    single.underline(), single.strikethrough())));
            }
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
                    String rem = segment.substring(pos);
                    float remWidth = measurer.measure(rem).width();
                    if (!doWrap || currentWidth + remWidth <= maxWidth) {
                        currentLine.add(copyWithText(span, rem));
                        currentWidth += remWidth;
                        break;
                    }
                    float remaining = Math.max(0f, maxWidth - currentWidth);
                    int cut = fitPrefix(rem, remaining, measurer);
                    if (cut == 0 && !currentLine.isEmpty()) {
                        result.add(currentLine);
                        currentLine = new ArrayList<>();
                        currentWidth = 0f;
                        continue;
                    }
                    if (cut == 0) cut = 1;
                    String head = rem.substring(0, cut);
                    currentLine.add(copyWithText(span, head));
                    result.add(currentLine);
                    currentLine = new ArrayList<>();
                    currentWidth = 0f;
                    pos += cut;
                    while (pos < segment.length() && segment.charAt(pos) == ' ') pos++;
                }
            }
        }
        result.add(currentLine);
        return result;
    }

    private static int fitPrefix(String s, float maxW, TextMeasurer measurer) {
        int lastSpace = -1;
        int end = 0;
        while (end < s.length()) {
            if (measurer.measure(s.substring(0, end + 1)).width() > maxW) break;
            if (Character.isWhitespace(s.charAt(end))) lastSpace = end;
            end++;
        }
        if (end == s.length()) return end;
        return lastSpace > 0 ? lastSpace : end;
    }

    private static TextSpan copyWithText(TextSpan span, String text) {
        return new TextSpan(text, span.color(), span.bold(), span.italic(), span.underline(), span.strikethrough());
    }
}
