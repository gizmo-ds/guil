package dev.aika.guil.ui;

import dev.aika.guil.Length;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.regex.Pattern;

/** Parses CSS-like declarations into edits to GUIL styles. */
public final class CssParser {
    private static final Pattern PROPERTY_NAME = Pattern.compile("[a-zA-Z_-][a-zA-Z0-9_-]*");
    private final Map<String, Function<String, Consumer<UiStyle.Builder>>> properties = new HashMap<>();

    /** Creates a parser with the built-in layout and color properties. */
    public CssParser() {
        CssProperties.registerDefaults(this);
    }

    /**
     * Registers or replaces a property on this parser. Its decoded value is stored in
     * {@link UiStyle} under the lower-case property name, or under the exact name if it starts
     * with {@code --}. Use immutable decoded values.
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

    /**
     * Registers or replaces a property with a custom style edit. The decoder runs during parsing
     * and can throw {@link IllegalArgumentException} to report an invalid value. The setter runs
     * when the parsed declaration is applied, and should change only the provided builder.
     */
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
        return style -> declarations.forEach(declaration -> declaration.accept(style));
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
        return CssProperties.color(value.strip());
    }

    /** Decodes {@code px}, {@code %}, unitless zero, or {@code auto}. */
    public static Length parseLength(String value) {
        return CssProperties.length(value.strip());
    }

    <T> void registerBuiltIn(String name, Function<String, T> decoder, BiConsumer<UiStyle.Builder, T> setter) {
        register(name, value -> {
            T decoded = decoder.apply(value);
            // Reuse the builder's validation while the declaration's location is available.
            setter.accept(UiStyle.builder(), decoded);
            return decoded;
        }, setter);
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
            var decoder = properties.get(propertyName(property));
            if (decoder == null) throw new IllegalArgumentException("Unknown CSS property '" + property + "'" + location);
            if (value.isEmpty()) throw new IllegalArgumentException("Missing value for '" + property + "'" + location);
            try {
                declarations.add(decoder.apply(value));
            } catch (IllegalArgumentException error) {
                throw new IllegalArgumentException("Invalid value for '" + property + "'" + location + ": "
                    + error.getMessage(), error);
            }
            source.take(';');
        }
    }

    private static String propertyName(String name) {
        return name.startsWith("--") ? name : name.toLowerCase(Locale.ROOT);
    }
}
