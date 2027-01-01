package dev.aika.guil.ui;

import dev.aika.guil.GridArea;
import dev.aika.guil.GridPlacement;
import dev.aika.guil.GridTemplate;
import dev.aika.guil.LayoutStyle;
import dev.aika.guil.Length;
import dev.aika.guil.Track;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Shorthand expansion and horizontal writing-mode logical aliases. */
final class GcssLayout {
    private GcssLayout() { }

    private static final Map<String, List<String>> SHORTHANDS = new HashMap<>();
    private static final Map<String, String> LTR = new HashMap<>();
    private static final Map<String, String> RTL = new HashMap<>();

    static {
        SHORTHANDS.put("flex", List.of("flex-grow", "flex-shrink", "flex-basis"));
        SHORTHANDS.put("flex-flow", List.of("flex-direction", "flex-wrap"));
        SHORTHANDS.put("grid-area", List.of("grid-row-start", "grid-column-start", "grid-row-end", "grid-column-end"));
        for (String suffix : List.of("items", "self", "content")) {
            SHORTHANDS.put("place-" + suffix, List.of("align-" + suffix, "justify-" + suffix));
        }
        for (String prefix : List.of("", "min-", "max-")) {
            LTR.put(prefix + "inline-size", prefix + "width");
            LTR.put(prefix + "block-size", prefix + "height");
        }
        for (String name : List.of("margin", "padding", "inset")) {
            String edge = name.equals("inset") ? "" : name + "-";
            String block = name + "-block";
            String inline = name + "-inline";
            SHORTHANDS.put(block, List.of(block + "-start", block + "-end"));
            SHORTHANDS.put(inline, List.of(inline + "-start", inline + "-end"));
            LTR.put(block + "-start", edge + "top");
            LTR.put(block + "-end", edge + "bottom");
            LTR.put(inline + "-start", edge + "left");
            LTR.put(inline + "-end", edge + "right");
            RTL.put(inline + "-start", edge + "right");
            RTL.put(inline + "-end", edge + "left");
        }
        LTR.forEach(RTL::putIfAbsent);
    }

    static boolean logical(String name) {
        return LTR.containsKey(name) || SHORTHANDS.containsKey(name) && (name.endsWith("-inline") || name.endsWith("-block"));
    }

    static String physical(String name, boolean rtl) {
        return (rtl ? RTL : LTR).getOrDefault(name, name);
    }

    static boolean supports(String name) { return SHORTHANDS.containsKey(name) || LTR.containsKey(name); }
    static List<String> longhands(String name) { return SHORTHANDS.get(name); }

    static void decode(String name, String value, UiStyle.Builder builder) {
        List<String> keys = longhands(name);
        if (keys == null) {
            assign(name, value, builder);
            return;
        }
        if (name.equals("grid-area")) {
            if (value.equalsIgnoreCase("auto")) {
                GridPlacement auto = GridPlacement.auto();
                builder.layout(l -> l.gridRow(auto, auto).gridColumn(auto, auto));
            } else {
                if (!GcssSelector.isIdentifier(value) || value.equalsIgnoreCase("span") || value.equalsIgnoreCase("default")) {
                    throw new IllegalArgumentException("Expected an area name or auto");
                }
                builder.layout(l -> l.gridArea(value));
            }
            return;
        }
        List<String> parts = GcssParser.splitValues(value.toLowerCase(Locale.ROOT));
        if (parts.isEmpty()) throw new IllegalArgumentException("Empty " + name);
        if (name.equals("flex")) {
            flex(parts, builder);
            return;
        }
        if (name.equals("flex-flow")) {
            if (parts.size() > 3) throw new IllegalArgumentException("Too many flex-flow values");
            String direction = null;
            String wrap = null;
            for (String part : parts) {
                switch (part) {
                    case "row", "row-reverse", "column", "column-reverse" -> {
                        if (direction != null) throw new IllegalArgumentException("Duplicate flex direction");
                        direction = part;
                    }
                    default -> wrap = wrap == null ? part : wrap + " " + part;
                }
            }
            assign("flex-direction", direction == null ? "row" : direction, builder);
            assign("flex-wrap", wrap == null ? "nowrap" : wrap, builder);
            return;
        }
        int split = 1;
        if (name.startsWith("place-") && (parts.get(0).equals("safe") || parts.get(0).equals("unsafe"))) split++;
        if (parts.size() < split || (!name.startsWith("place-") && parts.size() > 2)) {
            throw new IllegalArgumentException("Invalid " + name);
        }
        String first = split == 1 ? parts.get(0) : parts.get(0) + " " + parts.get(1);
        String second = parts.size() == split ? first : String.join(" ", parts.subList(split, parts.size()));
        assign(keys.get(0), first, builder);
        assign(keys.get(1), second, builder);
    }

