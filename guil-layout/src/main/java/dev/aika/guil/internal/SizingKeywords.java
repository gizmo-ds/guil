package dev.aika.guil.internal;

import dev.aika.guil.AvailableSpace;
import dev.aika.guil.Length;

/** Available space for a sizing keyword that resolves by measuring content. */
public final class SizingKeywords {

    private SizingKeywords() {}

    public static AvailableSpace measureSpace(Length length, float stretchSize, float percentBasis) {
        Length.Kind kind = length.kind();
        if (kind == Length.Kind.MIN_CONTENT) {
            return AvailableSpace.minContent();
        }
        if (kind == Length.Kind.MAX_CONTENT || kind == Length.Kind.CONTENT) {
            return AvailableSpace.maxContent();
        }
        if (kind == Length.Kind.FIT_CONTENT) {
            return Float.isNaN(stretchSize) ? null : AvailableSpace.available(Math.max(0.0f, stretchSize));
        }
        if (kind == Length.Kind.FIT_CONTENT_PX) {
            return AvailableSpace.available(length.pixels());
        }
        if (kind == Length.Kind.FIT_CONTENT_PERCENT) {
            return Float.isNaN(percentBasis) ? null
                : AvailableSpace.available(percentBasis * (length.percent() / 100.0f));
        }
        if (kind == Length.Kind.FIT_CONTENT_CALC) {
            return Float.isNaN(percentBasis) ? null
                : AvailableSpace.available(Math.max(0.0f, length.pixels() + percentBasis * (length.percent() / 100.0f)));
        }
        return null;
    }
}
