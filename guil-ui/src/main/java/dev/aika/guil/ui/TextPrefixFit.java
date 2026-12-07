package dev.aika.guil.ui;

import java.util.Objects;
import java.util.function.ToDoubleFunction;

/** Bounded prefix fitting that never scans the unconsumed suffix to learn its length. */
final class TextPrefixFit {
    private TextPrefixFit() { }

    static Result fit(String text, int start, int limit, float maxWidth, ToDoubleFunction<String> measure) {
        Objects.requireNonNull(text, "text must not be null");
        Objects.requireNonNull(measure, "measure must not be null");
        if (start < 0 || limit < start || limit > text.length()) throw new IndexOutOfBoundsException();

        int lowCount = 0;
        int highCount = 1;
        int scannedCount = 0;
        int scannedOffset = start;
        double lowWidth = 0d;
        int totalCount = -1;
        while (true) {
            while (scannedCount < highCount && scannedOffset < limit) {
                int codePoint = text.codePointAt(scannedOffset);
                scannedOffset += Character.charCount(codePoint);
                scannedCount++;
            }
            if (scannedCount < highCount) totalCount = scannedCount;
            int probeCount = scannedCount;
            int probeOffset = scannedOffset;
            double width = measure.applyAsDouble(text.substring(start, probeOffset));
            if (width > maxWidth) {
                int upper = probeCount - 1;
                while (lowCount < upper) {
                    int mid = (lowCount + upper + 1) >>> 1;
                    int midOffset = text.offsetByCodePoints(start, mid);
                    double midWidth = measure.applyAsDouble(text.substring(start, midOffset));
                    if (midWidth <= maxWidth) {
                        lowCount = mid;
                        lowWidth = midWidth;
                    } else upper = mid - 1;
                }
                int end = text.offsetByCodePoints(start, lowCount);
                if (lowCount > 0 && lowWidth == 0d) {
                    lowWidth = measure.applyAsDouble(text.substring(start, end));
                }
                return new Result(end, lowWidth, false);
            }
            lowCount = probeCount;
            lowWidth = width;
            if (probeOffset == limit || (totalCount >= 0 && probeCount == totalCount)) {
                return new Result(limit, width, true);
            }
            highCount = highCount > Integer.MAX_VALUE / 2 ? Integer.MAX_VALUE : highCount * 2;
        }
    }

    record Result(int end, double width, boolean complete) { }
}
