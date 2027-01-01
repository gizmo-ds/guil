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

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.regex.Pattern;

import static java.util.Map.entry;

/**
 * Compiles GCSS (GUIL Cascading Style Sheets) for mounted UI nodes and control parts.
 * GCSS supports selected Web CSS features and properties defined by GUIL or the application.
 */
public final class GcssParser {
    private static final Pattern PROPERTY_NAME = Pattern.compile("-?[a-zA-Z_][a-zA-Z0-9_-]*");
    private static final Pattern NUMBER = Pattern.compile("[+-]?(?:[0-9]+|[0-9]*\\.[0-9]+)(?:[eE][+-]?[0-9]+)?");

    private final Map<String, GcssProperty<?>> properties = new HashMap<>();
    private boolean strict;
    private Consumer<GcssDiagnostic> diagnostics;

    /** Creates a parser with the built-in layout and appearance properties. */
    public GcssParser() { }

    /** By default invalid declarations and rules are skipped. Enable strict mode to fail at the first error. */
    public GcssParser strict(boolean strict) {
        this.strict = strict;
        return this;
    }

    public boolean strict() { return strict; }

    /** Reports parse errors before recovery or a strict-mode exception. */
    public GcssParser onDiagnostic(Consumer<GcssDiagnostic> listener) {
        diagnostics = Objects.requireNonNull(listener, "listener");
        return this;
    }

    /** Registers a typed property for subsequent parses. Built-ins and GCSS variables are reserved. */
    public GcssParser register(GcssProperty<?> property) {
        Objects.requireNonNull(property, "property");
        if (properties.putIfAbsent(property.name(), property) != null) {
            throw new IllegalArgumentException("Duplicate GCSS property '" + property.name() + "'");
        }
        return this;
    }

    Collection<GcssProperty<?>> properties() { return List.copyOf(properties.values()); }

    static String extensionName(String name) {
        String normalized = Objects.requireNonNull(name, "name").toLowerCase(Locale.ROOT);
        if (!PROPERTY_NAME.matcher(name).matches() || supported(normalized)) {
            throw new IllegalArgumentException("Invalid or reserved GCSS property name: " + name);
        }
        return normalized;
    }

    private static boolean supported(String name) {
        return GcssFeatures.supports(name) || BUILT_INS.containsKey(name);
    }

