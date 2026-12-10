package dev.aika.guil.internal.grid;

import dev.aika.guil.*;
import dev.aika.guil.internal.*;

import java.util.ArrayList;
import java.util.Comparator;

/**
 * CSS Grid layout algorithm matching Taffy v0.12.2 {@code src/compute/grid/mod.rs}.
 */
public final class GridLayout {

    private GridLayout() {
    }

    public static LayoutOutput compute(LayoutTransaction tx, NodeState node, LayoutInput inputs) {
        MutableStyle style = node.style;
        Direction direction = inputs.resolvedDirection;
        float parentW = inputs.parentWidth;
        float parentH = inputs.parentHeight;
        float ar = style.aspectRatio;

        Edges padding = FloatMath.resolveEdgesOrZero(style.paddingTop, style.paddingRight, style.paddingBottom, style.paddingLeft, parentW);
        Edges border = FloatMath.resolveEdgesOrZero(style.borderTop, style.borderRight, style.borderBottom, style.borderLeft, parentW);
        float pbW = padding.horizontalSum() + border.horizontalSum();
        float pbH = padding.verticalSum() + border.verticalSum();
        boolean contentBox = style.boxSizing == BoxSizing.CONTENT_BOX;
        float adjW = contentBox ? pbW : 0.0f;
        float adjH = contentBox ? pbH : 0.0f;

        float rawMinW = FloatMath.maybeResolve(style.minWidth, parentW);
        float rawMinH = FloatMath.maybeResolve(style.minHeight, parentH);
        float minW = FloatMath.maybeAdd(FloatMath.applyAspectRatioWidth(rawMinW, rawMinH, ar), adjW);
        float minH = FloatMath.maybeAdd(FloatMath.applyAspectRatioHeight(rawMinW, rawMinH, ar), adjH);

        float rawMaxW = FloatMath.maybeResolve(style.maxWidth, parentW);
        float rawMaxH = FloatMath.maybeResolve(style.maxHeight, parentH);
        float maxW = FloatMath.maybeAdd(FloatMath.applyAspectRatioWidth(rawMaxW, rawMaxH, ar), adjW);
        float maxH = FloatMath.maybeAdd(FloatMath.applyAspectRatioHeight(rawMaxW, rawMaxH, ar), adjH);

        float prefW = Float.NaN;
        float prefH = Float.NaN;
        if (inputs.sizingMode == LayoutInput.SIZE_INHERENT) {
            float rawW = FloatMath.maybeResolve(style.width, parentW);
            float rawH = FloatMath.maybeResolve(style.height, parentH);
            prefW = FloatMath.maybeAdd(FloatMath.applyAspectRatioWidth(rawW, rawH, ar), adjW);
            prefH = FloatMath.maybeAdd(FloatMath.applyAspectRatioHeight(rawW, rawH, ar), adjH);
        }

        float scrollGutterX = style.overflowY == Overflow.SCROLL ? style.scrollbarWidth : 0.0f;
        float scrollGutterY = style.overflowX == Overflow.SCROLL ? style.scrollbarWidth : 0.0f;
        float insetTop = padding.top() + border.top();
        float insetBottom = padding.bottom() + border.bottom() + scrollGutterY;
        float insetLeft = padding.left() + border.left() + (direction == Direction.RTL ? scrollGutterX : 0.0f);
        float insetRight = padding.right() + border.right() + (direction == Direction.LTR ? scrollGutterX : 0.0f);
        float insetW = insetLeft + insetRight;
        float insetH = insetTop + insetBottom;

        Justify alignContent = style.alignContent == Justify.AUTO ? Justify.STRETCH : style.alignContent;
        Justify justifyContent = style.justifyContent == Justify.AUTO ? Justify.STRETCH : style.justifyContent;

        float knownOrPrefW = FloatMath.or(inputs.knownWidth, prefW);
        float knownOrPrefH = FloatMath.or(inputs.knownHeight, prefH);

        AvailableSpace constrainedW = FloatMath.maybeMax(
            FloatMath.maybeClamp(FloatMath.fromOption(knownOrPrefW, inputs.availableWidth), minW, maxW), pbW);
        AvailableSpace constrainedH = FloatMath.maybeMax(
            FloatMath.maybeClamp(FloatMath.fromOption(knownOrPrefH, inputs.availableHeight), minH, maxH), pbH);

        AvailableSpace availGridW = FloatMath.maybeSub(constrainedW, insetW);
        AvailableSpace availGridH = FloatMath.maybeSub(constrainedH, insetH);

        float outerW = FloatMath.maybeMax(FloatMath.maybeClamp(knownOrPrefW, minW, maxW), pbW);
        float outerH = FloatMath.maybeMax(FloatMath.maybeClamp(knownOrPrefH, minH, maxH), pbH);
        float innerW = FloatMath.maybeSub(outerW, insetW);
        float innerH = FloatMath.maybeSub(outerH, insetH);

        if (inputs.runMode == LayoutInput.RUN_COMPUTE_SIZE) {
            if (FloatMath.isDefined(outerW) && FloatMath.isDefined(outerH)) {
                return LayoutOutput.fromOuterSize(outerW, outerH);
            }
            if (inputs.axis == LayoutInput.AXIS_HORIZONTAL && FloatMath.isDefined(outerW)) {
                return LayoutOutput.fromOuterSize(outerW, 0.0f);
            }
        }

        float autoFitW = FloatMath.maybeSub(FloatMath.maybeMax(FloatMath.maybeClamp(FloatMath.or(FloatMath.or(outerW, maxW), minW), minW, maxW), pbW), insetW);
        float autoFitH = FloatMath.maybeSub(FloatMath.maybeMax(FloatMath.maybeClamp(FloatMath.or(FloatMath.or(outerH, maxH), minH), minH, maxH), pbH), insetH);

        ExplicitGrid.AutoRepeatStrategy colStrategy = FloatMath.isDefined(FloatMath.or(outerW, maxW))
            ? ExplicitGrid.AutoRepeatStrategy.MAX_REPETITIONS_THAT_DO_NOT_OVERFLOW
            : ExplicitGrid.AutoRepeatStrategy.MIN_REPETITIONS_THAT_DO_OVERFLOW;
        ExplicitGrid.AutoRepeatStrategy rowStrategy = FloatMath.isDefined(FloatMath.or(outerH, maxH))
            ? ExplicitGrid.AutoRepeatStrategy.MAX_REPETITIONS_THAT_DO_NOT_OVERFLOW
            : ExplicitGrid.AutoRepeatStrategy.MIN_REPETITIONS_THAT_DO_OVERFLOW;

        int[] colRes = ExplicitGrid.computeExplicitGridSizeInAxis(style, autoFitW, colStrategy, false);
        int[] rowRes = ExplicitGrid.computeExplicitGridSizeInAxis(style, autoFitH, rowStrategy, true);

        NamedLineResolver nameResolver = new NamedLineResolver(style, colRes[0], rowRes[0]);
        int explicitCols = Math.min(Math.max(colRes[1], nameResolver.areaColumnCount), GridCoordinates.MAX_GRID_TRACKS);
        int explicitRows = Math.min(Math.max(rowRes[1], nameResolver.areaRowCount), GridCoordinates.MAX_GRID_TRACKS);
        nameResolver.setExplicitColumnCount(explicitCols);
        nameResolver.setExplicitRowCount(explicitRows);

        GridTrackCounts[] estCounts = ImplicitGrid.computeGridSizeEstimate(explicitCols, explicitRows, direction, node.children);

        ArrayList<GridItem> items = new ArrayList<>(node.children.size());
        CellOccupancyMatrix matrix = new CellOccupancyMatrix(estCounts[0], estCounts[1]);
        Align effAlignItems = style.alignItems == Align.AUTO ? Align.STRETCH : style.alignItems;
        Align effJustifyItems = style.justifyItems == Align.AUTO ? Align.STRETCH : style.justifyItems;
        GridPlacementEngine.placeGridItems(
            matrix, items, node.children, direction, style.gridAutoFlow,
            effAlignItems, effJustifyItems, nameResolver
        );

        GridTrackCounts finalColCounts = matrix.columns;
        GridTrackCounts finalRowCounts = matrix.rows;

        ArrayList<GridTrack> columns = new ArrayList<>();
        ArrayList<GridTrack> rows = new ArrayList<>();
        GridTrackCounts colCountsForInit = new GridTrackCounts(finalColCounts.negativeImplicit, finalColCounts.explicit, finalColCounts.positiveImplicit);
        if (direction == Direction.RTL && finalColCounts.explicit <= 1) {
            colCountsForInit.negativeImplicit = finalColCounts.positiveImplicit;
            colCountsForInit.positiveImplicit = finalColCounts.negativeImplicit;
        }
        ExplicitGrid.initializeGridTracks(columns, colCountsForInit, colRes[0], style, false, colIdx -> {
            int occIdx = direction == Direction.RTL ? rtlColOccIndex(colIdx, finalColCounts) : colIdx;
            return matrix.columnIsOccupied(occIdx);
        });
        ExplicitGrid.initializeGridTracks(rows, finalRowCounts, rowRes[0], style, true, matrix::rowIsOccupied);
        if (direction == Direction.RTL) {
            reverseNonGutterTracks(columns, finalColCounts);
        }

        GridTrackSizing.resolveItemTrackIndexes(items, finalColCounts, finalRowCounts);
        GridTrackSizing.determineIfItemCrossesFlexibleOrIntrinsicTracks(items, columns, rows);

        boolean hasBaselineItem = false;
        for (GridItem item : items) {
            if (item.alignSelf == Align.BASELINE) {
                hasBaselineItem = true;
                break;
            }
        }

        GridTrackSizing.trackSizingAlgorithm(
            tx, false, minW, maxW, justifyContent, alignContent,
            availGridW, availGridH, innerW, innerH,
            columns, rows, items,
            GridTrack::maxDefiniteValue,
            hasBaselineItem, direction
        );
        float initialColSum = sumTrackBaseSizes(columns);
        if (Float.isNaN(innerW)) innerW = initialColSum;

        // Column sizing is not re-run when only the container's width is requested, so sizing rows
        // (and thus measuring every item's height) can be skipped entirely.
        if (inputs.runMode == LayoutInput.RUN_COMPUTE_SIZE && inputs.axis == LayoutInput.AXIS_HORIZONTAL) {
            float w = FloatMath.f32Max(FloatMath.maybeClamp(initialColSum + insetW, minW, maxW), pbW);
            return LayoutOutput.fromOuterSize(w, 0.0f);
        }

        for (GridItem item : items) {
            item.hasGridAreaCache = false;
        }

        GridTrackSizing.trackSizingAlgorithm(
            tx, true, minH, maxH, alignContent, justifyContent,
            availGridW, availGridH, innerW, innerH,
            rows, columns, items,
            (t, av) -> t.baseSize,
            false, direction
        );
        float initialRowSum = sumTrackBaseSizes(rows);
        if (Float.isNaN(innerH)) innerH = initialRowSum;

        float containerW = FloatMath.f32Max(
            FloatMath.maybeClamp(FloatMath.or(knownOrPrefW, initialColSum + insetW), minW, maxW),
            pbW
        );
        float containerH = FloatMath.f32Max(
            FloatMath.maybeClamp(FloatMath.or(knownOrPrefH, initialRowSum + insetH), minH, maxH),
            pbH
        );
        float contentBoxW = FloatMath.f32Max(0.0f, containerW - insetW);
        float contentBoxH = FloatMath.f32Max(0.0f, containerH - insetH);

        if (inputs.runMode == LayoutInput.RUN_COMPUTE_SIZE) {
            return LayoutOutput.fromOuterSize(containerW, containerH);
        }

        if (!(availGridW instanceof AvailableSpace.Definite)) {
            for (GridTrack c : columns) {
                float min = c.minResolvedPercentageSize(contentBoxW);
                float max = c.maxResolvedPercentageSize(contentBoxW);
                c.baseSize = FloatMath.maybeClamp(c.baseSize, min, max);
            }
        }
        if (!(availGridH instanceof AvailableSpace.Definite)) {
            for (GridTrack r : rows) {
                float min = r.minResolvedPercentageSize(contentBoxH);
                float max = r.maxResolvedPercentageSize(contentBoxH);
                r.baseSize = FloatMath.maybeClamp(r.baseSize, min, max);
            }
        }

        boolean hasPctCol = anyUsesPercentage(columns);
        boolean hasPctRow = anyUsesPercentage(rows);
        boolean parentWIndef = !(inputs.availableWidth instanceof AvailableSpace.Definite);
        boolean rerunCol = parentWIndef && hasPctCol;
        boolean intrinsicColChanged = false;

        if (!rerunCol) {
            for (GridItem item : items) {
                if (!item.crossesIntrinsicColumn) continue;
                item.hasGridAreaCache = false;
                item.computeGridAreaSizeCached(false, columns, rows, innerW, innerH, (t, av) -> t.baseSize);
                float prev = item.cachedMinContentW;
                item.cachedMinContentW = Float.NaN;
                item.cachedMaxContentW = Float.NaN;
                item.cachedMinimumW = Float.NaN;
                float next = item.minContentContributionCached(tx, false, item.cachedGridAreaW, item.cachedGridAreaH, Float.NaN, item.cachedGridAreaH, direction);
                if (Float.floatToIntBits(next) != Float.floatToIntBits(prev)) {
                    intrinsicColChanged = true;
                }
            }
            rerunCol = intrinsicColChanged;
        } else {
            for (GridItem item : items) {
                item.hasGridAreaCache = false;
                item.cachedMinContentW = Float.NaN;
                item.cachedMaxContentW = Float.NaN;
                item.cachedMinimumW = Float.NaN;
            }
        }

        boolean intrinsicRowChanged = false;
        if (rerunCol) {
            GridTrackSizing.trackSizingAlgorithm(
                tx, false, minW, maxW, justifyContent, alignContent,
                availGridW, availGridH, innerW, innerH,
                columns, rows, items,
                (t, av) -> t.baseSize,
                hasBaselineItem, direction
            );

            boolean parentHIndef = !(inputs.availableHeight instanceof AvailableSpace.Definite);
            boolean rerunRow = parentHIndef && hasPctRow;
            if (!rerunRow) {
                for (GridItem item : items) {
                    if (!item.crossesIntrinsicColumn) continue;
                    item.hasGridAreaCache = false;
                    item.computeGridAreaSizeCached(true, rows, columns, innerW, innerH, (t, av) -> t.baseSize);
                    float prev = item.cachedMinContentH;
                    item.cachedMinContentH = Float.NaN;
                    item.cachedMaxContentH = Float.NaN;
                    item.cachedMinimumH = Float.NaN;
                    float next = item.minContentContributionCached(tx, true, item.cachedGridAreaW, item.cachedGridAreaH, item.cachedGridAreaW, Float.NaN, direction);
                    if (Float.floatToIntBits(next) != Float.floatToIntBits(prev)) {
                        intrinsicRowChanged = true;
                    }
                }
                rerunRow = intrinsicRowChanged;
            } else {
                for (GridItem item : items) {
                    item.hasGridAreaCache = false;
                    item.cachedMinContentH = Float.NaN;
                    item.cachedMaxContentH = Float.NaN;
                    item.cachedMinimumH = Float.NaN;
                }
            }

            if (rerunRow) {
                GridTrackSizing.trackSizingAlgorithm(
                    tx, true, minH, maxH, alignContent, justifyContent,
                    availGridW, availGridH, innerW, innerH,
                    rows, columns, items,
                    (t, av) -> t.baseSize,
                    false, direction
                );
            }
        }

        if ((intrinsicColChanged && !hasPctCol) || (intrinsicRowChanged && !hasPctRow)) {
            if (intrinsicColChanged && !hasPctCol) {
                containerW = FloatMath.f32Max(
                    FloatMath.maybeClamp(FloatMath.or(knownOrPrefW, sumTrackBaseSizes(columns) + insetW), minW, maxW),
                    pbW
                );
                contentBoxW = FloatMath.f32Max(0.0f, containerW - insetW);
            }
            if (intrinsicRowChanged && !hasPctRow) {
                containerH = FloatMath.f32Max(
                    FloatMath.maybeClamp(FloatMath.or(knownOrPrefH, sumTrackBaseSizes(rows) + insetH), minH, maxH),
                    pbH
                );
                contentBoxH = FloatMath.f32Max(0.0f, containerH - insetH);
            }
        }

        // Percentage gaps are cyclic: they contribute nothing to intrinsic sizing but
        // resolve against the used content box size once the container size is known.
        // This matters when the container is auto-sized within a definite available space.
        resolvePercentageGutters(columns, contentBoxW);
        resolvePercentageGutters(rows, contentBoxH);

        float inlineWithoutScroll = FloatMath.f32Max(containerW - pbW, 0.0f);
        float inlineGutterAlign = FloatMath.f32Min(scrollGutterX, inlineWithoutScroll);
        GridAlignment.alignTracks(
            contentBoxW,
            padding.left() + (direction == Direction.RTL ? inlineGutterAlign : 0.0f),
            padding.right() + (direction == Direction.RTL ? 0.0f : inlineGutterAlign),
            border.left(), border.right(),
            columns, justifyContent, direction == Direction.RTL
        );
        GridAlignment.alignTracks(
            contentBoxH,
            padding.top(), padding.bottom(),
            border.top(), border.bottom(),
            rows, alignContent, false
        );

        items.sort(Comparator.comparingInt(item -> item.sourceOrder));
        float contentW = 0.0f;
        float contentH = 0.0f;

        for (int i = 0; i < items.size(); i++) {
            GridItem item = items.get(i);
            float top = rows.get(item.rowIdxStart + 1).offset;
            float bottom = rows.get(item.rowIdxEnd).offset;
            float left = columns.get(item.colIdxStart + 1).offset;
            float right = columns.get(item.colIdxEnd).offset;
            float[] res = GridAlignment.alignAndPositionItem(
                tx, item.node, i,
                top, right, bottom, left,
                style.alignItems, style.justifyItems,
                item.baselineShim, direction
            );
            contentW = FloatMath.f32Max(contentW, res[0]);
            contentH = FloatMath.f32Max(contentH, res[1]);
            item.yPosition = res[2];
            item.height = res[3];
        }

        int order = items.size();
        for (NodeState child : node.children) {
            MutableStyle cs = child.style;
            if (cs.display == Display.NONE) {
                tx.stageUnrounded(child, new Layout(
                    order, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f,
                    Edges.ZERO, Edges.ZERO, Edges.ZERO
                ));
                LayoutEngine.performChildLayout(tx, child, LayoutInput.HIDDEN);
                order++;
                continue;
            }
            if (cs.position == Position.ABSOLUTE) {
                GridPlacementEngine.OzPlacement colP = GridPlacementEngine.toOriginZero(
                    nameResolver.resolveColumnNames(cs.gridColumnStart, cs.gridColumnEnd), finalColCounts.explicit);
                int[] colOz = colP.resolveAbsPos(finalColCounts.explicit, direction == Direction.RTL);
                int colIdxStart = colOz[0] == Integer.MIN_VALUE ? -1 : GridCoordinates.tryOriginZeroToTrackVecIndex(colOz[0], finalColCounts);
                int colIdxEnd = colOz[1] == Integer.MIN_VALUE ? -1 : GridCoordinates.tryOriginZeroToTrackVecIndex(colOz[1], finalColCounts);

                GridPlacementEngine.OzPlacement rowP = GridPlacementEngine.toOriginZero(
                    nameResolver.resolveRowNames(cs.gridRowStart, cs.gridRowEnd), finalRowCounts.explicit);
                int[] rowOz = rowP.resolveAbsPos(finalRowCounts.explicit, false);
                int rowIdxStart = rowOz[0] == Integer.MIN_VALUE ? -1 : GridCoordinates.tryOriginZeroToTrackVecIndex(rowOz[0], finalRowCounts);
                int rowIdxEnd = rowOz[1] == Integer.MIN_VALUE ? -1 : GridCoordinates.tryOriginZeroToTrackVecIndex(rowOz[1], finalRowCounts);

                float areaTop = rowIdxStart >= 0 ? rows.get(rowIdxStart).offset : border.top();
                float areaBottom = rowIdxEnd >= 0 ? rows.get(rowIdxEnd).offset : (containerH - border.bottom() - scrollGutterY);
                float areaLeft = colIdxStart >= 0 ? columns.get(colIdxStart).offset : (direction == Direction.RTL ? border.left() + scrollGutterX : border.left());
                float areaRight = colIdxEnd >= 0 ? columns.get(colIdxEnd).offset : (direction == Direction.RTL ? containerW - border.right() : containerW - border.right() - scrollGutterX);

                float[] res = GridAlignment.alignAndPositionItem(
                    tx, child, order,
                    areaTop, areaRight, areaBottom, areaLeft,
                    style.alignItems, style.justifyItems,
                    0.0f, direction
                );
                contentW = FloatMath.f32Max(contentW, res[0]);
                contentH = FloatMath.f32Max(contentH, res[1]);
                order++;
            }
        }

        if (items.isEmpty()) {
            return LayoutOutput.fromOuterSize(containerW, containerH);
        }

        items.sort(Comparator.comparingInt(item -> item.rowIdxStart));
        int firstRow = items.get(0).rowIdxStart;
        GridItem baselineItem = null;
        for (int i = 0; i < items.size() && items.get(i).rowIdxStart == firstRow; i++) {
            if (items.get(i).alignSelf == Align.BASELINE) {
                baselineItem = items.get(i);
                break;
            }
        }
        if (baselineItem == null) {
            baselineItem = items.get(0);
        }
        float containerBaseline = baselineItem.yPosition + FloatMath.or(baselineItem.baseline, baselineItem.height);

        return new LayoutOutput(
            containerW, containerH, contentW, contentH,
            containerBaseline,
            CollapsibleMarginSet.ZERO, CollapsibleMarginSet.ZERO, false
        );
    }

