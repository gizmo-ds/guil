package dev.aika.guil.internal.grid;

import dev.aika.guil.*;
import dev.aika.guil.internal.MutableStyle;
import dev.aika.guil.internal.NodeState;

import java.util.ArrayList;
import java.util.List;

/**
 * CSS Grid item placement algorithm matching Taffy v0.12.2 {@code placement.rs}.
 */
public final class GridPlacementEngine {

    private GridPlacementEngine() {
    }

    public record OzPlacement(int startKind, int startVal, int endKind, int endVal) {
        static final int AUTO = 0;
        static final int LINE = 1;
        static final int SPAN = 2;

        boolean isDefinite() {
            return startKind == LINE || endKind == LINE;
        }

        int[] resolveDefiniteGridLines() {
            if (startKind == LINE && endKind == LINE) {
                if (startVal == endVal) {
                    return new int[] { startVal, startVal + 1 };
                } else if (startVal > endVal) {
                    return new int[] { endVal, startVal };
                } else {
                    return new int[] { startVal, endVal };
                }
            }
            if (startKind == LINE && endKind == SPAN) {
                return new int[] { startVal, startVal + endVal };
            }
            if (startKind == LINE) {
                return new int[] { startVal, startVal + 1 };
            }
            if (endKind == LINE && startKind == SPAN) {
                return new int[] { endVal - startVal, endVal };
            }
            if (endKind == LINE) {
                return new int[] { endVal - 1, endVal };
            }
            throw new IllegalStateException("Not a definite grid placement");
        }

        int indefiniteSpan() {
            if (startKind == SPAN) return startVal;
            if (endKind == SPAN) return endVal;
            return 1;
        }

        int[] resolveAbsPos(int explicitCount, boolean mirrorRtl) {
            int s = Integer.MIN_VALUE;
            int e = Integer.MIN_VALUE;
            if (startKind == LINE && endKind == LINE) {
                if (startVal == endVal) {
                    s = startVal;
                    e = startVal + 1;
                } else if (startVal > endVal) {
                    s = endVal;
                    e = startVal;
                } else {
                    s = startVal;
                    e = endVal;
                }
            } else if (startKind == LINE && endKind == SPAN) {
                s = startVal;
                e = startVal + endVal;
            } else if (startKind == LINE) {
                s = startVal;
            } else if (endKind == LINE && startKind == SPAN) {
                s = endVal - startVal;
                e = endVal;
            } else if (endKind == LINE) {
                e = endVal;
            }

            if (mirrorRtl) {
                int ns = e == Integer.MIN_VALUE ? Integer.MIN_VALUE : (explicitCount - e);
                int ne = s == Integer.MIN_VALUE ? Integer.MIN_VALUE : (explicitCount - s);
                return new int[] { ns, ne };
            }
            return new int[] { s, e };
        }
    }

    public static OzPlacement toOriginZero(NamedLineResolver.NonNamedPlacement[] pair, int explicitCount) {
        int sk = switch (pair[0].kind) {
            case AUTO -> OzPlacement.AUTO;
            case LINE -> OzPlacement.LINE;
            case SPAN -> OzPlacement.SPAN;
        };
        int sv = pair[0].kind == NamedLineResolver.NonNamedPlacement.Kind.LINE
            ? GridCoordinates.gridLineToOriginZero(pair[0].value, explicitCount)
            : pair[0].value;
        int ek = switch (pair[1].kind) {
            case AUTO -> OzPlacement.AUTO;
            case LINE -> OzPlacement.LINE;
            case SPAN -> OzPlacement.SPAN;
        };
        int ev = pair[1].kind == NamedLineResolver.NonNamedPlacement.Kind.LINE
            ? GridCoordinates.gridLineToOriginZero(pair[1].value, explicitCount)
            : pair[1].value;
        return new OzPlacement(sk, sv, ek, ev);
    }

