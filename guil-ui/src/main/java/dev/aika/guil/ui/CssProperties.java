package dev.aika.guil.ui;

import dev.aika.guil.Align;
import dev.aika.guil.BoxSizing;
import dev.aika.guil.Direction;
import dev.aika.guil.Display;
import dev.aika.guil.FlexDirection;
import dev.aika.guil.FlexWrap;
import dev.aika.guil.Justify;
import dev.aika.guil.Length;
import dev.aika.guil.Overflow;
import dev.aika.guil.Position;
import dev.aika.guil.Track;

import java.util.Arrays;
import java.util.HexFormat;
import java.util.Locale;
import java.util.function.Function;
import java.util.regex.Pattern;

final class CssProperties {
    private static final Pattern NUMBER = Pattern.compile("[+-]?(?:[0-9]+|[0-9]*\\.[0-9]+)(?:[eE][+-]?[0-9]+)?");

    private CssProperties() { }

    static void registerDefaults(CssParser css) {
        css.registerBuiltIn("display", keyword(Display.class), UiStyle.Builder::display);
        css.registerBuiltIn("direction", keyword(Direction.class), UiStyle.Builder::direction);
        css.registerBuiltIn("position", keyword(Position.class), UiStyle.Builder::position);
        css.registerBuiltIn("box-sizing", keyword(BoxSizing.class), UiStyle.Builder::boxSizing);
        css.registerBuiltIn("width", CssProperties::length, UiStyle.Builder::width);
        css.registerBuiltIn("height", CssProperties::length, UiStyle.Builder::height);
        css.registerBuiltIn("min-width", CssProperties::length, UiStyle.Builder::minWidth);
        css.registerBuiltIn("min-height", CssProperties::length, UiStyle.Builder::minHeight);
        css.registerBuiltIn("max-width", CssProperties::length, UiStyle.Builder::maxWidth);
        css.registerBuiltIn("max-height", CssProperties::length, UiStyle.Builder::maxHeight);
        css.registerBuiltIn("top", CssProperties::length, UiStyle.Builder::top);
        css.registerBuiltIn("right", CssProperties::length, UiStyle.Builder::right);
        css.registerBuiltIn("bottom", CssProperties::length, UiStyle.Builder::bottom);
        css.registerBuiltIn("left", CssProperties::length, UiStyle.Builder::left);
        css.registerBuiltIn("inset", CssProperties::edges,
            (style, edge) -> style.inset(edge.top(), edge.right(), edge.bottom(), edge.left()));

        css.registerBuiltIn("margin", CssProperties::edges,
            (style, edge) -> style.margin(edge.top(), edge.right(), edge.bottom(), edge.left()));
        css.registerBuiltIn("margin-top", CssProperties::length, UiStyle.Builder::marginTop);
        css.registerBuiltIn("margin-right", CssProperties::length, UiStyle.Builder::marginRight);
        css.registerBuiltIn("margin-bottom", CssProperties::length, UiStyle.Builder::marginBottom);
        css.registerBuiltIn("margin-left", CssProperties::length, UiStyle.Builder::marginLeft);

        css.registerBuiltIn("padding", CssProperties::edges,
            (style, edge) -> style.padding(edge.top(), edge.right(), edge.bottom(), edge.left()));
        css.registerBuiltIn("padding-top", CssProperties::length, UiStyle.Builder::paddingTop);
        css.registerBuiltIn("padding-right", CssProperties::length, UiStyle.Builder::paddingRight);
        css.registerBuiltIn("padding-bottom", CssProperties::length, UiStyle.Builder::paddingBottom);
        css.registerBuiltIn("padding-left", CssProperties::length, UiStyle.Builder::paddingLeft);

        css.registerBuiltIn("gap", value -> lengths(value, 2), (style, gaps) -> {
            Length row = gaps[0];
            Length column = gaps.length == 1 ? row : gaps[1];
            style.gap(column, row);
        });
        css.registerBuiltIn("row-gap", CssProperties::length, UiStyle.Builder::gapY);
        css.registerBuiltIn("column-gap", CssProperties::length, UiStyle.Builder::gapX);
        css.registerBuiltIn("flex-direction", keyword(FlexDirection.class), UiStyle.Builder::flexDirection);
        css.registerBuiltIn("flex-wrap", value -> value.equalsIgnoreCase("nowrap")
            ? FlexWrap.NO_WRAP : keyword(FlexWrap.class).apply(value), UiStyle.Builder::flexWrap);
        css.registerBuiltIn("flex-basis", CssProperties::length, UiStyle.Builder::flexBasis);
        css.registerBuiltIn("flex-grow", CssProperties::number, UiStyle.Builder::flexGrow);
        css.registerBuiltIn("flex-shrink", CssProperties::number, UiStyle.Builder::flexShrink);
        css.registerBuiltIn("align-items", keyword(Align.class), UiStyle.Builder::alignItems);
        css.registerBuiltIn("align-self", keyword(Align.class), UiStyle.Builder::alignSelf);
        css.registerBuiltIn("align-content", keyword(Justify.class), UiStyle.Builder::alignContent);
        css.registerBuiltIn("justify-items", keyword(Align.class), UiStyle.Builder::justifyItems);
        css.registerBuiltIn("justify-self", keyword(Align.class), UiStyle.Builder::justifySelf);
        css.registerBuiltIn("justify-content", keyword(Justify.class), UiStyle.Builder::justifyContent);

        css.registerBuiltIn("overflow", CssProperties::overflow, (style, values) -> {
            Overflow x = values[0];
            Overflow y = values.length == 1 ? x : values[1];
            style.overflow(x, y);
        });
        css.registerBuiltIn("overflow-x", keyword(Overflow.class), UiStyle.Builder::overflowX);
        css.registerBuiltIn("overflow-y", keyword(Overflow.class), UiStyle.Builder::overflowY);

        css.registerBuiltIn("grid-template-columns", CssProperties::tracks, UiStyle.Builder::columnTracks);
        css.registerBuiltIn("grid-template-rows", CssProperties::tracks, UiStyle.Builder::rowTracks);

        css.registerBuiltIn("border-width", CssProperties::edges,
            (style, edge) -> style.border(edge.top(), edge.right(), edge.bottom(), edge.left()));
        css.registerBuiltIn("border-color", CssProperties::color, UiStyle.Builder::borderColor);
        css.registerBuiltIn("focus-outline-color", CssProperties::color, UiStyle.Builder::focusOutlineColor);
        css.registerBuiltIn("hover-background-color", CssProperties::color, UiStyle.Builder::hoverBackgroundColor);
        css.registerBuiltIn("pressed-background-color", CssProperties::color, UiStyle.Builder::pressedBackgroundColor);
        css.registerBuiltIn("disabled-background-color", CssProperties::color, UiStyle.Builder::disabledBackgroundColor);
        css.registerBuiltIn("disabled-text-color", CssProperties::color, UiStyle.Builder::disabledTextColor);
        css.registerBuiltIn("background-color", CssProperties::color, UiStyle.Builder::backgroundColor);
        css.registerBuiltIn("color", value -> value.equalsIgnoreCase("inherit") ? null : color(value), (style, argb) -> {
            if (argb == null) style.inheritTextColor();
            else style.textColor(argb);
        });
        css.registerBuiltIn("text-shadow", value -> value.equalsIgnoreCase("inherit") ? null : bool(value),
            (style, shadow) -> {
                if (shadow == null) style.inheritTextShadow();
                else style.textShadow(shadow);
            });
        css.registerBuiltIn("clip", CssProperties::bool, UiStyle.Builder::clip);
    }

