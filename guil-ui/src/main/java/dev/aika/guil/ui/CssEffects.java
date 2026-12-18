package dev.aika.guil.ui;

import dev.aika.guil.Length;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import static dev.aika.guil.ui.CssTiming.number;

/** Compilation of CSS visual properties. All mutable timelines belong to mounted nodes. */
final class CssEffects {
    private static final List<String> TRANSITION = List.of("transition-property", "transition-duration",
        "transition-timing-function", "transition-delay");
    private static final List<String> ANIMATION = List.of("animation-name", "animation-duration",
        "animation-timing-function", "animation-delay", "animation-iteration-count", "animation-direction",
        "animation-fill-mode", "animation-play-state");
    private static final List<Object> TRANSITION_DEFAULTS = List.of("all", 0L, CssTiming.EASE, 0L);
    private static final List<Object> ANIMATION_DEFAULTS = List.of("none", 0L, CssTiming.EASE, 0L,
        1.0, "normal", "none", "running");
    private static final Set<String> DIRECTION = Set.of("normal", "reverse", "alternate", "alternate-reverse");
    private static final Set<String> FILL = Set.of("none", "both", "forwards", "backwards");
    private static final Set<String> PLAY = Set.of("running", "paused");

    private CssEffects() { }

    static boolean supports(String name) {
        return switch (name) {
            case "opacity", "transform", "translate", "scale", "transform-origin", "transition", "animation" -> true;
            default -> TRANSITION.contains(name) || ANIMATION.contains(name);
        };
    }

    static List<String> longhands(String name) {
        return switch (name) {
            case "transition" -> TRANSITION;
            case "animation" -> ANIMATION;
            default -> null;
        };
    }

    static void decode(String name, String value, UiStyle.Builder builder) {
        switch (name) {
            case "opacity" -> builder.property(name, Math.max(0, Math.min(1, ratio(value))));
            case "transform" -> builder.property(name, transform(value));
            case "translate" -> builder.property(name, value.equalsIgnoreCase("none") ? Transform.NONE
                : translate(CssParser.splitValues(value)));
            case "scale" -> builder.property(name, value.equalsIgnoreCase("none") ? 1.0
                : scale(CssParser.splitValues(value)));
            case "transform-origin" -> builder.property(name, origin(value));
            case "animation", "transition" -> shorthand(name, value, builder);
            default -> {
                var items = new ArrayList<>();
                for (String item : commaList(value)) items.add(decodeItem(name, item));
                put(builder, name, items);
            }
        }
    }

    private static List<String> commaList(String value) {
        CssSource source = new CssSource(value);
        List<String> items = new ArrayList<>();
        do {
            String item = source.readUntil(",");
            if (item.isEmpty()) throw new IllegalArgumentException("Empty list item: " + value);
            items.add(item);
        } while (source.take(','));
        return items;
    }

    private static void put(UiStyle.Builder builder, String name, List<Object> items) {
        if (name.equals("transition-property") && items.size() > 1 && items.contains("none")) {
            throw new IllegalArgumentException("transition-property: none cannot appear in a list");
        }
        builder.property(name, List.copyOf(items));
    }

    private static void shorthand(String name, String value, UiStyle.Builder builder) {
        boolean animation = name.equals("animation");
        List<String> properties = longhands(name);
        List<Object> defaults = animation ? ANIMATION_DEFAULTS : TRANSITION_DEFAULTS;
        List<List<Object>> columns = new ArrayList<>();
        for (int i = 0; i < properties.size(); i++) columns.add(new ArrayList<>());
        for (String item : commaList(value)) {
            Object[] row = new Object[properties.size()];
            for (String token : CssParser.splitValues(item)) {
                String word = token.toLowerCase(Locale.ROOT);
                int i;
                CssTiming curve = CssTiming.parse(word);
                if (curve != null && row[2] == null) i = 2;
                else if (isTime(word)) i = row[1] == null ? 1 : 3;
                else if (animation && row[4] == null && (word.equals("infinite") || CssTiming.NUMBER.matcher(word).matches())) i = 4;
                else if (animation && row[5] == null && DIRECTION.contains(word)) i = 5;
                else if (animation && row[6] == null && FILL.contains(word)) i = 6;
                else if (animation && row[7] == null && PLAY.contains(word)) i = 7;
                else i = 0;
                if (row[i] != null) throw new IllegalArgumentException("Duplicate " + properties.get(i));
                row[i] = i == 2 ? curve : decodeItem(properties.get(i), token);
            }
            for (int i = 0; i < row.length; i++) columns.get(i).add(row[i] == null ? defaults.get(i) : row[i]);
        }
        for (int i = 0; i < properties.size(); i++) put(builder, properties.get(i), columns.get(i));
    }