    private static float sumTrackBaseSizes(ArrayList<GridTrack> tracks) {
        float sum = 0.0f;
        for (GridTrack track : tracks) {
            sum += track.baseSize;
        }
        return sum;
    }

    private static void resolvePercentageGutters(ArrayList<GridTrack> tracks, float contentBoxSize) {
        for (GridTrack track : tracks) {
            if (!track.isGutter || !track.usesPercentage()) continue;
            float min = track.minResolvedPercentageSize(contentBoxSize);
            float max = track.maxResolvedPercentageSize(contentBoxSize);
            track.baseSize = FloatMath.maybeClamp(track.baseSize, min, max);
        }
    }

    private static boolean anyUsesPercentage(ArrayList<GridTrack> tracks) {
        for (GridTrack track : tracks) {
            if (track.usesPercentage()) return true;
        }
        return false;
    }

    private static void reverseNonGutterTracks(ArrayList<GridTrack> tracks, GridTrackCounts counts) {
        if (counts.explicit <= 1) {
            if (tracks.size() < 5) return;
            int left = 1;
            int right = tracks.size() - 2;
            while (left < right) {
                GridTrack tmp = tracks.get(left);
                tracks.set(left, tracks.get(right));
                tracks.set(right, tmp);
                left += 2;
                right -= 2;
            }
            return;
        }
        int explicitCount = counts.explicit;
        if (explicitCount < 2) return;
        int left = counts.negativeImplicit;
        int right = left + explicitCount - 1;
        while (left < right) {
            int li = 2 * left + 1;
            int ri = 2 * right + 1;
            GridTrack tmp = tracks.get(li);
            tracks.set(li, tracks.get(ri));
            tracks.set(ri, tmp);
            left++;
            right--;
        }
    }

    private static int rtlColOccIndex(int colIndex, GridTrackCounts counts) {
        if (counts.explicit <= 1) {
            return counts.len() - colIndex - 1;
        }
        int expStart = counts.negativeImplicit;
        int expEnd = expStart + counts.explicit;
        if (colIndex >= expStart && colIndex < expEnd) {
            return expStart + (expEnd - colIndex - 1);
        }
        return colIndex;
    }
}
