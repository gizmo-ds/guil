package dev.aika.guil.ui;

/** A visual selection interval in logical pixels from the physical left edge of a line. */
public record TextSelectionRange(float left, float right) {
    public TextSelectionRange {
        if (!Float.isFinite(left) || !Float.isFinite(right) || left > right) {
            throw new IllegalArgumentException("Selection edges must be finite and ordered");
        }
    }
}