    private static boolean isTime(String word) {
        if (!word.endsWith("s")) return false;
        return CssTiming.NUMBER.matcher(word.substring(0, word.length() - (word.endsWith("ms") ? 2 : 1))).matches();
    }

    private static Object decodeItem(String name, String item) {
        String word = item.toLowerCase(Locale.ROOT);
        switch (name) {
            case "transition-property", "animation-name" -> {
                if (CssSelector.isIdentifier(item)) {
                    return name.equals("transition-property") || word.equals("none") ? word : item;
                }
            }
            case "animation-duration", "transition-duration", "animation-delay", "transition-delay" -> {
                if (isTime(word)) {
                    boolean ms = word.endsWith("ms");
                    double nanos = number(word.substring(0, word.length() - (ms ? 2 : 1))) * (ms ? 1e6 : 1e9);
                    if (Math.abs(nanos) <= Long.MAX_VALUE && (nanos >= 0 || name.endsWith("delay"))) return Math.round(nanos);
                }
            }
            case "animation-timing-function", "transition-timing-function" -> {
                CssTiming curve = CssTiming.parse(word);
                if (curve != null) return curve;
            }
            case "animation-iteration-count" -> {
                if (word.equals("infinite")) return Double.POSITIVE_INFINITY;
                double count = number(item);
                if (count >= 0) return count;
            }
            case "animation-direction" -> { if (DIRECTION.contains(word)) return word; }
            case "animation-fill-mode" -> { if (FILL.contains(word)) return word; }
            case "animation-play-state" -> { if (PLAY.contains(word)) return word; }
        }
        throw new IllegalArgumentException("Invalid " + name + ": " + item);
    }

    private static double ratio(String value) {
        return value.endsWith("%") ? number(value.substring(0, value.length() - 1)) / 100 : number(value);
    }

    private static Length length(String value) {
        Length length = CssParser.parseLength(value);
        if (length.isAuto() || length.isSizingKeyword()) throw new IllegalArgumentException("Expected translation length: " + value);
        return length;
    }

    record Transform(Length x, Length y, double scale) {
        static final Transform NONE = new Transform(Length.ZERO, Length.ZERO, 1);
    }

    private static Transform translate(List<String> args) {
        if (args.isEmpty() || args.size() > 2) throw new IllegalArgumentException("Expected one or two translation lengths");
        return new Transform(length(args.get(0)), args.size() == 2 ? length(args.get(1)) : Length.ZERO, 1);
    }

    private static double scale(List<String> args) {
        if (args.isEmpty() || args.size() > 2) throw new IllegalArgumentException("Expected one or two scale factors");
        double zoom = ratio(args.get(0));
        if (zoom < 0 || args.size() == 2 && zoom != ratio(args.get(1))) {
            throw new IllegalArgumentException("The canvas requires a uniform nonnegative scale");
        }
        return zoom;
    }

    private static Transform transform(String value) {
        if (value.equalsIgnoreCase("none")) return Transform.NONE;
        Length x = Length.ZERO, y = Length.ZERO;
        double zoom = 1;
        CssSource source = new CssSource(value);
        source.skipTrivia();
        if (source.atEnd()) throw source.error("Expected a transform");
        while (!source.atEnd()) {
            String op = source.readUntil("(").toLowerCase(Locale.ROOT);
            if (!source.take('(')) throw source.error("Invalid transform: " + value);
            String body = source.readUntil(")");
            if (!source.take(')')) throw source.error("Unclosed transform: " + value);
            source.skipTrivia();
            // Post-multiplication: only earlier scales affect the current translation.
            switch (op) {
                case "translate" -> {
                    Transform t = translate(arguments(body));
                    x = x.plus(t.x.times((float) zoom));
                    y = y.plus(t.y.times((float) zoom));
                }
                case "translatex" -> x = x.plus(length(body).times((float) zoom));
                case "translatey" -> y = y.plus(length(body).times((float) zoom));
                case "scale" -> zoom *= scale(arguments(body));
                default -> throw new IllegalArgumentException("Unsupported transform: " + op);
            }
        }
        if (!Double.isFinite(zoom)) throw new IllegalArgumentException("Scale overflow");
        return new Transform(x, y, zoom);
    }

    private static List<String> arguments(String body) {
        List<String> parts = commaList(body);
        return parts.size() == 1 ? CssParser.splitValues(body) : parts;
    }

