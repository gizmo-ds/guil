package dev.aika.guil.ui;

import dev.aika.guil.Align;
import dev.aika.guil.BoxSizing;
import dev.aika.guil.Contain;
import dev.aika.guil.Direction;
import dev.aika.guil.Display;
import dev.aika.guil.FlexDirection;
import dev.aika.guil.FlexWrap;
import dev.aika.guil.Justify;
import dev.aika.guil.Length;
import dev.aika.guil.Overflow;
import dev.aika.guil.Position;
import dev.aika.guil.Track;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.regex.Pattern;

/** Parses CSS-like declarations into edits to GUIL styles. */
public final class CssParser {
    private static final Pattern PROPERTY_NAME = Pattern.compile("[a-zA-Z_-][a-zA-Z0-9_-]*");
    private static final Pattern NUMBER = Pattern.compile("[+-]?(?:[0-9]+|[0-9]*\\.[0-9]+)(?:[eE][+-]?[0-9]+)?");
    private static final Pattern CALC_TERM = Pattern.compile("(" + NUMBER + ")(px|%)");
    private static final Object INHERIT = new Object();

    private final Map<String, Function<String, Consumer<UiStyle.Builder>>> properties = new HashMap<>();

    /** Creates a parser with the built-in layout and color properties. */
    public CssParser() { }

    /**
     * Registers a custom property stored in {@link UiStyle} under its lower-case name
     * (or exact name for {@code --*} custom properties). Decoded values should be immutable.
     */
    public <T> CssParser register(String name, Function<String, T> decoder) {
        Objects.requireNonNull(decoder, "decoder must not be null");
        String property = propertyName(Objects.requireNonNull(name, "name must not be null"));
        return register(name, value -> {
            T decoded = decoder.apply(value);
            if (decoded == null) throw new IllegalArgumentException("Decoded property must not be null");
            return decoded;
        }, (style, decoded) -> style.property(property, decoded));
    }

    /** Registers a property whose decoder runs at parse time and whose setter mutates {@link UiStyle.Builder} when applied. */
    public <T> CssParser register(String name, Function<String, T> decoder, BiConsumer<UiStyle.Builder, T> setter) {
        if (!PROPERTY_NAME.matcher(Objects.requireNonNull(name, "name must not be null")).matches()) {
            throw new IllegalArgumentException("Invalid CSS property name: " + name);
        }
        Objects.requireNonNull(decoder, "decoder must not be null");
        Objects.requireNonNull(setter, "setter must not be null");
        properties.put(propertyName(name), value -> {
            T decoded = decoder.apply(value);
            return style -> setter.accept(style, decoded);
        });
        return this;
    }

    /** Parses an inline declaration list into a reusable edit for {@link UiNode#style(Consumer)}. */
    public Consumer<UiStyle.Builder> parseDeclarations(String css) {
        List<Consumer<UiStyle.Builder>> declarations = readDeclarations(new CssSource(css), false);
        return style -> {
            for (int i = 0; i < declarations.size(); i++) declarations.get(i).accept(style);
        };
    }

    /** Parses a stylesheet containing multiple rules and simple selectors. */
    public CssStyleSheet parse(String css) {
        return CssStyleSheet.parse(this, new CssSource(css));
    }

    /** Reads and parses a UTF-8 stylesheet file. */
    public CssStyleSheet parse(Path file) throws IOException {
        return parse(Files.readString(file, StandardCharsets.UTF_8));
    }

    /** Decodes short and long hex colors with optional trailing alpha, or {@code transparent}, as ARGB. */
    public static int parseColor(String value) {
        return color(value.strip());
    }

    /** Decodes a length, a linear {@code calc()} expression, or a box sizing keyword. */
    public static Length parseLength(String value) {
        return dimension(value.strip());
    }

    List<Consumer<UiStyle.Builder>> readDeclarations(CssSource source, boolean inRule) {
        List<Consumer<UiStyle.Builder>> declarations = new ArrayList<>();
        while (true) {
            source.skipTrivia();
            if (inRule && source.take('}')) return List.copyOf(declarations);
            if (source.atEnd()) {
                if (inRule) throw source.error("Expected '}' to close rule");
                return List.copyOf(declarations);
            }
            if (source.take(';')) continue;

            String location = source.location();
            String property = source.readUntil(":;{}");
            if (!PROPERTY_NAME.matcher(property).matches() || !source.take(':')) {
                throw new IllegalArgumentException("Expected a property name followed by ':'" + location);
            }
            String value = source.readUntil(";{}");
            if (source.take('{') || (!inRule && source.take('}'))) throw source.error("Unexpected brace in declaration");
            String norm = propertyName(property);
            var custom = properties.get(norm);
            if (custom == null && !isBuiltIn(norm)) {
                throw new IllegalArgumentException("Unknown CSS property '" + property + "'" + location);
            }
            if (value.isEmpty()) throw new IllegalArgumentException("Missing value for '" + property + "'" + location);
            try {
                if (custom != null) {
                    declarations.add(custom.apply(value));
                } else {
                    Object decoded = decodeBuiltIn(norm, value);
                    applyBuiltIn(UiStyle.builder(), norm, decoded);
                    declarations.add(style -> applyBuiltIn(style, norm, decoded));
                }
            } catch (IllegalArgumentException err) {
                throw new IllegalArgumentException("Invalid value for '" + property + "'" + location + ": " + err.getMessage(), err);
            }
            source.take(';');
        }
    }

