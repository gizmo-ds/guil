package dev.aika.guil.generated;

import dev.aika.guil.AvailableSpace;
import dev.aika.guil.Baselines;
import dev.aika.guil.Measure;
import dev.aika.guil.MeasureInput;
import dev.aika.guil.Size;

/**
 * Port of Taffy's {@code AhemTextMeasureData} ({@code tests/common/src/lib.rs}) for layout parity tests.
 */
public final class AhemTextMeasure implements Measure {

    private static final float GLYPH_WIDTH = 10.0f;
    private static final float GLYPH_HEIGHT = 10.0f;

    private final String[] segments;
    private final boolean vertical;

    public AhemTextMeasure(String textContent, boolean vertical) {
        this.segments = textContent.split("\u200B", -1);
        this.vertical = vertical;
    }

    @Override
    public Size measure(MeasureInput input) {
        if (input.knownWidth().isPresent() && input.knownHeight().isPresent()) {
            return new Size((float) input.knownWidth().getAsDouble(), (float) input.knownHeight().getAsDouble());
        }
        if (segments.length == 0) {
            return Size.ZERO;
        }

        int minLineLen = 0;
        int maxLineLen = 0;
        for (String seg : segments) {
            minLineLen = Math.max(minLineLen, seg.length());
            maxLineLen += seg.length();
        }

        double inlineKnown = vertical
            ? input.knownHeight().orElse(Double.NaN)
            : input.knownWidth().orElse(Double.NaN);
        AvailableSpace inlineAvail = vertical ? input.availableHeight() : input.availableWidth();

        float inlineSize;
        if (!Double.isNaN(inlineKnown)) {
            inlineSize = (float) inlineKnown;
        } else if (inlineAvail == AvailableSpace.Intrinsic.MIN_CONTENT) {
            inlineSize = minLineLen * GLYPH_WIDTH;
        } else if (inlineAvail == AvailableSpace.Intrinsic.MAX_CONTENT) {
            inlineSize = maxLineLen * GLYPH_WIDTH;
        } else if (inlineAvail instanceof AvailableSpace.Definite d) {
            inlineSize = Math.min(d.value(), maxLineLen * GLYPH_WIDTH);
        } else {
            inlineSize = maxLineLen * GLYPH_WIDTH;
        }
        inlineSize = Math.max(inlineSize, minLineLen * GLYPH_WIDTH);

        double blockKnown = vertical
            ? input.knownWidth().orElse(Double.NaN)
            : input.knownHeight().orElse(Double.NaN);

        float blockSize;
        if (!Double.isNaN(blockKnown)) {
            blockSize = (float) blockKnown;
        } else {
            int inlineLineLen = (int) Math.floor(inlineSize / GLYPH_WIDTH);
            int lineCount = 1;
            int currentLineLen = 0;
            for (String seg : segments) {
                if (currentLineLen + seg.length() > inlineLineLen) {
                    if (currentLineLen > 0) {
                        lineCount++;
                    }
                    currentLineLen = seg.length();
                } else {
                    currentLineLen += seg.length();
                }
            }
            blockSize = lineCount * GLYPH_HEIGHT;
        }

        float w = vertical ? blockSize : inlineSize;
        float h = vertical ? inlineSize : blockSize;
        if (input.knownWidth().isPresent()) {
            w = (float) input.knownWidth().getAsDouble();
        }
        if (input.knownHeight().isPresent()) {
            h = (float) input.knownHeight().getAsDouble();
        }
        return new Size(w, h);
    }

    @Override
    public Baselines baselines(MeasureInput input, Size contentBox) {
        return vertical ? Baselines.NONE : new Baselines(8.0f, Math.max(8.0f, contentBox.height() - 2.0f));
    }
}