    private static <T extends Enum<T>> Function<String, T> keyword(Class<T> type) {
        return value -> Enum.valueOf(type, value.replace('-', '_').replace(' ', '_').toUpperCase(Locale.ROOT));
    }

    private static float number(String value) {
        if (!NUMBER.matcher(value).matches()) throw new IllegalArgumentException("Expected a number: " + value);
        float number = Float.parseFloat(value);
        if (!Float.isFinite(number)) throw new IllegalArgumentException("Expected a finite number: " + value);
        return number;
    }

    private static boolean bool(String value) {
        if (value.equalsIgnoreCase("true")) return true;
        if (value.equalsIgnoreCase("false")) return false;
        throw new IllegalArgumentException("Expected true or false: " + value);
    }

    static Length length(String value) {
        String unit = value.toLowerCase(Locale.ROOT);
        if (unit.equals("auto")) return Length.AUTO;
        if (unit.endsWith("px")) return Length.px(number(unit.substring(0, unit.length() - 2)));
        if (unit.endsWith("%")) return Length.percent(number(unit.substring(0, unit.length() - 1)));
        if (NUMBER.matcher(unit).matches() && number(unit) == 0) return Length.ZERO;
        throw new IllegalArgumentException("Expected a length in px or %: " + value);
    }

    private static Length[] lengths(String value, int max) {
        String[] parts = value.split("\\s+");
        if (parts.length > max) throw new IllegalArgumentException("Expected up to " + max + " lengths");
        return Arrays.stream(parts).map(CssProperties::length).toArray(Length[]::new);
    }

    private static Overflow[] overflow(String value) {
        String[] parts = value.split("\\s+");
        if (parts.length > 2) throw new IllegalArgumentException("Expected up to two overflow values");
        return Arrays.stream(parts).map(keyword(Overflow.class)).toArray(Overflow[]::new);
    }

    private static BoxEdges edges(String value) {
        Length[] edges = lengths(value, 4);
        Length top = edges[0];
        Length right = edges.length >= 2 ? edges[1] : top;
        Length bottom = edges.length >= 3 ? edges[2] : top;
        Length left = edges.length == 4 ? edges[3] : right;
        return new BoxEdges(top, right, bottom, left);
    }

    private static Track[] tracks(String value) {
        if (value.equalsIgnoreCase("none")) return new Track[0];
        return Arrays.stream(value.split("\\s+")).map(CssProperties::track).toArray(Track[]::new);
    }

    private static Track track(String value) {
        String token = value.toLowerCase(Locale.ROOT);
        if (token.endsWith("fr")) return Track.fr(number(token.substring(0, token.length() - 2)));
        return switch (token) {
            case "auto" -> Track.auto();
            case "min-content" -> Track.minContent();
            case "max-content" -> Track.maxContent();
            default -> {
                Length size = length(token);
                yield size.isPercent() ? Track.percent(size.percent()) : Track.px(size.pixels());
            }
        };
    }

    static int color(String value) {
        if (value.equalsIgnoreCase("transparent")) return 0;
        if (!value.startsWith("#")) throw new IllegalArgumentException("Expected a hex color or transparent: " + value);
        String digits = value.substring(1);
        if (digits.length() == 3 || digits.length() == 4) {
            StringBuilder expanded = new StringBuilder(8);
            for (int i = 0; i < digits.length(); i++) {
                char digit = digits.charAt(i);
                expanded.append(digit).append(digit);
            }
            digits = expanded.toString();
        }
        return switch (digits.length()) {
            case 6 -> 0xff000000 | HexFormat.fromHexDigits(digits);
            case 8 -> Integer.rotateRight(HexFormat.fromHexDigits(digits), 8);
            default -> throw new IllegalArgumentException("Expected 3, 4, 6, or 8 hex digits: " + value);
        };
    }

    private record BoxEdges(Length top, Length right, Length bottom, Length left) { }
}
