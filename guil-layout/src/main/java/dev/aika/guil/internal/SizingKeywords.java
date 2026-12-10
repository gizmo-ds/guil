package dev.aika.guil.internal;

import dev.aika.guil.AvailableSpace;
import dev.aika.guil.Length;

/** Available space for a sizing keyword that resolves by measuring content. */
public final class SizingKeywords {

    private SizingKeywords() {}

    public static AvailableSpace measureSpace(Length length, float stretchSize, float percentBasis) {
        return switch (length.kind()) {
            case MIN_CONTENT -> AvailableSpace.minContent();
            case MAX_CONTENT, CONTENT -> AvailableSpace.maxContent();
            case FIT_CONTENT -> Float.isNaN(stretchSize) ? null : AvailableSpace.available(Math.max(0.0f, stretchSize));
            case FIT_CONTENT_PX -> AvailableSpace.available(length.pixels());
            case FIT_CONTENT_PERCENT -> Float.isNaN(percentBasis) ? null
                : AvailableSpace.available(percentBasis * (length.percent() / 100.0f));
            case FIT_CONTENT_CALC -> Float.isNaN(percentBasis) ? null
                : AvailableSpace.available(Math.max(0.0f, length.pixels() + percentBasis * (length.percent() / 100.0f)));
            default -> null;
        };
    }
}
