package dev.aika.guil.internal;

import dev.aika.guil.Overflow;
import dev.aika.guil.Size;

/**
 * Shared CSS content-size contribution helper matching Taffy v0.12.2 {@code src/compute/common/content_size.rs}.
 */
public final class ContentSize {

    private ContentSize() {
    }

    public static Size computeContentSizeContribution(
        float locX,
        float locY,
        float sizeW,
        float sizeH,
        float contentW,
        float contentH,
        Overflow overflowX,
        Overflow overflowY
    ) {
        float contribW = overflowX == Overflow.VISIBLE ? FloatMath.f32Max(sizeW, contentW) : sizeW;
        float contribH = overflowY == Overflow.VISIBLE ? FloatMath.f32Max(sizeH, contentH) : sizeH;
        if (contribW > 0.0f && contribH > 0.0f) {
            float maxX = FloatMath.f32Max(locX + contribW, 0.0f);
            float minX = FloatMath.f32Min(locX, 0.0f);
            float maxY = FloatMath.f32Max(locY + contribH, 0.0f);
            float minY = FloatMath.f32Min(locY, 0.0f);
            return new Size(maxX - minX, maxY - minY);
        }
        return Size.ZERO;
    }
}
