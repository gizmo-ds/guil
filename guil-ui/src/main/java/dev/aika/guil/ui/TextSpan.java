package dev.aika.guil.ui;

import java.util.Objects;

/** A styled run of text inside a {@link RichText}. */
public record TextSpan(
    String text,
    Integer color,
    boolean bold,
    boolean italic,
    boolean underline,
    boolean strikethrough
) {
    public TextSpan {
        Objects.requireNonNull(text, "text must not be null");
    }

    public static TextSpan of(String text) {
        return new TextSpan(text, null, false, false, false, false);
    }

    public static TextSpan colored(String text, int argb) {
        return new TextSpan(text, argb, false, false, false, false);
    }

    public TextSpan withColor(Integer argb) {
        return new TextSpan(text, argb, bold, italic, underline, strikethrough);
    }

    public TextSpan withBold(boolean bold) {
        return new TextSpan(text, color, bold, italic, underline, strikethrough);
    }

    public TextSpan withItalic(boolean italic) {
        return new TextSpan(text, color, bold, italic, underline, strikethrough);
    }

    public TextSpan withUnderline(boolean underline) {
        return new TextSpan(text, color, bold, italic, underline, strikethrough);
    }

    public TextSpan withStrikethrough(boolean strikethrough) {
        return new TextSpan(text, color, bold, italic, underline, strikethrough);
    }

    boolean isPlain() {
        return color == null && !bold && !italic && !underline && !strikethrough;
    }

    TextSpan withText(String next) {
        return new TextSpan(next, color, bold, italic, underline, strikethrough);
    }
}