    private static String propertyName(String name) {
        return name.startsWith("--") ? name : name.toLowerCase(Locale.ROOT);
    }

    // ---- Built-in CSS properties ----

    private static boolean isBuiltIn(String p) {
        return switch (p) {
            case "display", "direction", "position", "box-sizing", "contain",
                 "width", "height", "min-width", "min-height", "max-width", "max-height",
                 "top", "right", "bottom", "left", "inset",
                 "margin", "margin-top", "margin-right", "margin-bottom", "margin-left",
                 "padding", "padding-top", "padding-right", "padding-bottom", "padding-left",
                 "gap", "row-gap", "column-gap",
                 "flex-direction", "flex-wrap", "flex-line-count", "flex-basis", "flex-grow", "flex-shrink",
                 "align-items", "align-self", "align-content",
                 "justify-items", "justify-self", "justify-content",
                 "overflow", "overflow-x", "overflow-y",
                 "grid-template-columns", "grid-template-rows",
                 "border-width", "border-color", "focus-outline-color",
                 "hover-background-color", "pressed-background-color",
                 "disabled-background-color", "disabled-text-color",
                 "background-color", "color", "text-shadow", "clip" -> true;
            default -> false;
        };
    }

    private static Object decodeBuiltIn(String p, String value) {
        return switch (p) {
            case "display" -> keyword(Display.class, value);
            case "direction" -> keyword(Direction.class, value);
            case "position" -> keyword(Position.class, value);
            case "contain" -> contain(value);
            case "box-sizing" -> keyword(BoxSizing.class, value);
            case "flex-direction" -> keyword(FlexDirection.class, value);
            case "flex-wrap" -> switch (value.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ")) {
                case "nowrap" -> FlexWrap.NO_WRAP;
                case "balance", "wrap balance", "balance wrap" -> FlexWrap.BALANCE;
                case "wrap-reverse balance", "balance wrap-reverse" -> FlexWrap.BALANCE_REVERSE;
                default -> keyword(FlexWrap.class, value);
            };
            case "flex-line-count" -> Integer.parseInt(value);
            case "align-items", "align-self", "justify-items", "justify-self" ->
                value.equalsIgnoreCase("normal") ? Align.AUTO : keyword(Align.class, value);
            case "align-content", "justify-content" -> value.equalsIgnoreCase("normal") ? Justify.AUTO : keyword(Justify.class, value);
            case "overflow-x", "overflow-y" -> keyword(Overflow.class, value);
            case "overflow" -> overflow(value);
            case "width", "height", "flex-basis" -> dimension(value);
            case "min-width", "min-height", "max-width", "max-height",
                 "top", "right", "bottom", "left",
                 "margin-top", "margin-right", "margin-bottom", "margin-left",
                 "padding-top", "padding-right", "padding-bottom", "padding-left",
                 "row-gap", "column-gap" -> length(value);
            case "inset", "margin", "padding", "border-width" -> edges(value);
            case "gap" -> lengths(value, 2);
            case "flex-grow", "flex-shrink" -> number(value);
            case "grid-template-columns", "grid-template-rows" -> tracks(value);
            case "border-color", "focus-outline-color", "hover-background-color",
                 "pressed-background-color", "disabled-background-color",
                 "disabled-text-color", "background-color" -> color(value);
            case "color" -> value.equalsIgnoreCase("inherit") ? INHERIT : color(value);
            case "text-shadow" -> value.equalsIgnoreCase("inherit") ? INHERIT : bool(value);
            case "clip" -> bool(value);
            default -> throw new IllegalStateException(p);
        };
    }

