package dev.aika.guil.internal.grid;

import dev.aika.guil.GridArea;
import dev.aika.guil.GridPlacement;
import dev.aika.guil.GridTemplate;
import dev.aika.guil.internal.IntArrayList;
import dev.aika.guil.internal.MutableStyle;

import java.util.HashMap;
import java.util.Map;

/**
 * Resolves named grid lines and areas into numeric placements matching Taffy v0.16 {@code named.rs}.
 *
 * <p>Explicit line names and the implicit {@code <area>-start}/{@code <area>-end} edges of named
 * areas are stored separately, as upstream does. A bare custom identifier resolves to the edge of a
 * named area before it resolves to a line carrying that exact name, and lines are counted in
 * OriginZero coordinates so that insufficient matches continue into the implicit grid in the
 * direction of the span.
 */
public final class NamedLineResolver {

    /** Receives every explicitly written line name of a template together with its grid line. */
    @FunctionalInterface
    interface LineNameSink {
        void accept(int line, String name);
    }

    public static final class NonNamedPlacement {
        public enum Kind {
            AUTO(GridPlacementEngine.OzPlacement.AUTO),
            LINE(GridPlacementEngine.OzPlacement.LINE),
            SPAN(GridPlacementEngine.OzPlacement.SPAN);

            /** The matching {@link GridPlacementEngine.OzPlacement} kind, so no lookup table is needed. */
            final int code;

            Kind(int code) {
                this.code = code;
            }
        }
        public static final NonNamedPlacement AUTO = new NonNamedPlacement(Kind.AUTO, 0);

        public final Kind kind;
        public final int value;

        public NonNamedPlacement(Kind kind, int value) {
            this.kind = kind;
            this.value = value;
        }

        public static NonNamedPlacement line(int line) {
            return new NonNamedPlacement(Kind.LINE, line);
        }

        public static NonNamedPlacement span(int span) {
            return new NonNamedPlacement(Kind.SPAN, span);
        }
    }

    /**
     * The first line naming each edge of a named grid area, in one-based CSS grid line
     * coordinates. A value of 0 means that no such line exists.
     */
    private static final class AreaLines {
        int rowStart;
        int rowEnd;
        int columnStart;
        int columnEnd;
    }

    private final Map<String, IntArrayList> rowLines = new HashMap<>();
    private final Map<String, IntArrayList> columnLines = new HashMap<>();
    private final Map<String, AreaLines> areas = new HashMap<>();
    public final int areaColumnCount;
    public final int areaRowCount;
    private int explicitColumnCount = 0;
    private int explicitRowCount = 0;

    public NamedLineResolver(MutableStyle style, int columnAutoRepetitions, int rowAutoRepetitions) {
        int areaCols = 0;
        int areaRows = 0;
        for (GridArea area : style.gridAreas) {
            areaCols = Math.max(areaCols, Math.max(area.columnEnd(), 1) - 1);
            areaRows = Math.max(areaRows, Math.max(area.rowEnd(), 1) - 1);
            AreaLines lines = new AreaLines();
            lines.rowStart = area.rowStart();
            lines.rowEnd = area.rowEnd();
            lines.columnStart = area.columnStart();
            lines.columnEnd = area.columnEnd();
            areas.put(area.name(), lines);
        }
        // The template may be larger than the extent of the named areas because trailing cells may
        // be anonymous (`.`), so the explicit template size takes precedence when it is known.
        this.areaColumnCount = Math.max(areaCols, style.gridTemplateAreaColumnCount);
        this.areaRowCount = Math.max(areaRows, style.gridTemplateAreaRowCount);

        collectTemplateLineNames(style.columnTemplate, columnAutoRepetitions, columnLines, false);
        collectTemplateLineNames(style.rowTemplate, rowAutoRepetitions, rowLines, true);

        sortAndDedup(columnLines);
        sortAndDedup(rowLines);
    }

