package dev.aika.guil.ui;

/** A transformed source run. Relative scale multiplies the enclosing text's font scale. */
public record ResolvedRun(int sourceIndex, TextSpan span, ComputedStyle style, float relativeScale) {
    public String text() { return span.text(); }
}
