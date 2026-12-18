package dev.aika.guil.ui;

import dev.aika.guil.Length;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Physical box properties. Shorthands compete in the cascade one longhand at a time. */
final class CssBox {
    private CssBox() { }

    static final List<String> WIDTHS = List.of("border-top-width", "border-right-width", "border-bottom-width", "border-left-width");
    static final List<String> STYLES = List.of("border-top-style", "border-right-style", "border-bottom-style", "border-left-style");
    static final List<String> COLORS = List.of("border-top-color", "border-right-color", "border-bottom-color", "border-left-color");
    static final List<String> RADII = List.of("border-top-left-radius", "border-top-right-radius",
        "border-bottom-right-radius", "border-bottom-left-radius");
    private static final List<String> OUTLINE = List.of("outline-width", "outline-style", "outline-color");
    private static final List<String> BACKGROUND = List.of("background-color", "background-image");
    private static final Map<String, List<String>> SHORTHANDS = Map.ofEntries(
        Map.entry("border", List.of("border-top-width", "border-top-style", "border-top-color",
            "border-right-width", "border-right-style", "border-right-color",
            "border-bottom-width", "border-bottom-style", "border-bottom-color",
            "border-left-width", "border-left-style", "border-left-color")),
        Map.entry("border-top", side(0)), Map.entry("border-right", side(1)),
        Map.entry("border-bottom", side(2)), Map.entry("border-left", side(3)),
        Map.entry("border-width", WIDTHS), Map.entry("border-style", STYLES), Map.entry("border-color", COLORS),
        Map.entry("border-radius", RADII), Map.entry("outline", OUTLINE), Map.entry("background", BACKGROUND));

    private static List<String> side(int i) {
        return List.of(WIDTHS.get(i), STYLES.get(i), COLORS.get(i));
    }

    static boolean supports(String name) {
        return SHORTHANDS.containsKey(name) || WIDTHS.contains(name) || STYLES.contains(name) || COLORS.contains(name)
            || RADII.contains(name) || OUTLINE.contains(name) || BACKGROUND.contains(name)
            || name.equals("box-shadow") || name.equals("outline-offset");
    }

    static List<String> longhands(String name) { return SHORTHANDS.get(name); }

    enum Line {
        NONE, HIDDEN, SOLID, DASHED, DOTTED, DOUBLE, INSET, OUTSET, GROOVE, RIDGE;

        boolean hidden() { return this == NONE || this == HIDDEN; }
    }

    record Ink(Integer argb) {
        static final Ink CURRENT = new Ink(null);
        int resolve(int current) { return argb == null ? current : argb; }
    }

    record Radius(Length x, Length y) { }
    record Shadow(int x, int y, int blur, int spread, Ink color, boolean inset) { }
    record Shadows(List<Shadow> layers) { }
    record Background(List<BoxGradient> layers) { }
    static final Length MEDIUM = Length.px(3);

    static void decode(String name, String value, UiStyle.Builder builder) {
        value = value.strip().toLowerCase(Locale.ROOT);
        if (value.isEmpty()) throw new IllegalArgumentException("Empty " + name);
        switch (name) {
            case "background-color" -> backgroundColor(builder, ink(value));
            case "background-image", "background" -> background(builder, value, name.equals("background"));
            case "box-shadow" -> builder.property(name, shadows(value));
            case "outline-offset" -> builder.property(name, pixels(value, false));
            case "outline-width" -> builder.property(name, width(value));
            case "outline-style" -> builder.property(name, outlineStyle(value));
            case "outline-color" -> builder.property(name, ink(value));
            case "border-radius" -> radii(builder, value);
            case "border-width", "border-style", "border-color" -> {
                List<String> parts = quad(value);
                List<String> names = longhands(name);
                for (int i = 0; i < 4; i++) edge(builder, names.get(i), at(parts, i));
                if (names == COLORS && parts.size() == 1) builder.borderColor(ink(value).argb());
            }
            case "border", "border-top", "border-right", "border-bottom", "border-left", "outline" ->
                stroke(builder, name, value);
            default -> {
                if (RADII.contains(name)) {
                    List<String> parts = CssParser.splitValues(value);
                    if (parts.size() > 2) throw new IllegalArgumentException("Expected one or two corner radii");
                    Length x = length(parts.get(0), true);
                    builder.property(name, new Radius(x, parts.size() == 1 ? x : length(parts.get(1), true)));
                } else edge(builder, name, value);
            }
        }
    }

    private static void edge(UiStyle.Builder builder, String name, String value) {
        if (WIDTHS.contains(name)) setWidth(builder, WIDTHS.indexOf(name), width(value));
        else if (STYLES.contains(name)) builder.property(name, line(value));
        else if (COLORS.contains(name)) builder.property(name, ink(value));
        else throw new IllegalArgumentException("Unknown box property: " + name);
    }