    private void collectTemplateLineNames(
        GridTemplate template,
        int autoRepetitions,
        Map<String, IntArrayList> target,
        boolean isRowAxis
    ) {
        walkTemplateLineNames(template, autoRepetitions, (line, name) -> upsertLineName(target, name, line, isRowAxis));
    }

    /**
     * Walks a template in source order, reporting every explicitly written line name with the grid
     * line it sits on (one-based). {@code repeat()} is expanded, and the walk stops once it leaves
     * the limited grid so overlarge templates stay cheap.
     */
    static void walkTemplateLineNames(GridTemplate template, int autoRepetitions, LineNameSink sink) {
        walkTemplateEntries(template, autoRepetitions, 1, sink);
    }

    private static int walkTemplateEntries(
        GridTemplate template,
        int autoRepetitions,
        int currentLine,
        LineNameSink sink
    ) {
        if (template == null || template.isEmpty()) {
            return currentLine;
        }
        int lastLine = GridCoordinates.MAX_GRID_TRACKS + 1;
        for (GridTemplate.Entry entry : template.entries()) {
            if (currentLine > lastLine) {
                return currentLine;
            }
            if (entry instanceof GridTemplate.LineEntry lineEntry) {
                for (String name : lineEntry.names()) {
                    sink.accept(currentLine, name);
                }
            } else if (entry instanceof GridTemplate.TrackEntry) {
                currentLine += 1;
            } else if (entry instanceof GridTemplate.RepeatEntry repeat) {
                int count = repeat.mode() == GridTemplate.RepeatMode.COUNT ? repeat.count() : autoRepetitions;
                for (int repetition = 0; repetition < count; repetition++) {
                    if (currentLine > lastLine) {
                        return currentLine;
                    }
                    currentLine = walkTemplateEntries(repeat.template(), autoRepetitions, currentLine, sink);
                }
            }
        }
        return currentLine;
    }

    /**
     * Records a line name at the given line. A line named {@code foo-start}/{@code foo-end} is also
     * the edge of the (implicitly) named area {@code foo}: it is recorded as such if it is the first
     * such line, and the area's own edge line is seeded into the line name's positions when the
     * entry is created.
     */
    private void upsertLineName(Map<String, IntArrayList> map, String name, int line, boolean isRowAxis) {
        int areaLine = 0;
        String areaName = null;
        boolean endEdge = false;
        if (name.endsWith("-start")) {
            areaName = name.substring(0, name.length() - "-start".length());
        } else if (name.endsWith("-end")) {
            areaName = name.substring(0, name.length() - "-end".length());
            endEdge = true;
        }
        if (areaName != null && !areaName.isEmpty()) {
            AreaLines lines = areas.get(areaName);
            if (lines == null) {
                lines = new AreaLines();
                areas.put(areaName, lines);
            }
            int existing = isRowAxis
                ? (endEdge ? lines.rowEnd : lines.rowStart)
                : (endEdge ? lines.columnEnd : lines.columnStart);
            areaLine = existing;
            int updated = existing == 0 ? line : Math.min(existing, line);
            if (isRowAxis) {
                if (endEdge) {
                    lines.rowEnd = updated;
                } else {
                    lines.rowStart = updated;
                }
            } else {
                if (endEdge) {
                    lines.columnEnd = updated;
                } else {
                    lines.columnStart = updated;
                }
            }
        }

        IntArrayList list = map.get(name);
        if (list == null) {
            list = new IntArrayList(2);
            map.put(name, list);
            if (areaLine != 0) {
                list.add(areaLine);
            }
        }
        list.add(line);
    }

    private static void sortAndDedup(Map<String, IntArrayList> map) {
        for (IntArrayList list : map.values()) {
            if (list.size() <= 1) continue;
            list.sort();
            int write = 1;
            for (int read = 1; read < list.size(); read++) {
                if (list.getInt(read) != list.getInt(write - 1)) {
                    list.set(write++, list.getInt(read));
                }
            }
            if (write < list.size()) {
                list.removeElements(write, list.size());
            }
        }
    }