    private static void applyBuiltIn(UiStyle.Builder s, String p, Object v) {
        switch (p) {
            case "display" -> s.display((Display) v);
            case "direction" -> s.direction((Direction) v);
            case "position" -> s.position((Position) v);
            case "contain" -> s.contain((Contain) v);
            case "box-sizing" -> s.boxSizing((BoxSizing) v);
            case "width" -> s.width((Length) v);
            case "height" -> s.height((Length) v);
            case "min-width" -> s.minWidth((Length) v);
            case "min-height" -> s.minHeight((Length) v);
            case "max-width" -> s.maxWidth((Length) v);
            case "max-height" -> s.maxHeight((Length) v);
            case "top" -> s.top((Length) v);
            case "right" -> s.right((Length) v);
            case "bottom" -> s.bottom((Length) v);
            case "left" -> s.left((Length) v);
            case "inset" -> { Length[] e = (Length[]) v; s.inset(e[0], e[1], e[2], e[3]); }
            case "margin" -> { Length[] e = (Length[]) v; s.margin(e[0], e[1], e[2], e[3]); }
            case "margin-top" -> s.marginTop((Length) v);
            case "margin-right" -> s.marginRight((Length) v);
            case "margin-bottom" -> s.marginBottom((Length) v);
            case "margin-left" -> s.marginLeft((Length) v);
            case "padding" -> { Length[] e = (Length[]) v; s.padding(e[0], e[1], e[2], e[3]); }
            case "padding-top" -> s.paddingTop((Length) v);
            case "padding-right" -> s.paddingRight((Length) v);
            case "padding-bottom" -> s.paddingBottom((Length) v);
            case "padding-left" -> s.paddingLeft((Length) v);
            case "gap" -> { Length[] g = (Length[]) v; s.gap(g.length == 1 ? g[0] : g[1], g[0]); }
            case "row-gap" -> s.gapY((Length) v);
            case "column-gap" -> s.gapX((Length) v);
            case "flex-direction" -> s.flexDirection((FlexDirection) v);
            case "flex-wrap" -> s.flexWrap((FlexWrap) v);
            case "flex-line-count" -> s.flexLineCount((Integer) v);
            case "flex-basis" -> s.flexBasis((Length) v);
            case "flex-grow" -> s.flexGrow((Float) v);
            case "flex-shrink" -> s.flexShrink((Float) v);
            case "align-items" -> s.alignItems((Align) v);
            case "align-self" -> s.alignSelf((Align) v);
            case "align-content" -> s.alignContent((Justify) v);
            case "justify-items" -> s.justifyItems((Align) v);
            case "justify-self" -> s.justifySelf((Align) v);
            case "justify-content" -> s.justifyContent((Justify) v);
            case "overflow" -> { Overflow[] o = (Overflow[]) v; s.overflow(o[0], o.length == 1 ? o[0] : o[1]); }
            case "overflow-x" -> s.overflowX((Overflow) v);
            case "overflow-y" -> s.overflowY((Overflow) v);
            case "grid-template-columns" -> s.columnTracks((Track[]) v);
            case "grid-template-rows" -> s.rowTracks((Track[]) v);
            case "border-width" -> { Length[] e = (Length[]) v; s.border(e[0], e[1], e[2], e[3]); }
            case "border-color" -> s.borderColor((Integer) v);
            case "focus-outline-color" -> s.focusOutlineColor((Integer) v);
            case "hover-background-color" -> s.hoverBackgroundColor((Integer) v);
            case "pressed-background-color" -> s.pressedBackgroundColor((Integer) v);
            case "disabled-background-color" -> s.disabledBackgroundColor((Integer) v);
            case "disabled-text-color" -> s.disabledTextColor((Integer) v);
            case "background-color" -> s.backgroundColor((Integer) v);
            case "color" -> { if (v == INHERIT) s.inheritTextColor(); else s.textColor((Integer) v); }
            case "text-shadow" -> { if (v == INHERIT) s.inheritTextShadow(); else s.textShadow((Boolean) v); }
            case "clip" -> s.clip((Boolean) v);
        }
    }

