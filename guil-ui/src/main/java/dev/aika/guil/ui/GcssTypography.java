package dev.aika.guil.ui;

import dev.aika.guil.Length;
import dev.aika.guil.Size;
import dev.aika.guil.TextAlign;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/** GCSS text values shared by retained labels, native text and editable controls. */
final class GcssTypography {
    private static final List<String> FONT = List.of("font-style", "font-weight", "font-size", "line-height", "font-family");
    private static final List<String> DECORATION = List.of("text-decoration-line", "text-decoration-style",
        "text-decoration-color", "text-decoration-thickness");
    private static final String[] PROPERTIES = {"font-style", "font-weight", "font-size", "line-height", "font-family",
        "letter-spacing", "white-space", "text-transform", "overflow-wrap", "text-overflow", "text-align"};
    private static final Pattern NUMBER = Pattern.compile("[+]?(?:[0-9]*\\.)?[0-9]+(?:[eE][-+]?[0-9]+)?");
    private record LineHeight(float value, boolean relative) { }
    record Shadow(float x, float y, float blur, Integer color) { }
    record Shadows(List<Shadow> layers) { }

    private GcssTypography() { }

    static boolean changed(UiStyle before, UiStyle after) {
        if (before == after) return false;
        for (String key : PROPERTIES) {
            if (!Objects.equals(before.property(key, Object.class), after.property(key, Object.class))) return true;
        }
        return false;
    }

    static boolean supports(String name) {
        return switch (name) {
            case "font", "font-style", "font-weight", "font-size", "line-height", "font-family", "letter-spacing",
                 "text-decoration", "text-decoration-line", "text-decoration-style", "text-decoration-color",
                 "text-decoration-thickness", "white-space", "text-transform", "text-shadow", "overflow-wrap",
                 "text-overflow", "text-align" -> true;
            default -> false;
        };
    }

    static List<String> longhands(String name) {
        return switch (name) {
            case "font" -> FONT;
            case "text-decoration" -> DECORATION;
            default -> null;
        };
    }

    static void decode(String name, String value, UiStyle.Builder builder) {
        String lower = value.toLowerCase(Locale.ROOT);
        switch (name) {
            case "font" -> font(value, builder);
            case "font-size" -> builder.property(name, size(lower));
            case "font-weight" -> builder.property(name, weight(lower));
            case "font-style" -> builder.property(name, keyword(lower, "normal", "italic", "oblique"));
            case "font-family" -> builder.property(name, family(value));
            case "line-height" -> builder.property(name, lineHeight(lower));
            case "letter-spacing" -> builder.property(name, lower.equals("normal") ? 0f : length(lower, false));
            case "white-space" -> builder.property(name, keyword(lower, "normal", "nowrap", "pre", "pre-wrap", "pre-line", "break-spaces"));
            case "text-transform" -> builder.property(name, keyword(lower, "none", "uppercase", "lowercase", "capitalize"));
            case "overflow-wrap" -> builder.property(name, keyword(lower, "normal", "break-word", "anywhere"));
            case "text-overflow" -> builder.property(name, keyword(lower, "clip", "ellipsis"));
            case "text-decoration", "text-decoration-line" -> decoration(lower, name.equals("text-decoration"), builder);
            case "text-decoration-style" -> builder.property(name, keyword(lower, "solid", "double", "dotted", "dashed", "wavy"));
            case "text-decoration-color" -> builder.property(name, lower.equals("currentcolor") ? "currentcolor" : GcssParser.parseColor(lower));
            case "text-decoration-thickness" -> builder.property(name, thickness(lower));
            case "text-shadow" -> builder.textShadow(false).property(name, shadows(lower));
            case "text-align" -> {
                switch (lower) {
                    case "-webkit-left" -> builder.textAlign(TextAlign.LEGACY_LEFT);
                    case "-webkit-center" -> builder.textAlign(TextAlign.LEGACY_CENTER);
                    case "-webkit-right" -> builder.textAlign(TextAlign.LEGACY_RIGHT);
                    case "auto" -> builder.textAlign(TextAlign.AUTO);
                    default -> builder.property(name, TextHorizontalAlign.valueOf(lower.toUpperCase(Locale.ROOT)));
                }
            }
            default -> throw invalid(value);
        }
    }

    private static IllegalArgumentException invalid(String value) {
        return new IllegalArgumentException("Invalid GCSS text value: " + value);
    }

    private static String keyword(String value, String... options) {
        for (String option : options) if (option.equals(value)) return option;
        throw invalid(value);
    }

    private static float length(String value, boolean percentage) {
        Length l = GcssParser.parseLength(value);
        if (!l.isPx() && !l.isCalc() && !l.isPercent() || !percentage && l.dependsOnPercentage()) throw invalid(value);
        float pixels = l.resolve(GcssUnits.em());
        if (!Float.isFinite(pixels)) throw invalid(value);
        return pixels;
    }