    public void setExplicitColumnCount(int count) {
        this.explicitColumnCount = count;
    }

    public void setExplicitRowCount(int count) {
        this.explicitRowCount = count;
    }

    public NonNamedPlacement[] resolveRowNames(GridPlacement start, GridPlacement end) {
        return resolveLineNames(start, end, true);
    }

    public NonNamedPlacement[] resolveColumnNames(GridPlacement start, GridPlacement end) {
        return resolveLineNames(start, end, false);
    }

    private NonNamedPlacement[] resolveLineNames(GridPlacement start, GridPlacement end, boolean isRow) {
        NonNamedPlacement resolvedStart = resolveNamedSide(start, isRow, true);
        NonNamedPlacement resolvedEnd = resolveNamedSide(end, isRow, false);
        int explicitCount = explicitCount(isRow);

        // If a line and a named span meet, the span is counted from the resolved line. Otherwise
        // the named span contributes a span of one track.
        if (resolvedStart.kind == NonNamedPlacement.Kind.LINE && resolvedStart.value != 0
            && end.kind() == GridPlacement.Kind.NAMED_SPAN) {
            int afterStartLine = GridCoordinates.gridLineToOriginZero(resolvedStart.value, explicitCount) + 1;
            int endLine = nthLineForwards(
                linesNamed(end.name(), isRow), afterStartLine, Math.max(end.value(), 1), explicitCount);
            resolvedEnd = NonNamedPlacement.line(originZeroToGridLine(endLine, explicitCount));
        } else if (start.kind() == GridPlacement.Kind.NAMED_SPAN
            && resolvedEnd.kind == NonNamedPlacement.Kind.LINE && resolvedEnd.value != 0) {
            int beforeEndLine = GridCoordinates.gridLineToOriginZero(resolvedEnd.value, explicitCount) - 1;
            int startLine = nthLineBackwards(
                linesNamed(start.name(), isRow), beforeEndLine, Math.max(start.value(), 1), explicitCount);
            resolvedStart = NonNamedPlacement.line(originZeroToGridLine(startLine, explicitCount));
        }

        return new NonNamedPlacement[] { autoIfZeroLine(resolvedStart), autoIfZeroLine(resolvedEnd) };
    }

    private NonNamedPlacement resolveNamedSide(GridPlacement placement, boolean isRow, boolean isStart) {
        return switch (placement.kind()) {
            case AUTO -> NonNamedPlacement.AUTO;
            case LINE -> NonNamedPlacement.line(placement.value());
            case SPAN -> NonNamedPlacement.span(placement.value());
            case NAMED_SPAN -> NonNamedPlacement.span(1);
            case NAMED_LINE -> NonNamedPlacement.line(
                findNamedLine(placement.name(), placement.value(), isRow, isStart)
            );
        };
    }

    private static NonNamedPlacement autoIfZeroLine(NonNamedPlacement placement) {
        return placement.kind == NonNamedPlacement.Kind.LINE && placement.value == 0
            ? NonNamedPlacement.AUTO
            : placement;
    }

    /**
     * Resolves a named grid line (a {@code <custom-ident>} or {@code <integer> <custom-ident>}) to
     * a CSS grid line. An index of 0 means that no index was specified.
     */
    private int findNamedLine(String name, int idx, boolean isRow, boolean isStart) {
        int explicitCount = explicitCount(isRow);
        int occurrence = Math.max(-32768, Math.min(idx, 32767));

        // A bare custom identifier first attempts to match the edge of a named grid area: the first
        // line named `<custom-ident>-start` (or `<custom-ident>-end` for an end line).
        if (occurrence == 0) {
            int areaLine = areaLine(name, isRow, isStart);
            if (areaLine != 0) {
                return originZeroToGridLine(clampOz(areaLine - 1), explicitCount);
            }
        }

        IntArrayList lines = linesNamed(name, isRow);
        if (lines == null && occurrence > 0) {
            // GUIL models `grid-area: <name>` as `namedLine(name, 1)`, while upstream resolves it
            // directly to the area's edges. Fall back to the edge only when no explicit line carries
            // that name, so `<integer> <custom-ident>` keeps its line-list semantics.
            int areaEdge = areaLine(name, isRow, isStart);
            if (areaEdge != 0) {
                return originZeroToGridLine(clampOz(areaEdge - 1), explicitCount);
            }
        }
        int line = occurrence >= 0
            ? nthLineForwards(lines, 0, Math.max(occurrence, 1), explicitCount)
            : nthLineBackwards(lines, explicitCount, -occurrence, explicitCount);
        return originZeroToGridLine(line, explicitCount);
    }