    private static void assign(String key, String value, UiStyle.Builder builder) {
        String name = physical(key, GcssUnits.rtl());
        GcssParser.decodeBuiltin(name, value, builder);
    }

    private static void flex(List<String> parts, UiStyle.Builder builder) {
        if (parts.size() == 1 && parts.get(0).equals("none")) {
            builder.flexGrow(0).flexShrink(0).flexBasis(Length.AUTO);
            return;
        }
        if (parts.size() > 3) throw new IllegalArgumentException("Too many flex values");
        // The grow/shrink pair must be contiguous. A unitless zero is a factor unless
        // both factors have already been specified (flex: 1 1 0).
        int first = 0;
        int end = parts.size();
        Length basis = Length.percent(0);
        if (!GcssParser.isNumber(parts.get(0))) {
            basis = GcssParser.parseLength(parts.get(first++));
        } else if (end == 3 || end == 2 && !GcssParser.isNumber(parts.get(1))) {
            basis = GcssParser.parseLength(parts.get(--end));
        }
        float grow = first < end ? GcssParser.number(parts.get(first++)) : 1;
        float shrink = first < end ? GcssParser.number(parts.get(first)) : 1;
        if (grow < 0 || shrink < 0) throw new IllegalArgumentException("Negative flex factor");
        builder.flexGrow(grow).flexShrink(shrink).flexBasis(basis);
    }

    static void areas(String value, LayoutStyle.Builder layout) {
        if (value.equalsIgnoreCase("none")) {
            layout.gridAreas().gridTemplateAreaSize(0, 0);
            return;
        }
        Map<String, GridArea> areas = new LinkedHashMap<>();
        int rows = 0, columns = 0;
        for (int i = 0; i < value.length();) {
            char quote = value.charAt(i++);
            if (Character.isWhitespace(quote)) continue;
            if (quote != '"' && quote != '\'') throw new IllegalArgumentException("Expected a quoted grid row");
            int end = value.indexOf(quote, i);
            if (end < 0) throw new IllegalArgumentException("Unclosed grid row");
            String row = value.substring(i, end).replaceAll("\\.+", " . ").strip();
            i = end + 1;
            if (row.isEmpty()) throw new IllegalArgumentException("Empty grid row");
            String[] cells = row.split("\\s+");
            if (rows != 0 && cells.length != columns) throw new IllegalArgumentException("Unequal grid row widths");
            rows++;
            columns = cells.length;
            for (int col = 0; col < columns;) {
                int start = col + 1;
                String name = cells[col++];
                if (name.equals(".")) continue;
                if (!GcssSelector.isIdentifier(name)) throw new IllegalArgumentException("Invalid grid area: " + name);
                while (col < columns && cells[col].equals(name)) col++;
                // Each row of a rectangle must repeat the same span on the very next row.
                GridArea previous = areas.get(name);
                if (previous != null && (previous.rowEnd() != rows || previous.columnStart() != start || previous.columnEnd() != col + 1)) {
                    throw new IllegalArgumentException("Non-rectangular grid area: " + name);
                }
                areas.put(name, new GridArea(name, previous == null ? rows : previous.rowStart(), rows + 1, start, col + 1));
            }
        }
        if (rows == 0) throw new IllegalArgumentException("Expected grid rows or none");
        layout.gridAreas(areas.values().toArray(GridArea[]::new)).gridTemplateAreaSize(rows, columns);
    }