    static boolean isVariable(String name) {
        if (!name.startsWith("--") || name.length() == 2) return false;
        for (int i = 2; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c < 128 && c != '-' && c != '_' && !Character.isLetterOrDigit(c)) return false;
        }
        return true;
    }

    /** Compiles inline declarations in source order, preserving duplicates and priority. */
    public List<GcssDeclaration> parseDeclarations(String gcss) {
        return readDeclarations(new GcssSource(gcss), false);
    }

    /** Parses a stylesheet using this parser's property definitions. */
    public GcssStyleSheet parse(String gcss) {
        return GcssStyleSheet.parse(this, new GcssSource(gcss));
    }

    /** Reads and parses a UTF-8 stylesheet file. */
    public GcssStyleSheet parse(Path file) throws IOException {
        return parse(Files.readString(file, StandardCharsets.UTF_8));
    }

    /** Decodes an absolute GCSS color (named, transparent, hex, RGB or HSL) as ARGB. */
    public static int parseColor(String value) {
        return GcssColor.parse(value.strip());
    }

    /** Decodes a length, a GCSS math expression, or a box sizing keyword. */
    public static Length parseLength(String value) {
        if (value == null) throw new IllegalArgumentException("Expected a GCSS length");
        String token = value.strip().toLowerCase(Locale.ROOT);
        return switch (token) {
            case "min-content" -> Length.minContent();
            case "max-content" -> Length.maxContent();
            case "fit-content" -> Length.fitContent();
            case "stretch" -> Length.stretch();
            case "content" -> Length.content();
            default -> token.startsWith("fit-content(") && token.endsWith(")")
                ? Length.fitContent(length(token.substring(12, token.length() - 1)))
                : length(token);
        };
    }

    List<GcssDeclaration> readDeclarations(GcssSource source, boolean inRule) {
        List<GcssDeclaration> declarations = new ArrayList<>();
        while (true) {
            try {
                source.skipTrivia();
            } catch (IllegalArgumentException error) {
                recoverRule(source, source.mark(), error, inRule);
            }
            if (inRule && source.take('}')) break;
            if (source.atEnd()) {
                if (inRule) report(source.mark(), source.error("Expected '}' to close rule"));
                break;
            }
            if (source.take(';')) continue;
            var start = source.mark();
            try {
                declarations.add(readDeclaration(source, inRule));
                source.take(';');
            } catch (IllegalArgumentException error) {
                recoverRule(source, start, error, inRule);
            }
        }
        return List.copyOf(declarations);
    }

    private GcssDeclaration readDeclaration(GcssSource source, boolean inRule) {
        String property = source.readUntil(":;{}");
        boolean variable = isVariable(property);
        if ((!variable && !PROPERTY_NAME.matcher(property).matches()) || !source.take(':')) {
            throw new IllegalArgumentException("Expected a property name followed by ':'");
        }
        String name = variable ? property : property.toLowerCase(Locale.ROOT);
        GcssProperty<?> custom = properties.get(name);
        if (!variable && custom == null && !supported(name)) {
            throw new IllegalArgumentException("Unknown GCSS property '" + property + "'");
        }
        var value = source.readValue(variable);
        boolean important = source.take('!');
        if (important && !source.readUntil(";{}").equalsIgnoreCase("important")) {
            throw new IllegalArgumentException("Expected !important for '" + property + "'");
        }
        if (source.take('{') || (!inRule && source.take('}'))) throw source.error("Unexpected brace in declaration");
        if (!variable && value.references().isEmpty() && value.tail().isEmpty()) {
            throw new IllegalArgumentException("Missing value for '" + property + "'");
        }
        try {
            return new GcssDeclaration(name, important, custom, value);
        } catch (IllegalArgumentException err) {
            throw new IllegalArgumentException("Invalid value for '" + property + "': " + err.getMessage(), err);
        }
    }

    void recoverRule(GcssSource source, GcssSource.Mark start, IllegalArgumentException error, boolean nested) {
        report(start, error);
        source.recover(start, nested);
    }

    void report(GcssSource.Mark start, IllegalArgumentException error) {
        if (error instanceof ParseError) throw error; // Already reported by a nested rule/declaration.
        if (diagnostics == null && !strict) return;
        String message = error.getMessage();
        if (message == null) message = "Invalid GCSS";
        if (!message.contains(" at line ")) message += start.location();
        if (diagnostics != null) diagnostics.accept(new GcssDiagnostic(start.line(), start.column(), message));
        if (strict) throw new ParseError(message, error);
    }

    private static final class ParseError extends IllegalArgumentException {
        private static final long serialVersionUID = 1L;
        ParseError(String message, Throwable cause) { super(message, cause); }
    }

    static UiStyle decode(String name, GcssProperty<?> property, String value) {
        UiStyle.Builder style = UiStyle.builder();
        if (property != null) style.property(name, property.decode(value));
        else if (GcssFeatures.supports(name)) GcssFeatures.decode(name, value, style);
        else decodeBuiltin(name, value, style);
        return style.build();
    }

    static void decodeBuiltin(String name, String value, UiStyle.Builder style) {
        BUILT_INS.get(name).accept(style, value);
    }

    private static final Map<String, BiConsumer<UiStyle.Builder, String>> BUILT_INS = Map.ofEntries(
        entry("display", (s, v) -> s.display(keyword(Display.class, v))),
        entry("direction", (s, v) -> s.direction(keyword(Direction.class, v))),
        entry("position", (s, v) -> s.position(keyword(Position.class, v))),
        entry("contain", (s, v) -> s.contain(contain(v))),
        entry("box-sizing", (s, v) -> s.boxSizing(keyword(BoxSizing.class, v))),
        entry("width", (s, v) -> s.width(parseLength(v))),
        entry("height", (s, v) -> s.height(parseLength(v))),
        entry("min-width", (s, v) -> s.minWidth(length(v))),
        entry("min-height", (s, v) -> s.minHeight(length(v))),
        entry("max-width", (s, v) -> s.maxWidth(length(v))),
        entry("max-height", (s, v) -> s.maxHeight(length(v))),
        entry("aspect-ratio", (s, v) -> {
            if (v.equalsIgnoreCase("auto")) s.clearAspectRatio();
            else {
                int slash = v.indexOf('/');
                float width = number(slash < 0 ? v : v.substring(0, slash).strip());
                float height = slash < 0 ? 1 : number(v.substring(slash + 1).strip());
                if (width <= 0 || height <= 0) throw new IllegalArgumentException("Expected a positive aspect ratio");
                s.aspectRatio(width / height);
            }
        }),
        entry("top", (s, v) -> s.top(length(v))),
        entry("right", (s, v) -> s.right(length(v))),
        entry("bottom", (s, v) -> s.bottom(length(v))),
        entry("left", (s, v) -> s.left(length(v))),
        entry("inset", (s, v) -> { var e = edges(v); s.inset(e[0], e[1], e[2], e[3]); }),
        entry("margin", (s, v) -> { var e = edges(v); s.margin(e[0], e[1], e[2], e[3]); }),
        entry("margin-top", (s, v) -> s.marginTop(length(v))),
        entry("margin-right", (s, v) -> s.marginRight(length(v))),
        entry("margin-bottom", (s, v) -> s.marginBottom(length(v))),
        entry("margin-left", (s, v) -> s.marginLeft(length(v))),
        entry("padding", (s, v) -> { var e = edges(v); s.padding(e[0], e[1], e[2], e[3]); }),
        entry("padding-top", (s, v) -> s.paddingTop(length(v))),
        entry("padding-right", (s, v) -> s.paddingRight(length(v))),
        entry("padding-bottom", (s, v) -> s.paddingBottom(length(v))),
        entry("padding-left", (s, v) -> s.paddingLeft(length(v))),
        entry("gap", (s, v) -> { var g = lengths(v, 2); s.gap(g.length == 1 ? g[0] : g[1], g[0]); }),
        entry("row-gap", (s, v) -> s.gapY(length(v))),
        entry("column-gap", (s, v) -> s.gapX(length(v))),
        entry("flex-direction", (s, v) -> s.flexDirection(keyword(FlexDirection.class, v))),
        entry("flex-wrap", (s, v) -> s.flexWrap(switch (v.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ")) {
            case "nowrap" -> FlexWrap.NO_WRAP;
            case "balance", "wrap balance", "balance wrap" -> FlexWrap.BALANCE;
            case "wrap-reverse balance", "balance wrap-reverse" -> FlexWrap.BALANCE_REVERSE;
            default -> keyword(FlexWrap.class, v);
        })),
        entry("flex-line-count", (s, v) -> s.flexLineCount(Integer.parseInt(v))),
        entry("flex-basis", (s, v) -> s.flexBasis(parseLength(v))),
        entry("flex-grow", (s, v) -> s.flexGrow(number(v))),
        entry("flex-shrink", (s, v) -> s.flexShrink(number(v))),
        entry("align-items", (s, v) -> s.alignItems(align(v))),
        entry("align-self", (s, v) -> s.alignSelf(align(v))),
        entry("align-content", (s, v) -> s.alignContent(justify(v))),
        entry("justify-items", (s, v) -> s.justifyItems(align(v))),
        entry("justify-self", (s, v) -> s.justifySelf(align(v))),
        entry("justify-content", (s, v) -> s.justifyContent(justify(v))),
        entry("overflow", (s, v) -> { var o = overflow(v); s.overflow(o[0], o.length == 1 ? o[0] : o[1]); }),
        entry("overflow-x", (s, v) -> s.overflowX(keyword(Overflow.class, v))),
        entry("overflow-y", (s, v) -> s.overflowY(keyword(Overflow.class, v))),
        entry("scrollbar-width", (s, v) -> {
            Length width = length(v);
            if (!width.isPx()) throw new IllegalArgumentException("Expected a scrollbar width in px");
            s.scrollbarWidth(width.pixels());
        }),
        entry("grid-template-columns", (s, v) -> s.layout(l -> l.columnTemplate(GcssLayout.tracks(v)))),
        entry("grid-template-rows", (s, v) -> s.layout(l -> l.rowTemplate(GcssLayout.tracks(v)))),
        entry("grid-template-areas", (s, v) -> s.layout(l -> GcssLayout.areas(v, l))),
        entry("focus-outline-color", (s, v) -> s.focusOutlineColor(parseColor(v))),
        entry("color", (s, v) -> s.textColor(parseColor(v))),
        entry("clip", (s, v) -> s.clip(bool(v)))
    );

    private static Align align(String value) {
        return value.equalsIgnoreCase("normal") ? Align.AUTO : keyword(Align.class, value);
    }

    private static Justify justify(String value) {
        return value.equalsIgnoreCase("normal") ? Justify.AUTO : keyword(Justify.class, value);
    }

    private static <T extends Enum<T>> T keyword(Class<T> type, String value) {
        return Enum.valueOf(type, value.replace('-', '_').replace(' ', '_').toUpperCase(Locale.ROOT));
    }

    static float number(String value) {
        float number = (float) decimal(value);
        if (!Float.isFinite(number)) throw new IllegalArgumentException("Expected a finite number: " + value);
        return number;
    }

    static boolean isNumber(String value) { return NUMBER.matcher(value).matches(); }

    static double decimal(String value) {
        if (!isNumber(value)) throw new IllegalArgumentException("Expected a number: " + value);
        double number = Double.parseDouble(value);
        if (!Double.isFinite(number)) throw new IllegalArgumentException("Expected a finite number: " + value);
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

    private static Length length(String value) { return GcssUnits.length(value); }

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

    /** Splits whitespace-separated values, keeping quoted strings and balanced functions together. */
    public static List<String> splitValues(String value) {
        GcssSource source = new GcssSource(value);
        List<String> parts = new ArrayList<>();
        source.skipTrivia();
        while (!source.atEnd()) {
            parts.add(source.readUntil(" \t\r\n\f"));
            source.skipTrivia();
        }
        return parts;
    }
}
