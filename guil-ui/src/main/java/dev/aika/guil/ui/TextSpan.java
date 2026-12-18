package dev.aika.guil.ui;

import java.util.Objects;

/** A styled run of text. Hosts select the first supported name in the comma-separated font family list. */
public record TextSpan(
    String text,
    Integer color,
    int fontWeight,
    boolean italic,
    boolean underline,
    boolean strikethrough,
    String fontFamily
) {
    public TextSpan {
        Objects.requireNonNull(text, "text must not be null");
        if (fontWeight < 1 || fontWeight > 1000) throw new IllegalArgumentException("Weight outside 1..1000");
    }

    public TextSpan(String text, Integer color, boolean bold, boolean italic, boolean underline, boolean strikethrough) {
        this(text, color, bold ? 700 : 400, italic, underline, strikethrough, null);
    }

    public boolean bold() { return fontWeight >= 600; }

    public static TextSpan of(String text) {
        return new TextSpan(text, null, false, false, false, false);
    }

    public static TextSpan colored(String text, int argb) {
        return new TextSpan(text, argb, false, false, false, false);
    }

    public TextSpan withColor(Integer argb) {
        return new TextSpan(text, argb, fontWeight, italic, underline, strikethrough, fontFamily);
    }

    public TextSpan withBold(boolean bold) { return withFontWeight(bold ? 700 : 400); }

    public TextSpan withFontWeight(int weight) {
        return new TextSpan(text, color, weight, italic, underline, strikethrough, fontFamily);
    }

    public TextSpan withFontFamily(String family) {
        return new TextSpan(text, color, fontWeight, italic, underline, strikethrough, family);
    }

    public TextSpan withItalic(boolean italic) {
        return new TextSpan(text, color, fontWeight, italic, underline, strikethrough, fontFamily);
    }

    public TextSpan withUnderline(boolean underline) {
        return new TextSpan(text, color, fontWeight, italic, underline, strikethrough, fontFamily);
    }

    public TextSpan withStrikethrough(boolean strikethrough) {
        return new TextSpan(text, color, fontWeight, italic, underline, strikethrough, fontFamily);
    }

    boolean isPlain() {
        return color == null && fontWeight == 400 && fontFamily == null && !italic && !underline && !strikethrough;
    }

    TextSpan withText(String next) {
        return text.equals(next) ? this : new TextSpan(next, color, fontWeight, italic, underline, strikethrough, fontFamily);
    }
}