    private static void stroke(UiStyle.Builder builder, String name, String value) {
        boolean outline = name.equals("outline");
        Length width = null;
        Line style = null;
        Ink color = null;
        for (String part : CssParser.splitValues(value)) {
            if (part.equals("thin") || part.equals("medium") || part.equals("thick") || numeric(part)) {
                if (width != null) throw new IllegalArgumentException("Duplicate width");
                width = width(part);
            } else if (isLine(part) || outline && part.equals("auto")) {
                if (style != null) throw new IllegalArgumentException("Duplicate line style");
                style = outline ? outlineStyle(part) : line(part);
            } else {
                if (color != null) throw new IllegalArgumentException("Duplicate stroke color");
                color = ink(part);
            }
        }
        if (style == null) style = Line.NONE;
        if (color == null) color = Ink.CURRENT;
        if (width == null) width = MEDIUM;
        if (outline) {
            builder.property("outline-width", width).property("outline-style", style).property("outline-color", color);
        } else {
            List<String> names = longhands(name);
            for (int i = 0; i < 4; i++) {
                if (!names.contains(WIDTHS.get(i))) continue;
                setWidth(builder, i, width);
                builder.property(STYLES.get(i), style).property(COLORS.get(i), color);
            }
        }
    }

    private static Line outlineStyle(String value) {
        if (value.equals("hidden")) throw new IllegalArgumentException("Invalid outline style");
        return value.equals("auto") ? Line.SOLID : line(value);
    }

    private static boolean isLine(String value) {
        return switch (value) {
            case "none", "hidden", "solid", "dashed", "dotted", "double", "groove", "ridge", "inset", "outset" -> true;
            default -> false;
        };
    }

    private static Line line(String value) { return Line.valueOf(value.toUpperCase(Locale.ROOT)); }

    private static void setWidth(UiStyle.Builder builder, int i, Length value) {
        switch (i) {
            case 0 -> builder.borderTop(value);
            case 1 -> builder.borderRight(value);
            case 2 -> builder.borderBottom(value);
            case 3 -> builder.borderLeft(value);
            default -> throw new AssertionError(i);
        }
    }

    /** Suppress hidden edges only after competing widths and line styles have been resolved. */
    static UiStyle computed(UiStyle style) {
        UiStyle.Builder result = null;
        for (int i = 0; i < 4; i++) {
            String key = STYLES.get(i);
            Line line = style.property(key, Line.class);
            // An explicitly reset style uses the CSS initial value (none), unlike a Java border with no CSS style.
            if (line == null) {
                if (!style.declares(key)) continue;
                line = Line.NONE;
            }
            if (!line.hidden() && style.declares(WIDTHS.get(i))) continue;
            if (result == null) result = style.toBuilder();
            setWidth(result, i, line.hidden() ? Length.ZERO : MEDIUM);
        }
        Ink top = style.property(COLORS.get(0), Ink.class);
        if (top != null && top.equals(style.property(COLORS.get(1), Ink.class))
            && top.equals(style.property(COLORS.get(2), Ink.class)) && top.equals(style.property(COLORS.get(3), Ink.class))) {
            if (result == null) result = style.toBuilder();
            result.borderColor(top.argb());
        }
        return result == null ? style : result.build();
    }

    private static Length width(String value) {
        return switch (value) {
            case "thin" -> Length.px(1);
            case "medium" -> MEDIUM;
            case "thick" -> Length.px(5);
            default -> pixels(value, true);
        };
    }

    static Ink ink(String value) {
        return value.equals("currentcolor") ? Ink.CURRENT : new Ink(CssParser.parseColor(value));
    }

    private static boolean numeric(String token) {
        char c = token.charAt(0);
        return c == '.' || c == '-' || c == '+' || Character.isDigit(c) || token.startsWith("calc(")
            || token.startsWith("min(") || token.startsWith("max(") || token.startsWith("clamp(");
    }

    static Length length(String value, boolean positive) {
        Length length = CssParser.parseLength(value);
        if (length.isAuto() || length.isSizingKeyword() || positive && !length.isCalc()
            && (length.pixels() < 0 || length.percent() < 0)) throw new IllegalArgumentException("Invalid length: " + value);
        return length;
    }

    private static Length pixels(String value, boolean positive) {
        Length length = length(value, positive);
        if (length.isPercent() || length.percent() != 0) throw new IllegalArgumentException("Expected length: " + value);
        return Length.px(positive ? Math.max(0, length.pixels()) : length.pixels());
    }

    private static List<String> quad(String value) {
        List<String> parts = CssParser.splitValues(value);
        if (parts.isEmpty() || parts.size() > 4) throw new IllegalArgumentException("Expected one to four values");
        return parts;
    }

    private static String at(List<String> parts, int i) {
        return parts.get(i < parts.size() ? i : i == 3 && parts.size() > 1 ? 1 : 0);
    }

