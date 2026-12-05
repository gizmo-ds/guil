package dev.aika.guil.ui;

import dev.aika.guil.Size;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Measures text using the host's active font, with optional width-constrained multi-line wrapping.
 * Remains a {@link FunctionalInterface} for single-line measurement lambdas while providing default
 * word/character wrapping for multi-line text.
 */
@FunctionalInterface
public interface TextMeasurer {
    /** Measures a single line of plain text without wrapping. */
    Size measure(String text);

    /** Returns the default single-line height for the active font. */
    default float lineHeight() {
        Size sample = measure("Ag");
        return sample != null && Float.isFinite(sample.height()) && sample.height() > 0f
            ? sample.height()
            : 1f;
    }

    /**
     * Splits {@code text} into display lines respecting explicit newlines ({@code '\n'}) and
     * wrapping to {@code maxWidth} when {@code maxWidth} is finite and positive.
     */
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
                int end = start;
                int lastSpace = -1;
                while (end < len) {
                    char ch = paragraph.charAt(end);
                    String candidate = paragraph.substring(start, end + 1);
                    if (measure(candidate).width() > maxWidth) {
                        break;
                    }
                    if (Character.isWhitespace(ch)) {
                        lastSpace = end;
                    }
                    end++;
                }
                if (end == len) {
                    lines.add(paragraph.substring(start, end));
                    break;
                }
                if (lastSpace > start) {
                    lines.add(paragraph.substring(start, lastSpace));
                    start = lastSpace + 1;
                    while (start < len && paragraph.charAt(start) == ' ') {
                        start++;
                    }
                } else {
                    int cut = Math.max(start + 1, end);
                    lines.add(paragraph.substring(start, cut));
                    start = cut;
                }
            }
        }
        return lines;
    }

    /**
     * Measures {@code text} constrained to {@code maxWidth} pixels (or unconstrained if infinite/NaN).
     */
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