    private static float nonnegative(float n) {
        if (!Float.isFinite(n) || n < 0) throw invalid(Float.toString(n));
        return n;
    }

    private static float size(String value) {
        return switch (value) {
            case "xx-small" -> 9f;
            case "x-small" -> 10f;
            case "small" -> 13f;
            case "medium" -> 16f;
            case "large" -> 18f;
            case "x-large" -> 24f;
            case "xx-large" -> 32f;
            case "xxx-large" -> 48f;
            case "larger" -> GcssUnits.em() * 1.2f;
            case "smaller" -> GcssUnits.em() / 1.2f;
            default -> nonnegative(length(value, true));
        };
    }

    private static int weight(String value) {
        return switch (value) {
            case "normal" -> 400;
            case "bold", "bolder" -> 700;
            case "lighter" -> 300;
            default -> {
                if (!NUMBER.matcher(value).matches()) throw invalid(value);
                float n = Float.parseFloat(value);
                if (n < 1 || n > 1000) throw invalid(value);
                yield Math.round(n);
            }
        };
    }

    private static boolean familyName(String name) {
        boolean start = true;
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (Character.isWhitespace(c)) start = true;
            else if (c == '-' || c == '_' || c >= 128 || Character.isLetter(c) || !start && Character.isDigit(c)) start = false;
            else return false;
        }
        return !start;
    }

    private static String family(String value) {
        GcssSource source = new GcssSource(value);
        StringBuilder names = new StringBuilder();
        do {
            String name = source.readUntil(",");
            if (name.length() > 2 && (name.startsWith("\"") || name.startsWith("'")) && name.charAt(name.length() - 1) == name.charAt(0)) {
                name = name.substring(1, name.length() - 1);
            } else if (!familyName(name)) throw invalid(value);
            if (!names.isEmpty()) names.append(", ");
            names.append(name);
        } while (source.take(','));
        return names.toString();
    }

    private static LineHeight lineHeight(String value) {
        if (value.equals("normal")) return new LineHeight(1, true);
        if (NUMBER.matcher(value).matches()) return new LineHeight(nonnegative(Float.parseFloat(value)), true);
        return new LineHeight(nonnegative(length(value, true)), false);
    }

    private static void font(String value, UiStyle.Builder builder) {
        GcssSource source = new GcssSource(value);
        String style = null;
        Integer weight = null;
        for (int i = 0; i < 3; i++) {
            source.skipTrivia();
            String token = source.readUntil(" /\t\r\n\f").toLowerCase(Locale.ROOT);
            if (token.equals("normal")) continue;
            if (token.equals("italic") || token.equals("oblique")) {
                if (style != null) throw invalid(value);
                style = token;
            } else if (token.equals("bold") || token.equals("bolder") || token.equals("lighter") || NUMBER.matcher(token).matches() && !token.equals("0")) {
                if (weight != null) throw invalid(value);
                weight = weight(token);
            } else {
                float size = size(token);
                source.skipTrivia();
                String height = "normal";
                if (source.take('/')) {
                    source.skipTrivia();
                    height = source.readUntil(" \t\r\n\f").toLowerCase(Locale.ROOT);
                }
                builder.property("font-size", size).property("font-style", style == null ? "normal" : style)
                    .property("font-weight", weight == null ? 400 : weight).property("line-height", lineHeight(height))
                    .property("font-family", family(source.readUntil("")));
                return;
            }
        }
        throw invalid(value);
    }

    private static float thickness(String value) {
        return value.equals("auto") || value.equals("from-font") ? 1 : nonnegative(length(value, true));
    }

    private static void decoration(String value, boolean shorthand, UiStyle.Builder builder) {
        int lines = 0;
        String style = null, color = null, thickness = null;
        for (String token : GcssParser.splitValues(value)) {
            int bit = switch (token) {
                case "underline" -> 1;
                case "line-through" -> 2;
                case "overline" -> 4;
                case "none" -> 8;
                default -> 0;
            };
            if (bit != 0) {
                if ((lines & bit) != 0) throw invalid(value);
                lines |= bit;
            } else if (!shorthand) throw invalid(value);
            else if (style == null && switch (token) {
                case "solid", "double", "dotted", "dashed", "wavy" -> true;
                default -> false;
            }) style = token;
            else if (thickness == null && (token.equals("auto") || token.equals("from-font") || numeric(token))) thickness = token;
            else if (color == null) color = token;
            else throw invalid(value);
        }
        if (lines > 8 || lines == 0 && !shorthand) throw invalid(value);
        builder.property("text-decoration-line", lines & 7);
        if (shorthand) {
            decode("text-decoration-style", style == null ? "solid" : style, builder);
            decode("text-decoration-color", color == null ? "currentcolor" : color, builder);
            decode("text-decoration-thickness", thickness == null ? "auto" : thickness, builder);
        }
    }

    private static boolean numeric(String token) {
        return Character.isDigit(token.charAt(0)) || ".+-".indexOf(token.charAt(0)) >= 0 || token.startsWith("calc(")
            || token.startsWith("min(") || token.startsWith("max(") || token.startsWith("clamp(");
    }

    private static Shadows shadows(String value) {
        if (value.equals("none")) return new Shadows(List.of());
        GcssSource source = new GcssSource(value);
        List<Shadow> shadows = new ArrayList<>();
        do {
            float[] lengths = new float[3];
            int n = 0;
            String color = null;
            boolean ended = false;
            for (String token : GcssParser.splitValues(source.readUntil(","))) {
                if (numeric(token)) {
                    if (n == 3 || ended) throw invalid(value);
                    lengths[n++] = length(token, false);
                } else if (color == null) {
                    color = token;
                    ended = n > 0;
                } else throw invalid(value);
            }
            if (n < 2) throw invalid(value);
            shadows.add(new Shadow(lengths[0], lengths[1], nonnegative(lengths[2]),
                color == null || color.equals("currentcolor") ? null : GcssParser.parseColor(color)));
        } while (source.take(','));
        return new Shadows(List.copyOf(shadows));
    }

    static float scale(UiStyle style, TextMeasurer measurer) {
        Float size = style.property("font-size", Float.class);
        return size == null ? 1 : size / measurer.lineHeight();
    }

    static float lineHeight(UiStyle style, float natural, float scale) {
        LineHeight height = style.property("line-height", LineHeight.class);
        if (height == null) return natural * scale;
        return height.relative ? natural * scale * height.value : height.value;
    }

    static float spacing(UiStyle style) {
        Float spacing = style.property("letter-spacing", Float.class);
        return spacing == null ? 0 : spacing;
    }

    static boolean wrap(UiStyle style, boolean fallback) {
        String space = style.property("white-space", String.class);
        if (space != null) return !space.equals("nowrap") && !space.equals("pre");
        return fallback || style.property("overflow-wrap", String.class) != null;
    }

    static TextHorizontalAlign align(UiStyle style, TextHorizontalAlign fallback) {
        TextHorizontalAlign align = style.property("text-align", TextHorizontalAlign.class);
        if (align != null) return align;
        return switch (style.layoutStyle().textAlign()) {
            case LEGACY_CENTER -> TextHorizontalAlign.CENTER;
            case LEGACY_LEFT -> TextHorizontalAlign.LEFT;
            case LEGACY_RIGHT -> TextHorizontalAlign.RIGHT;
            default -> fallback;
        };
    }

    static TextSpan span(UiStyle style, TextSpan span) {
        Integer weight = style.property("font-weight", Integer.class);
        String family = style.property("font-family", String.class);
        String fontStyle = style.property("font-style", String.class);
        if (weight == null && family == null && fontStyle == null) return span;
        return new TextSpan(span.text(), span.color(), weight == null || span.fontWeight() != 400 ? span.fontWeight() : weight,
            span.italic() || fontStyle != null && !fontStyle.equals("normal"), span.underline(), span.strikethrough(),
            span.fontFamily() == null ? family : span.fontFamily());
    }

    static String transform(UiStyle style, String text) {
        return transform(style, text, true);
    }

    static String transform(UiStyle style, String text, boolean start) {
        String transform = style.property("text-transform", String.class);
        if (transform == null) return text;
        return switch (transform) {
            case "uppercase" -> text.toUpperCase(Locale.ROOT);
            case "lowercase" -> text.toLowerCase(Locale.ROOT);
            case "capitalize" -> {
                StringBuilder out = new StringBuilder(text.length());
                for (int i = 0; i < text.length();) {
                    int cp = text.codePointAt(i);
                    out.appendCodePoint(start ? Character.toTitleCase(cp) : cp);
                    start = !Character.isLetterOrDigit(cp);
                    i += Character.charCount(cp);
                }
                yield out.toString();
            }
            default -> text;
        };
    }

    static Size measure(TextMeasurer measurer, UiStyle style, TextSpan span, float scale) {
        if (scale == 0) return Size.ZERO;
        float spacing = spacing(style);
        if (spacing == 0) return UiNode.validateSize(measurer.measure(span), "TextMeasurer");
        return GcssTextPaint.measure(measurer, span, spacing / scale);
    }

    static void draw(PaintCanvas canvas, UiStyle style, TextSpan span, int x, int y, int width, int height,
                     int color, boolean shadow, float scale, TextMeasurer measurer) {
        if (scale == 0 || span.text().isEmpty()) return;
        float spacing = spacing(style);
        var glyphs = spacing == 0 ? null : new GcssTextPaint.Glyphs(measurer, span, spacing / scale);
        GcssTextPaint.draw(canvas, style, span, x, y, width, height, color, shadow, scale, glyphs);
    }
}
