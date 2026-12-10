package dev.aika.guil.internal.grid;

import dev.aika.guil.GridArea;
import dev.aika.guil.GridPlacement;
import dev.aika.guil.GridTemplate;
import dev.aika.guil.internal.MutableStyle;
import dev.aika.guil.internal.IntArrayList;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Resolves named grid lines and areas into numeric placements matching Taffy v0.12.2 {@code named.rs}.
 */
public final class NamedLineResolver {

    public static final class NonNamedPlacement {
        public enum Kind { AUTO, LINE, SPAN }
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

    private final Map<String, IntArrayList> rowLines = new HashMap<>();
    private final Map<String, IntArrayList> columnLines = new HashMap<>();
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
            upsert(columnLines, area.name() + "-start", area.columnStart());
            upsert(columnLines, area.name() + "-end", area.columnEnd());
            upsert(rowLines, area.name() + "-start", area.rowStart());
            upsert(rowLines, area.name() + "-end", area.rowEnd());
        }
        // The template may be larger than the extent of the named areas because trailing cells may
        // be anonymous (`.`), so the explicit template size takes precedence when it is known.
        this.areaColumnCount = Math.max(areaCols, style.gridTemplateAreaColumnCount);
        this.areaRowCount = Math.max(areaRows, style.gridTemplateAreaRowCount);

        collectTemplateLineNames(style.columnTemplate, columnAutoRepetitions, columnLines);
        collectTemplateLineNames(style.rowTemplate, rowAutoRepetitions, rowLines);

        sortAndDedup(columnLines);
        sortAndDedup(rowLines);
    }

    private static void collectTemplateLineNames(
        GridTemplate template,
        int autoRepetitions,
        Map<String, IntArrayList> target
    ) {
        if (template == null || template.isEmpty()) {
            return;
        }
        int currentLine = 1;
        int lastLine = GridCoordinates.MAX_GRID_TRACKS + 1;
        List<GridTemplate.Entry> entries = template.entries();
        for (GridTemplate.Entry entry : entries) {
            if (currentLine > lastLine) return;
            if (entry instanceof GridTemplate.LineEntry le) {
                List<String> names = le.names();
                for (String name : names) {
                    upsert(target, name, currentLine);
                }
            } else if (entry instanceof GridTemplate.TrackEntry) {
                currentLine += 1;
            } else if (entry instanceof GridTemplate.RepeatEntry re) {
                int count = re.mode() == GridTemplate.RepeatMode.COUNT ? re.count() : autoRepetitions;
                List<GridTemplate.Entry> sub = re.template().entries();
                for (int r = 0; r < count; r++) {
                    for (GridTemplate.Entry se : sub) {
                        if (currentLine > lastLine) return;
                        if (se instanceof GridTemplate.LineEntry le) {
                            List<String> names = le.names();
                            for (String name : names) {
                                upsert(target, name, currentLine);
                            }
                        } else if (se instanceof GridTemplate.TrackEntry) {
                            currentLine += 1;
                        }
                    }
                }
            }
        }
    }

    private static void upsert(Map<String, IntArrayList> map, String name, int line) {
        IntArrayList list = map.get(name);
        if (list == null) {
            list = new IntArrayList(2);
            map.put(name, list);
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
        NonNamedPlacement resolvedStart = toNonNamed(start, isRow, true);
        NonNamedPlacement resolvedEnd = toNonNamed(end, isRow, false);

        if (resolvedStart.kind == NonNamedPlacement.Kind.LINE && end.kind() == GridPlacement.Kind.NAMED_SPAN) {
            int startLine = resolvedStart.value;
            int explicitCount = isRow ? explicitRowCount : explicitColumnCount;
            int normStart = startLine > 0 ? startLine : Math.max(explicitCount + 1 + startLine, 0);
            int endLine = findLineIndex(end.name(), end.value(), isRow, false, true, true, normStart);
            resolvedEnd = NonNamedPlacement.line(endLine);
        } else if (start.kind() == GridPlacement.Kind.NAMED_SPAN && resolvedEnd.kind == NonNamedPlacement.Kind.LINE) {
            int endLine = resolvedEnd.value;
            int explicitCount = isRow ? explicitRowCount : explicitColumnCount;
            int normEnd = endLine > 0 ? endLine : Math.max(explicitCount + 1 + endLine, 0);
            int startLine = findLineIndex(start.name(), start.value(), isRow, true, true, false, normEnd);
            resolvedStart = NonNamedPlacement.line(startLine);
        }

        return new NonNamedPlacement[] { autoIfZeroLine(resolvedStart), autoIfZeroLine(resolvedEnd) };
    }

    private static NonNamedPlacement autoIfZeroLine(NonNamedPlacement placement) {
        return placement.kind == NonNamedPlacement.Kind.LINE && placement.value == 0
            ? NonNamedPlacement.AUTO
            : placement;
    }

    private NonNamedPlacement toNonNamed(GridPlacement p, boolean isRow, boolean isStart) {
        return switch (p.kind()) {
            case AUTO -> NonNamedPlacement.AUTO;
            case LINE -> NonNamedPlacement.line(p.value());
            case SPAN -> NonNamedPlacement.span(p.value());
            case NAMED_SPAN -> NonNamedPlacement.span(1);
            case NAMED_LINE -> autoIfZeroLine(NonNamedPlacement.line(
                findLineIndex(p.name(), p.value(), isRow, isStart, false, false, 0)
            ));
        };
    }

    private int findLineIndex(
        String name,
        int idx,
        boolean isRow,
        boolean isStart,
        boolean hasFilter,
        boolean filterGreater,
        int threshold
    ) {
        int explicitCount = isRow ? explicitRowCount : explicitColumnCount;
        int maxOccurrence = 2 * GridCoordinates.MAX_GRID_TRACKS + 1;
        int occurrence = idx == 0 ? 1 : Math.max(-maxOccurrence, Math.min(idx, maxOccurrence));

        Map<String, IntArrayList> lookup = isRow ? rowLines : columnLines;
        IntArrayList lines = lookup.get(name);
        if (lines == null) {
            String implicitName = name + (isStart ? "-start" : "-end");
            lines = lookup.get(implicitName);
        }

        if (lines != null) {
            int from = 0;
            int to = lines.size();
            if (hasFilter) {
                if (filterGreater) {
                    while (from < to && lines.getInt(from) <= threshold) {
                        from++;
                    }
                } else {
                    while (to > from && lines.getInt(to - 1) >= threshold) {
                        to--;
                    }
                }
            }
            int len = to - from;
            int absIdx = Math.abs(occurrence);
            if (absIdx <= len) {
                return occurrence > 0
                    ? lines.getInt(from + absIdx - 1)
                    : lines.getInt(to - absIdx);
            } else {
                int remaining = (absIdx - len) * (occurrence > 0 ? 1 : -1);
                return occurrence > 0
                    ? (explicitCount + 1) + remaining
                    : -((explicitCount + 1) + remaining);
            }
        }

        return occurrence > 0
            ? (explicitCount + 1) + occurrence
            : -((explicitCount + 1) + occurrence);
    }
}