    private static void radii(UiStyle.Builder builder, String value) {
        CssSource source = new CssSource(value);
        List<String> horizontal = quad(source.readUntil("/"));
        List<String> vertical = source.take('/') ? quad(source.readUntil("/")) : horizontal;
        if (!source.atEnd()) throw new IllegalArgumentException("Too many radius axes");
        for (int i = 0; i < 4; i++) {
            Length x = length(at(horizontal, i), true);
            Length y = horizontal == vertical ? x : length(at(vertical, i), true);
            builder.property(RADII.get(i), new Radius(x, y));
        }
    }

    private static void backgroundColor(UiStyle.Builder builder, Ink color) {
        builder.backgroundColor(color.argb());
        if (color == Ink.CURRENT) builder.property("background-color", Boolean.TRUE);
    }

    private static void background(UiStyle.Builder builder, String value, boolean shorthand) {
        CssSource source = new CssSource(value);
        List<BoxGradient> layers = new ArrayList<>();
        Ink color = null;
        do {
            String layer = source.readUntil(",");
            if (layer.isEmpty()) throw new IllegalArgumentException("Empty background layer");
            boolean image = false;
            for (String part : CssParser.splitValues(layer)) {
                if (part.equals("none") || part.startsWith("linear-gradient(")) {
                    if (image) throw new IllegalArgumentException("Duplicate background image");
                    image = true;
                    if (!part.equals("none")) layers.add(BoxGradient.parse(part));
                } else {
                    if (!shorthand || !source.atEnd() || color != null) throw new IllegalArgumentException("Unexpected background: " + part);
                    color = ink(part);
                }
            }
        } while (source.take(','));
        if (shorthand) backgroundColor(builder, color == null ? new Ink(0) : color);
        builder.property("background-image", new Background(List.copyOf(layers)));
    }

    private static Shadows shadows(String value) {
        if (value.equals("none")) return new Shadows(List.of());
        CssSource source = new CssSource(value);
        List<Shadow> layers = new ArrayList<>();
        do {
            boolean inset = false;
            Ink color = null;
            int[] lengths = new int[4];
            int count = 0;
            boolean ended = false;
            for (String part : CssParser.splitValues(source.readUntil(","))) {
                if (numeric(part)) {
                    if (ended || count == 4) throw new IllegalArgumentException("Invalid box-shadow lengths");
                    lengths[count] = Math.round(pixels(part, count == 2).pixels());
                    count++;
                } else {
                    ended = count > 0;
                    if (part.equals("inset") && !inset) inset = true;
                    else if (color == null) color = ink(part);
                    else throw new IllegalArgumentException("Duplicate box-shadow color");
                }
            }
            if (count < 2) throw new IllegalArgumentException("Expected box-shadow offsets");
            layers.add(new Shadow(lengths[0], lengths[1], lengths[2], lengths[3], color == null ? Ink.CURRENT : color, inset));
        } while (source.take(','));
        return new Shadows(List.copyOf(layers));
    }

    static void paint(PaintContext context, UiStyle style, UiRect bounds, UiRect visible, Integer background) {
        Visual effect = style == context.node().style() ? Visual.EMPTY : CssEffects.part(context, style, bounds);
        if (effect == Visual.EMPTY) {
            BoxPainter.paint(context, style, bounds, visible, background);
            return;
        }
        if (effect.alpha() == 0) return;
        if (effect.backgroundColor() != null) background = effect.backgroundColor();
        PaintCanvas backend = TransformedPaintCanvas.backend(context.canvas());
        boolean layer = effect.alpha() != 1 && backend.supportsOpacityLayers();
        boolean transform = backend.supportsTransforms() && (effect.x() != 0 || effect.y() != 0
            || effect.zoom() != 1 || !layer && effect.alpha() != 1);
        if (transform) {
            double x = effect.x() + (bounds.left() + bounds.width() * .5) * (1 - effect.zoom());
            double y = effect.y() + (bounds.top() + bounds.height() * .5) * (1 - effect.zoom());
            var geometry = new VisualGeometry(x, y, effect.zoom());
            visible = bounds.intersect(geometry.localClip(context.visibleBounds()));
            backend.pushTransform(x, y, effect.zoom(), layer ? 1 : effect.alpha());
        } else if (!layer && effect.alpha() != 1) {
            var tinted = new TransformedPaintCanvas(context.canvas(), VisualGeometry.IDENTITY, effect.alpha());
            context = new PaintContext(tinted, context.node(), context.bounds(), context.visibleBounds(), context.hovered(),
                context.focused(), context.pressed(), context.disabled(), context.mouseX(), context.mouseY(),
                context.textColor(), context.textShadow(), context.nanoTime(), context.theme(),
                context.opacity() * effect.alpha(), context.focusVisible());
        }
        try {
            if (layer) backend.pushOpacityLayer(effect.alpha());
            try {
                BoxPainter.paint(context, style, bounds, visible, background);
            } finally {
                if (layer) backend.popOpacityLayer();
            }
        } finally {
            if (transform) backend.popTransform();
        }
    }
}