    public static void placeGridItems(
        CellOccupancyMatrix matrix,
        ArrayList<GridItem> items,
        List<NodeState> children,
        Direction direction,
        GridAutoFlow flow,
        Align alignItems,
        Align justifyItems,
        NamedLineResolver resolver
    ) {
        boolean primaryIsRow = (flow == GridAutoFlow.COLUMN || flow == GridAutoFlow.COLUMN_DENSE);
        boolean isDense = (flow == GridAutoFlow.ROW_DENSE || flow == GridAutoFlow.COLUMN_DENSE);
        int explicitCols = matrix.columns.explicit;
        int explicitRows = matrix.rows.explicit;

        int childCount = children.size();
        OzPlacement[] colPlacements = new OzPlacement[childCount];
        OzPlacement[] rowPlacements = new OzPlacement[childCount];
        boolean[] inFlow = new boolean[childCount];

        for (int i = 0; i < childCount; i++) {
            MutableStyle cs = children.get(i).style;
            if (cs.display == Display.NONE || cs.position == Position.ABSOLUTE) {
                continue;
            }
            inFlow[i] = true;
            colPlacements[i] = toOriginZero(resolver.resolveColumnNames(cs.gridColumnStart, cs.gridColumnEnd), explicitCols);
            rowPlacements[i] = toOriginZero(resolver.resolveRowNames(cs.gridRowStart, cs.gridRowEnd), explicitRows);
        }

        // 1. Place definitely positioned items
        for (int i = 0; i < childCount; i++) {
            if (!inFlow[i]) continue;
            OzPlacement colP = colPlacements[i];
            OzPlacement rowP = rowPlacements[i];
            if (!colP.isDefinite() || !rowP.isDefinite()) continue;

            OzPlacement pP = primaryIsRow ? rowP : colP;
            OzPlacement sP = primaryIsRow ? colP : rowP;
            int[] pSpan = maybeMirror(pP.resolveDefiniteGridLines(), !primaryIsRow, direction, explicitCols);
            int[] sSpan = maybeMirror(sP.resolveDefiniteGridLines(), primaryIsRow, direction, explicitCols);

            recordPlacement(
                matrix, items, children.get(i), i,
                alignItems, justifyItems, primaryIsRow,
                pSpan[0], pSpan[1], sSpan[0], sSpan[1],
                CellOccupancyMatrix.DEFINITELY_PLACED
            );
        }

        // 2. Place items with definite secondary axis
        for (int i = 0; i < childCount; i++) {
            if (!inFlow[i]) continue;
            OzPlacement pP = primaryIsRow ? rowPlacements[i] : colPlacements[i];
            OzPlacement sP = primaryIsRow ? colPlacements[i] : rowPlacements[i];
            if (!sP.isDefinite() || pP.isDefinite()) continue;

            int[] placed = placeDefiniteSecondary(matrix, pP, sP, primaryIsRow, isDense, direction, explicitCols);
            recordPlacement(
                matrix, items, children.get(i), i,
                alignItems, justifyItems, primaryIsRow,
                placed[0], placed[1], placed[2], placed[3],
                CellOccupancyMatrix.AUTO_PLACED
            );
        }

        // 4. Place remaining items
        boolean primaryReversed = direction == Direction.RTL && !primaryIsRow;
        boolean secondaryReversed = direction == Direction.RTL && primaryIsRow;

        int pGridStart = matrix.trackCounts(primaryIsRow).implicitStartLine();
        int pGridEnd = matrix.trackCounts(primaryIsRow).implicitEndLine();
        int sGridStart = matrix.trackCounts(!primaryIsRow).implicitStartLine();
        int sGridEnd = matrix.trackCounts(!primaryIsRow).implicitEndLine();

        int startP = searchStartLine(pGridStart, pGridEnd, primaryReversed);
        int startS = searchStartLine(sGridStart, sGridEnd, secondaryReversed);
        int curP = startP;
        int curS = startS;

        for (int i = 0; i < childCount; i++) {
            if (!inFlow[i]) continue;
            OzPlacement pP = primaryIsRow ? rowPlacements[i] : colPlacements[i];
            OzPlacement sP = primaryIsRow ? colPlacements[i] : rowPlacements[i];
            if (sP.isDefinite()) continue;

            int[] placed = placeIndefinite(matrix, pP, sP, primaryIsRow, isDense, curP, curS, direction, explicitCols);
            recordPlacement(
                matrix, items, children.get(i), i,
                alignItems, justifyItems, primaryIsRow,
                placed[0], placed[1], placed[2], placed[3],
                CellOccupancyMatrix.AUTO_PLACED
            );

            if (isDense) {
                curP = startP;
                curS = startS;
            } else {
                curP = primaryReversed ? placed[0] : placed[1];
                curS = placed[2];
            }
        }
    }

    private static int searchStartLine(int start, int end, boolean reversed) {
        return reversed ? (end - 1) : start;
    }

    private static int advance(int pos, boolean reversed) {
        return reversed ? (pos - 1) : (pos + 1);
    }

    private static int[] resolveIndefiniteSpan(int pos, int span, boolean reversed) {
        return reversed ? new int[] { pos - span + 1, pos + 1 } : new int[] { pos, pos + span };
    }

    private static int[] maybeMirror(int[] span, boolean isHorizontal, Direction dir, int explicitCols) {
        if (isHorizontal && dir == Direction.RTL) {
            return new int[] { explicitCols - span[1], explicitCols - span[0] };
        }
        return span;
    }