    private static <T extends Enum<T>> T keyword(Class<T> type, String value) {
        return Enum.valueOf(type, value.replace('-', '_').replace(' ', '_').toUpperCase(Locale.ROOT));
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

    private static Contain contain(String value) {
        Set<String> keywords = Set.of(value.toLowerCase(Locale.ROOT).split("\\s+"));
        if (keywords.size() == 1 && keywords.contains("content")) return Contain.CONTENT;
        if (keywords.size() == 1 && keywords.contains("none")) return Contain.NONE;
        if (!Set.of("layout", "paint", "style").containsAll(keywords)) {
            throw new IllegalArgumentException("Unsupported containment: " + value);
        }
        if (!keywords.contains("layout")) return keywords.contains("paint") ? Contain.PAINT : Contain.NONE;
        return keywords.contains("paint") ? Contain.CONTENT : Contain.LAYOUT;
    }

    private static Length length(String value) {
        String unit = value.toLowerCase(Locale.ROOT);
        if (unit.equals("auto")) return Length.AUTO;
        if (unit.startsWith("calc(") && unit.endsWith(")")) return calc(unit);
        if (unit.endsWith("px")) return Length.px(number(unit.substring(0, unit.length() - 2)));
        if (unit.endsWith("%")) return Length.percent(number(unit.substring(0, unit.length() - 1)));
        if (NUMBER.matcher(unit).matches() && number(unit) == 0) return Length.ZERO;
        throw new IllegalArgumentException("Expected a length in px or %: " + value);
    }

    private static Length calc(String value) {
        String[] tokens = value.substring(5, value.length() - 1).strip().split("\\s+");
        if (tokens.length % 2 == 0) throw new IllegalArgumentException("Invalid linear calc(): " + value);
        float pixels = 0.0f;
        float percent = 0.0f;
        for (int i = 0; i < tokens.length; i += 2) {
            var term = CALC_TERM.matcher(tokens[i]);
            if (!term.matches()) throw new IllegalArgumentException("Invalid calc() term: " + tokens[i]);
            float amount = number(term.group(1));
            if (i > 0) {
                amount = switch (tokens[i - 1]) {
                    case "+" -> amount;
                    case "-" -> -amount;
                    default -> throw new IllegalArgumentException("Expected '+' or '-' in calc(): " + value);
                };
            }
            if (term.group(2).equals("px")) pixels += amount;
            else percent += amount;
        }
        return Length.calc(pixels, percent);
    }

    private static Length dimension(String value) {
        String unit = value.toLowerCase(Locale.ROOT);
        return switch (unit) {
            case "min-content" -> Length.minContent();
            case "max-content" -> Length.maxContent();
            case "fit-content" -> Length.fitContent();
            case "stretch" -> Length.stretch();
            case "content" -> Length.content();
            default -> unit.startsWith("fit-content(") && unit.endsWith(")")
                ? Length.fitContent(length(unit.substring(12, unit.length() - 1).strip()))
                : length(value);
        };
    }

    private static Length[] lengths(String value, int max) {
        List<String> parts = splitValues(value);
        if (parts.isEmpty() || parts.size() > max) throw new IllegalArgumentException("Expected one to " + max + " lengths");
        Length[] out = new Length[parts.size()];
        for (int i = 0; i < parts.size(); i++) out[i] = length(parts.get(i));
        return out;
    }

    private static Overflow[] overflow(String value) {
        String[] parts = value.split("\\s+");
        if (parts.length > 2) throw new IllegalArgumentException("Expected up to two overflow values");
        Overflow[] out = new Overflow[parts.length];
        for (int i = 0; i < parts.length; i++) out[i] = keyword(Overflow.class, parts[i]);
        return out;
    }

    private static Length[] edges(String value) {
        Length[] e = lengths(value, 4);
        Length top = e[0];
        Length right = e.length >= 2 ? e[1] : top;
        Length bottom = e.length >= 3 ? e[2] : top;
        Length left = e.length == 4 ? e[3] : right;
        return new Length[]{top, right, bottom, left};
    }

    private static Track[] tracks(String value) {
        if (value.equalsIgnoreCase("none")) return new Track[0];
        List<String> parts = splitValues(value);
        if (parts.isEmpty()) throw new IllegalArgumentException("Expected a grid track list");
        Track[] out = new Track[parts.size()];
        for (int i = 0; i < parts.size(); i++) {
            String token = parts.get(i).toLowerCase(Locale.ROOT);
            if (token.endsWith("fr")) out[i] = Track.fr(number(token.substring(0, token.length() - 2)));
            else if (token.equals("auto")) out[i] = Track.auto();
            else if (token.equals("min-content")) out[i] = Track.minContent();
            else if (token.equals("max-content")) out[i] = Track.maxContent();
            else if (token.startsWith("fit-content(") && token.endsWith(")")) {
                out[i] = Track.fitContent(length(token.substring(12, token.length() - 1).strip()));
            }
            else {
                Length size = length(token);
                if (size.isPercent()) out[i] = Track.percent(size.percent());
                else if (size.isPx()) out[i] = Track.px(size.pixels());
                else throw new IllegalArgumentException("Unsupported grid track size: " + token);
            }
        }
        return out;
    }

    private static List<String> splitValues(String value) {
        CssSource source = new CssSource(value);
        List<String> parts = new ArrayList<>();
        source.skipTrivia();
        while (!source.atEnd()) {
            parts.add(source.readUntil(" \t\r\n\f"));
            source.skipTrivia();
        }
        return parts;
    }

    private static int color(String value) {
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
        if (digits.length() == 6) return 0xff000000 | HexFormat.fromHexDigits(digits);
        if (digits.length() == 8) return Integer.rotateRight(HexFormat.fromHexDigits(digits), 8);
        throw new IllegalArgumentException("Expected 3, 4, 6, or 8 hex digits: " + value);
    }
}