    private static Transform origin(String value) {
        List<String> args = CssParser.splitValues(value.toLowerCase(Locale.ROOT));
        if (args.isEmpty() || args.size() > 2) throw new IllegalArgumentException("Invalid transform origin: " + value);
        String x = args.get(0), y = args.size() == 2 ? args.get(1) : "center";
        if (x.equals("top") || x.equals("bottom") || y.equals("left") || y.equals("right")) {
            String swap = x;
            x = y;
            y = swap;
        }
        return new Transform(axis(x, "left", "right"), axis(y, "top", "bottom"), 1);
    }

    private static Length axis(String word, String start, String end) {
        if (word.equals(start)) return Length.ZERO;
        if (word.equals(end)) return Length.percent(100);
        return word.equals("center") ? Length.percent(50) : length(word);
    }

    record Stop(double offset, List<CssDeclaration> declarations) { }
    record Frames(List<Stop> stops) { }

    static Frames parseFrames(CssParser parser, String body) {
        var blocks = new TreeMap<Double, List<CssDeclaration>>();
        CssSource source = new CssSource(body);
        while (!source.atEnd()) {
            var start = source.mark();
            try {
                source.skipTrivia();
                if (source.atEnd()) break;
                List<String> selectors = commaList(source.readUntil("{}"));
                if (!source.take('{')) throw source.error("Expected keyframe block");
                List<Double> offsets = new ArrayList<>();
                for (String selector : selectors) {
                    if (selector.equalsIgnoreCase("from")) offsets.add(0.0);
                    else if (selector.equalsIgnoreCase("to")) offsets.add(1.0);
                    else {
                        double offset = ratio(selector);
                        if (!selector.endsWith("%") || offset < 0 || offset > 1) throw source.error("Invalid keyframe selector");
                        offsets.add(offset == 0 ? 0.0 : offset);
                    }
                }
                List<CssDeclaration> declarations = parser.readDeclarations(source, true);
                for (double offset : offsets) blocks.computeIfAbsent(offset, key -> new ArrayList<>()).addAll(declarations);
            } catch (IllegalArgumentException invalid) {
                parser.recoverRule(source, start, invalid, false);
            }
        }
        List<Stop> stops = new ArrayList<>();
        for (Map.Entry<Double, List<CssDeclaration>> block : blocks.entrySet()) {
            stops.add(new Stop(block.getKey(), List.copyOf(block.getValue())));
        }
        return new Frames(List.copyOf(stops));
    }

    static void apply(UiNode node, UiStyle before, UiStyle after) {
        CssData data = node.css;
        if (data != null && (data.partEffects != null || !data.partStyles.isEmpty())) updateParts(node, data);
        NodeVisuals visuals = node.visuals;
        if (node.runtime == null || !hasEffects(after)) {
            if (visuals != null) visuals.css = null;
            return;
        }
        if (visuals == null) {
            node.visuals = visuals = new NodeVisuals();
            node.runtime.addVisualNode(node);
        }
        if (visuals.css == null) visuals.css = new CssTimeline(node);
        visuals.css.update(before, after, node.nanoTime());
    }

    static void updateParts(UiNode node, CssData data) {
        if (node.runtime == null || data.partStyles.isEmpty()) {
            data.partEffects = null;
            return;
        }
        if (data.partEffects != null) {
            data.partEffects.keySet().removeIf(name -> !data.partStyles.containsKey(name));
        }
        for (var entry : data.partStyles.entrySet()) {
            String name = entry.getKey();
            if (!hasEffects(entry.getValue())) {
                if (data.partEffects != null) data.partEffects.remove(name);
                continue;
            }
            if (data.partEffects == null) data.partEffects = new HashMap<>();
            CssTimeline timeline = data.partEffects.computeIfAbsent(name, key -> new CssTimeline(node));
            timeline.update(timeline.style(), entry.getValue(), node.nanoTime());
        }
        if (data.partEffects != null && data.partEffects.isEmpty()) data.partEffects = null;
    }

    // Virtual parts have no layout node. Resolve percentages against their actual painted box.
    static Visual part(PaintContext context, UiStyle style, UiRect bounds) {
        CssData data = context.node().css;
        if (data != null && data.partEffects != null) {
            for (CssTimeline timeline : data.partEffects.values()) {
                if (timeline.style() != style) continue;
                timeline.sample(context.nanoTime(), bounds, .5, .5);
                return timeline.visual;
            }
        }
        return Visual.EMPTY;
    }

    private static boolean hasEffects(UiStyle style) {
        return style.property("opacity", Object.class) != null || style.property("transform", Object.class) != null
            || style.property("translate", Object.class) != null || style.property("scale", Object.class) != null
            || style.property("transition-duration", Object.class) != null || style.property("transition-delay", Object.class) != null
            || style.property("animation-name", Object.class) != null;
    }
}