    private static int[] placeDefiniteSecondary(
        CellOccupancyMatrix matrix,
        OzPlacement pP,
        OzPlacement sP,
        boolean primaryIsRow,
        boolean isDense,
        Direction direction,
        int explicitCols
    ) {
        boolean pRev = direction == Direction.RTL && !primaryIsRow;
        int pGridStart = matrix.trackCounts(primaryIsRow).implicitStartLine();
        int pGridEnd = matrix.trackCounts(primaryIsRow).implicitEndLine();

        int[] sSpan = maybeMirror(sP.resolveDefiniteGridLines(), primaryIsRow, direction, explicitCols);
        int startPos;
        if (isDense) {
            startPos = searchStartLine(pGridStart, pGridEnd, pRev);
        } else {
            int lookup = pRev
                ? Integer.MIN_VALUE // first_of_type only needed when reversed; handled below
                : matrix.lastOfType(!primaryIsRow, sSpan[0], CellOccupancyMatrix.AUTO_PLACED);
            if (pRev) {
                // fallback to searchStartLine or firstOfType
                startPos = searchStartLine(pGridStart, pGridEnd, true);
            } else {
                startPos = lookup != Integer.MIN_VALUE ? lookup : searchStartLine(pGridStart, pGridEnd, false);
            }
        }

        int pSpanLen = pP.indefiniteSpan();
        int pos = startPos;
        while (true) {
            int[] pSpan = resolveIndefiniteSpan(pos, pSpanLen, pRev);
            if (matrix.lineAreaIsUnoccupied(primaryIsRow, pSpan[0], pSpan[1], sSpan[0], sSpan[1])) {
                return new int[] { pSpan[0], pSpan[1], sSpan[0], sSpan[1] };
            }
            pos = advance(pos, pRev);
        }
    }

    private static int[] placeIndefinite(
        CellOccupancyMatrix matrix,
        OzPlacement pP,
        OzPlacement sP,
        boolean primaryIsRow,
        boolean isDense,
        int curP,
        int curS,
        Direction direction,
        int explicitCols
    ) {
        boolean pRev = direction == Direction.RTL && !primaryIsRow;
        boolean sRev = direction == Direction.RTL && primaryIsRow;

        int pGridStart = matrix.trackCounts(primaryIsRow).implicitStartLine();
        int pGridEnd = matrix.trackCounts(primaryIsRow).implicitEndLine();
        int pStartPos = searchStartLine(pGridStart, pGridEnd, pRev);
        int sSpanLen = sP.indefiniteSpan();

        if (pP.isDefinite()) {
            int[] pSpan = maybeMirror(pP.resolveDefiniteGridLines(), !primaryIsRow, direction, explicitCols);
            int sIdx = isDense
                ? searchStartLine(matrix.trackCounts(!primaryIsRow).implicitStartLine(), matrix.trackCounts(!primaryIsRow).implicitEndLine(), sRev)
                : ((pRev ? pSpan[0] > curP : pSpan[0] < curP) ? advance(curS, sRev) : curS);
            while (true) {
                int[] sSpan = resolveIndefiniteSpan(sIdx, sSpanLen, sRev);
                if (matrix.lineAreaIsUnoccupied(primaryIsRow, pSpan[0], pSpan[1], sSpan[0], sSpan[1])) {
                    return new int[] { pSpan[0], pSpan[1], sSpan[0], sSpan[1] };
                }
                sIdx = advance(sIdx, sRev);
            }
        } else {
            int pSpanLen = pP.indefiniteSpan();
            int pIdx = curP;
            int sIdx = curS;
            while (true) {
                int[] pSpan = resolveIndefiniteSpan(pIdx, pSpanLen, pRev);
                int[] sSpan = resolveIndefiniteSpan(sIdx, sSpanLen, sRev);
                boolean outOfBounds = pRev ? (pSpan[0] < pGridStart) : (pSpan[1] > pGridEnd);
                if (outOfBounds) {
                    sIdx = advance(sIdx, sRev);
                    pIdx = pStartPos;
                    continue;
                }
                if (matrix.lineAreaIsUnoccupied(primaryIsRow, pSpan[0], pSpan[1], sSpan[0], sSpan[1])) {
                    return new int[] { pSpan[0], pSpan[1], sSpan[0], sSpan[1] };
                }
                pIdx = advance(pIdx, pRev);
            }
        }
    }

    private static void recordPlacement(
        CellOccupancyMatrix matrix,
        ArrayList<GridItem> items,
        NodeState node,
        int order,
        Align alignItems,
        Align justifyItems,
        boolean primaryIsRow,
        int pStart, int pEnd,
        int sStart, int sEnd,
        byte state
    ) {
        matrix.markAreaAs(primaryIsRow, pStart, pEnd, sStart, sEnd, state);
        int colStart = primaryIsRow ? sStart : pStart;
        int colEnd = primaryIsRow ? sEnd : pEnd;
        int rowStart = primaryIsRow ? pStart : sStart;
        int rowEnd = primaryIsRow ? pEnd : sEnd;
        items.add(new GridItem(node, order, colStart, colEnd, rowStart, rowEnd, alignItems, justifyItems));
    }
}