    static GridTemplate tracks(String value) {
        if (value.equalsIgnoreCase("none")) return GridTemplate.empty();
        GridTemplate result = template(value.toLowerCase(Locale.ROOT), true);
        for (GridTemplate.Entry entry : result.entries()) {
            if (entry instanceof GridTemplate.RepeatEntry repeat && repeat.mode() != GridTemplate.RepeatMode.COUNT) {
                requireFixedSizes(result);
                break;
            }
        }
        return result;
    }

    private static void requireFixedSizes(GridTemplate template) {
        for (GridTemplate.Entry entry : template.entries()) {
            if (entry instanceof GridTemplate.RepeatEntry repeat) requireFixedSizes(repeat.template());
            if (entry instanceof GridTemplate.TrackEntry item) {
                Track track = item.track();
                if (track.minKind() != Track.MinKind.PX && track.minKind() != Track.MinKind.PERCENT
                    && track.maxKind() != Track.MaxKind.PX && track.maxKind() != Track.MaxKind.PERCENT) {
                    throw new IllegalArgumentException("Auto repetition requires fixed track sizes");
                }
            }
        }
    }

    private static GridTemplate template(String value, boolean allowRepeat) {
        List<String> tokens = GcssParser.splitValues(value);
        if (tokens.isEmpty()) throw new IllegalArgumentException("Expected grid tracks");
        GridTemplate.Entry[] entries = new GridTemplate.Entry[tokens.size()];
        for (int i = 0; i < entries.length; i++) {
            String token = tokens.get(i);
            if (allowRepeat && token.startsWith("repeat(") && token.endsWith(")")) {
                int comma = token.indexOf(',');
                if (comma < 0) throw new IllegalArgumentException("Expected repeat(count, tracks)");
                String count = token.substring(7, comma).strip();
                GridTemplate group = template(token.substring(comma + 1, token.length() - 1).strip(), false);
                entries[i] = switch (count) {
                    case "auto-fit" -> GridTemplate.autoFit(group);
                    case "auto-fill" -> GridTemplate.autoFill(group);
                    default -> GridTemplate.repeat(Integer.parseInt(count), group);
                };
            } else entries[i] = GridTemplate.track(track(token));
        }
        return GridTemplate.of(entries);
    }

    private static Track track(String token) {
        if (token.startsWith("minmax(") && token.endsWith(")")) {
            var args = new GcssSource(token.substring(7, token.length() - 1));
            String min = args.readUntil(",");
            if (!args.take(',')) throw new IllegalArgumentException("Expected minmax(min, max)");
            String max = args.readUntil(",");
            if (!args.atEnd()) throw new IllegalArgumentException("Expected minmax(min, max)");
            return Track.minmax(trackSize(min), trackSize(max));
        }
        if (token.startsWith("fit-content(") && token.endsWith(")")) {
            return Track.fitContent(GcssUnits.length(token.substring(12, token.length() - 1)));
        }
        return trackSize(token);
    }

    private static Track trackSize(String token) {
        if (token.endsWith("fr")) return Track.fr(GcssParser.number(token.substring(0, token.length() - 2)));
        if (token.equals("auto")) return Track.auto();
        if (token.equals("min-content")) return Track.minContent();
        if (token.equals("max-content")) return Track.maxContent();
        Length size = GcssUnits.length(token);
        if (size.isPercent()) return Track.percent(size.percent());
        if (size.isPx()) return Track.px(size.pixels());
        if (size.isCalc()) return Track.calc(size);
        throw new IllegalArgumentException("Unsupported grid track size: " + token);
    }
}
