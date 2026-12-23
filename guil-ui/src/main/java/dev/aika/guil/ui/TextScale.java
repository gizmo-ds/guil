package dev.aika.guil.ui;

import dev.aika.guil.MeasureInput;
import dev.aika.guil.Size;

final class TextScale {
    private TextScale() { }

    static void validate(float scale) {
        if (!Float.isFinite(scale) || scale <= 0f) {
            throw new IllegalArgumentException("Text scale must be positive and finite");
        }
    }

    static float wrapWidth(MeasureInput input, float scale) {
        // knownWidth includes padding and borders. Only availableWidth describes the content box.
        return Math.max(0, input.availableWidth().orElse(Float.POSITIVE_INFINITY)) / scale;
    }

    static Size size(Size size, float scale) {
        if (scale == 1f) return size;
        return UiNode.validateSize(new Size(size.width() * scale, size.height() * scale), "Scaled text");
    }

    /** Keeps the content origin fixed under a text-only scale. */
    static double translate(int origin, float scale) {
        return origin * (1.0 - scale);
    }

    static PaintCanvas requireTransforms(PaintCanvas canvas) {
        PaintCanvas backend = TransformedPaintCanvas.backend(canvas);
        if (!backend.supportsTransforms()) {
            throw new IllegalStateException("Scaled text requires PaintCanvas.supportsTransforms()");
        }
        return backend;
    }
}
