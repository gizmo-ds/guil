package dev.aika.guil.internal.grid;

import dev.aika.guil.*;
import dev.aika.guil.internal.MutableStyle;
import dev.aika.guil.internal.NodeState;

import java.util.List;

/**
 * Implicit grid track count estimation matching Taffy v0.12.2 {@code implicit_grid.rs}.
 */
public final class ImplicitGrid {

    private ImplicitGrid() {
    }

    public static GridTrackCounts[] computeGridSizeEstimate(
        int explicitColCount,
        int explicitRowCount,
        Direction direction,
        List<NodeState> children
    ) {
        int colMin = 0, colMax = 0, colMaxSpan = 0;
        int rowMin = 0, rowMax = 0, rowMaxSpan = 0;

        for (NodeState child : children) {
            MutableStyle cs = child.style;
            if (cs.display == Display.NONE || cs.position == Position.ABSOLUTE) {
                continue;
            }
            int[] colRes = childMinLineMaxLineSpan(cs.gridColumnStart, cs.gridColumnEnd, explicitColCount);
            int[] rowRes = childMinLineMaxLineSpan(cs.gridRowStart, cs.gridRowEnd, explicitRowCount);

            int childColMin = colRes[0];
            int childColMax = colRes[1];
            int childColSpan = colRes[2];

            if (direction == Direction.RTL && (childColMin != 0 || childColMax != 0)) {
                int mirroredMin = explicitColCount - childColMax;
                int mirroredMax = explicitColCount - childColMin;
                childColMin = mirroredMin;
                childColMax = mirroredMax;
            }

            colMin = Math.min(colMin, childColMin);
            colMax = Math.max(colMax, childColMax);
            colMaxSpan = Math.max(colMaxSpan, childColSpan);

            rowMin = Math.min(rowMin, rowRes[0]);
            rowMax = Math.max(rowMax, rowRes[1]);
            rowMaxSpan = Math.max(rowMaxSpan, rowRes[2]);
        }

        int negCol = GridCoordinates.impliedNegativeImplicitTracks(colMin);
        int posCol = GridCoordinates.impliedPositiveImplicitTracks(colMax, explicitColCount);
        if (negCol + explicitColCount + posCol < colMaxSpan) {
            posCol = colMaxSpan - explicitColCount - negCol;
        }

        int negRow = GridCoordinates.impliedNegativeImplicitTracks(rowMin);
        int posRow = GridCoordinates.impliedPositiveImplicitTracks(rowMax, explicitRowCount);
        if (negRow + explicitRowCount + posRow < rowMaxSpan) {
            posRow = rowMaxSpan - explicitRowCount - negRow;
        }

        return new GridTrackCounts[] {
            new GridTrackCounts(negCol, explicitColCount, posCol),
            new GridTrackCounts(negRow, explicitRowCount, posRow)
        };
    }

    private static int[] childMinLineMaxLineSpan(GridPlacement start, GridPlacement end, int explicitCount) {
        int ozStartKind = start.kind() == GridPlacement.Kind.LINE ? 1 : (start.kind() == GridPlacement.Kind.SPAN ? 2 : 0);
        int ozStartVal = start.kind() == GridPlacement.Kind.LINE
            ? GridCoordinates.gridLineToOriginZero(start.value(), explicitCount)
            : (start.kind() == GridPlacement.Kind.SPAN ? Math.min(start.value(), GridCoordinates.MAX_GRID_TRACKS) : 0);

        int ozEndKind = end.kind() == GridPlacement.Kind.LINE ? 1 : (end.kind() == GridPlacement.Kind.SPAN ? 2 : 0);
        int ozEndVal = end.kind() == GridPlacement.Kind.LINE
            ? GridCoordinates.gridLineToOriginZero(end.value(), explicitCount)
            : (end.kind() == GridPlacement.Kind.SPAN ? Math.min(end.value(), GridCoordinates.MAX_GRID_TRACKS) : 0);

        // Named placements are ignored in initial estimate
        if (start.kind() == GridPlacement.Kind.NAMED_LINE) {
            ozStartKind = 0; ozStartVal = 0;
        } else if (start.kind() == GridPlacement.Kind.NAMED_SPAN) {
            ozStartKind = 2; ozStartVal = 1;
        }
        if (end.kind() == GridPlacement.Kind.NAMED_LINE) {
            ozEndKind = 0; ozEndVal = 0;
        } else if (end.kind() == GridPlacement.Kind.NAMED_SPAN) {
            ozEndKind = 2; ozEndVal = 1;
        }

        int min;
        int max;
        int span;
        if (ozStartKind == 1 && ozEndKind == 1) {
            if (ozStartVal == ozEndVal) {
                min = ozStartVal;
                max = ozStartVal + 1;
            } else {
                min = Math.min(ozStartVal, ozEndVal);
                max = Math.max(ozStartVal, ozEndVal);
            }
            span = 1;
        } else if (ozStartKind == 1 && ozEndKind == 0) {
            min = ozStartVal;
            max = ozStartVal + 1;
            span = 1;
        } else if (ozStartKind == 1 && ozEndKind == 2) {
            min = ozStartVal;
            max = ozStartVal + ozEndVal;
            span = 1;
        } else if (ozStartKind == 0 && ozEndKind == 1) {
            min = ozEndVal;
            max = ozEndVal;
            span = 1;
        } else if (ozStartKind == 2 && ozEndKind == 1) {
            min = ozEndVal - ozStartVal;
            max = ozEndVal;
            span = 1;
        } else {
            min = 0;
            max = 0;
            if (ozStartKind == 2) span = ozStartVal;
            else if (ozEndKind == 2) span = ozEndVal;
            else span = 1;
        }

        return new int[] {
            Math.max(min, GridCoordinates.MIN_OZ_LINE),
            Math.min(max, GridCoordinates.MAX_OZ_LINE),
            span
        };
    }
}
