package dev.aika.guil.ui;

import dev.aika.guil.Size;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Measures text in the host's active font, with default newline and greedy word/character wrapping. */
@FunctionalInterface
public interface TextMeasurer {
    /** Measures a single unwrapped line of plain text. */
    Size measure(String text);

    /** Measures a single unwrapped line using the supplied span styling. */
    default Size measure(TextSpan span) {
        Objects.requireNonNull(span, "span must not be null");
        return measure(span.text());
    }

    /** Wraps a styled run; plain spans retain legacy plain-text overrides, styled spans measure styled prefixes. */
    default List<String> wrapLines(TextSpan span, float maxWidth) {
        Objects.requireNonNull(span, "span must not be null");
        if (span.color() == null && !span.bold() && !span.italic()
            && !span.underline() && !span.strikethrough()) {
            return wrapLines(span.text(), maxWidth);
        }
        String[] paragraphs = span.text().split("\n", -1);
        boolean wrap = Float.isFinite(maxWidth) && maxWidth > 0f;
        List<String> lines = new ArrayList<>(paragraphs.length);
        for (String paragraph : paragraphs) {
            if (!wrap || paragraph.isEmpty()) {
                lines.add(paragraph);
                continue;
            }
            int start = 0;
            while (start < paragraph.length()) {
                TextPrefixFit.Result fit = TextPrefixFit.fit(paragraph, start, paragraph.length(), maxWidth,
                    candidate -> measure(withText(span, candidate)).width());
                int cut = fit.end();
                if (fit.complete()) {
                    lines.add(paragraph.substring(start, cut));
                    break;
                }
                if (cut == start) {
                    cut += Character.charCount(paragraph.codePointAt(start));
                } else {
                    int whitespace = -1;
                    for (int cursor = cut; cursor > start;) {
                        int codePoint = paragraph.codePointBefore(cursor);
                        cursor -= Character.charCount(codePoint);
                        if (Character.isWhitespace(codePoint) && cursor > start) {
                            whitespace = cursor;
                            break;
                        }
                    }
                    if (whitespace > start) cut = whitespace;
                }
                lines.add(paragraph.substring(start, cut));
                start = cut;
            }
        }
        return lines;
    }

    private static TextSpan withText(TextSpan span, String text) {
        return new TextSpan(text, span.color(), span.bold(), span.italic(), span.underline(), span.strikethrough());
    }

    default float lineHeight() {
        Size sample = measure("Ag");
        return sample != null && Float.isFinite(sample.height()) && sample.height() > 0f
            ? sample.height()
            : 1f;
    }

    /** Splits {@code text} on {@code '\n'} and wraps lines to {@code maxWidth} when finite and positive. */
    default List<String> wrapLines(String text, float maxWidth) {
        Objects.requireNonNull(text, "text must not be null");
        String[] paragraphs = text.split("\n", -1);
        boolean wrap = Float.isFinite(maxWidth) && maxWidth > 0f;
        List<String> lines = new ArrayList<>(paragraphs.length);
        for (String paragraph : paragraphs) {
            if (!wrap || paragraph.isEmpty() || measure(paragraph).width() <= maxWidth) {
                lines.add(paragraph);
                continue;
            }
            int start = 0;
            int len = paragraph.length();
            while (start < len) {
                int end = TextPrefixFit.fit(paragraph, start, len, maxWidth,
                    candidate -> measure(candidate).width()).end();
                if (end == len) {
                    lines.add(paragraph.substring(start, end));
                    break;
                }
                int lastSpace = -1;
                int cursor = end;
                while (cursor > start) {
                    int codePoint = paragraph.codePointBefore(cursor);
                    int codePointStart = cursor - Character.charCount(codePoint);
                    if (Character.isWhitespace(codePoint)) {
                        lastSpace = codePointStart;
                        break;
                    }
                    cursor = codePointStart;
                }
                if (lastSpace > start) {
                    lines.add(paragraph.substring(start, lastSpace));
                    start = lastSpace + Character.charCount(paragraph.codePointAt(lastSpace));
                    while (start < len && paragraph.charAt(start) == ' ') {
                        start++;
                    }
                } else {
                    int cut = end == start ? start + Character.charCount(paragraph.codePointAt(start)) : end;
                    lines.add(paragraph.substring(start, cut));
                    start = cut;
                    while (start < len && paragraph.charAt(start) == ' ') start++;
                }
            }
        }
        return lines;
    }

    /** Measures {@code text} wrapped to {@code maxWidth} (unconstrained when non-finite). */
    default Size measure(String text, float maxWidth) {
        Objects.requireNonNull(text, "text must not be null");
        if (!Float.isFinite(maxWidth) && text.indexOf('\n') < 0) {
            return measure(text);
        }
        List<String> lines = wrapLines(text, maxWidth);
        if (lines.isEmpty()) {
            return Size.ZERO;
        }
        float maxW = 0f;
        float totalH = 0f;
        float defaultH = lineHeight();
        for (String line : lines) {
            Size s = measure(line);
            maxW = Math.max(maxW, s.width());
            totalH += s.height() > 0f ? s.height() : defaultH;
        }
        return new Size(maxW, totalH);
    }
}