    private int areaLine(String areaName, boolean isRow, boolean isStart) {
        AreaLines lines = areas.get(areaName);
        if (lines == null) {
            return 0;
        }
        if (isRow) {
            return isStart ? lines.rowStart : lines.rowEnd;
        }
        return isStart ? lines.columnStart : lines.columnEnd;
    }

    /**
     * The sorted lines with the passed name. A line generated by a grid area is included in the
     * lines of its name when no line has been explicitly given that name.
     */
    private IntArrayList linesNamed(String name, boolean isRow) {
        IntArrayList lines = (isRow ? rowLines : columnLines).get(name);
        if (lines != null) {
            return lines;
        }
        String areaName = null;
        boolean endEdge = false;
        if (name.endsWith("-start")) {
            areaName = name.substring(0, name.length() - "-start".length());
        } else if (name.endsWith("-end")) {
            areaName = name.substring(0, name.length() - "-end".length());
            endEdge = true;
        }
        if (areaName != null && !areaName.isEmpty()) {
            int line = areaLine(areaName, isRow, !endEdge);
            if (line != 0) {
                IntArrayList single = new IntArrayList(1);
                single.add(line);
                return single;
            }
        }
        return null;
    }

    /**
     * The {@code n}th line in {@code lines} (searching forwards) that is not before
     * {@code firstLineOz}. If there are not enough such lines then all implicit lines after the
     * explicit grid are assumed to be in {@code lines} for the purpose of counting.
     */
    private static int nthLineForwards(IntArrayList lines, int firstLineOz, int n, int explicitCount) {
        int firstLine = Math.max(firstLineOz, 0);
        int size = lines == null ? 0 : lines.size();
        int from = 0;
        while (from < size && lines.getInt(from) - 1 < firstLine) {
            from++;
        }
        int len = size - from;
        int line;
        if (n <= len) {
            line = lines.getInt(from + n - 1) - 1;
        } else {
            line = Math.max(firstLine, explicitCount + 1) + (n - len) - 1;
        }
        return clampOz(line);
    }

    /**
     * The {@code n}th line in {@code lines} (searching backwards) that is not after
     * {@code lastLineOz}. If there are not enough such lines then all implicit lines before the
     * explicit grid are assumed to be in {@code lines} for the purpose of counting.
     */
    private static int nthLineBackwards(IntArrayList lines, int lastLineOz, int n, int explicitCount) {
        int lastLine = Math.min(lastLineOz, explicitCount);
        int size = lines == null ? 0 : lines.size();
        int to = 0;
        while (to < size && lines.getInt(to) - 1 <= lastLine) {
            to++;
        }
        int len = to;
        int line;
        if (len >= n) {
            line = lines.getInt(len - n) - 1;
        } else {
            line = Math.min(lastLine, -1) - (n - len) + 1;
        }
        return clampOz(line);
    }

    private static int clampOz(int line) {
        return Math.max(GridCoordinates.MIN_OZ_LINE, Math.min(line, GridCoordinates.MAX_OZ_LINE));
    }

    private static int originZeroToGridLine(int ozLine, int explicitTrackCount) {
        return ozLine >= 0 ? ozLine + 1 : ozLine - (explicitTrackCount + 1);
    }

    private int explicitCount(boolean isRow) {
        return isRow ? explicitRowCount : explicitColumnCount;
    }
}
