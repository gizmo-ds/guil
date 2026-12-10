package dev.aika.guil;

import java.util.List;
import java.util.Objects;

/**
 * Immutable detailed Grid layout snapshot for one laid-out Grid container, mirroring Taffy's
 * {@code DetailedGridInfo}.
 *
 * <p>Exposes the resolved track geometry of both axes (used offsets/sizes, named lines) and the
 * resolved area of every in-flow item, so callers can reproduce the upstream
 * {@code resolved-rows}/{@code resolved-columns} fixture attributes and inspect item placement.
 *
 * <p>Obtained from {@link Node#detailedGridInfo()}; the snapshot is published together with the
 * node's {@link Layout}. It is {@code null} before the first layout and when the last committed
 * pass laid out a childless Grid, a different display type, or a hidden subtree. A failed pass
 * preserves the previously published snapshot.
 */
public record DetailedGridInfo(
    DetailedGridTracksInfo rows,
    DetailedGridTracksInfo columns,
    List<DetailedGridItemsInfo> items
) {

    public DetailedGridInfo {
        Objects.requireNonNull(rows, "rows");
        Objects.requireNonNull(columns, "columns");
        items = List.copyOf(items);
    }

    /** Resolved {@code grid-template-rows} equivalent at zoom {@code 1}. */
    public String gridTemplateRows() {
        return rows.resolvedTrackList();
    }

    /** Resolved {@code grid-template-columns} equivalent at zoom {@code 1}. */
    public String gridTemplateColumns() {
        return columns.resolvedTrackList();
    }

    /**
     * Border-box relative area occupied by the in-flow item at {@code itemIndex} (document order),
     * or {@code null} when the index is out of range or a resolved line falls outside the grid.
     *
     * <p>Matches Taffy's {@code item_grid_area}: the area spans from the start line of the first
     * spanned track to the end line of the last one, so gutters/gaps inside a span are included
     * while the surrounding gaps are not.
     */
    public Rect itemGridArea(int itemIndex) {
        if (itemIndex < 0 || itemIndex >= items.size()) {
            return null;
        }
        DetailedGridItemsInfo item = items.get(itemIndex);
        int firstColumn = item.columnStart() - 1;
        int lastColumn = item.columnEnd() - 2;
        int firstRow = item.rowStart() - 1;
        int lastRow = item.rowEnd() - 2;
        if (firstColumn < 0 || lastColumn < 0 || firstColumn >= columns.positions().size() || lastColumn >= columns.positions().size()) {
            return null;
        }
        if (firstRow < 0 || lastRow < 0 || firstRow >= rows.positions().size() || lastRow >= rows.positions().size()) {
            return null;
        }
        GridTrackExtent startColumn = columns.positions().get(firstColumn);
        GridTrackExtent endColumn = columns.positions().get(lastColumn);
        GridTrackExtent firstRowExtent = rows.positions().get(firstRow);
        GridTrackExtent lastRowExtent = rows.positions().get(lastRow);
        float left = Math.min(startColumn.start(), endColumn.start());
        float right = Math.max(startColumn.end(), endColumn.end());
        float top = firstRowExtent.start();
        float bottom = lastRowExtent.end();
        return new Rect(left, top, right - left, bottom - top);
    }
}
