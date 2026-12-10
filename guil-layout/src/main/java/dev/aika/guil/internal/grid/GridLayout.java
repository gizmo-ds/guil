package dev.aika.guil.internal.grid;

import dev.aika.guil.*;
import dev.aika.guil.internal.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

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

        // Track sizing works on the content box, so strip padding/border/scrollbar gutters from
        // the container min/max before handing them to the sizing algorithm. The border-box
        // min/max stay in all clamping and outer-size paths below.
        float innerMinW = FloatMath.maybeSub(minW, insetW);
        float innerMaxW = FloatMath.maybeSub(maxW, insetW);
        float innerMinH = FloatMath.maybeSub(minH, insetH);
        float innerMaxH = FloatMath.maybeSub(maxH, insetH);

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

        GridTrackCounts[] estCounts = ImplicitGrid.computeGridSizeEstimate(explicitCols, explicitRows, direction, node.children, nameResolver);

        ArrayList<GridItem> items = new ArrayList<>(node.children.size());
        CellOccupancyMatrix matrix = new CellOccupancyMatrix(estCounts[0], estCounts[1]);
        GridPlacementEngine.placeGridItems(
            matrix, items, node.children, direction, style.gridAutoFlow,
            style.alignItems, style.justifyItems, nameResolver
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
            reverseColumnTracks(columns, finalColCounts);
        }

        GridTrackSizing.resolveItemTrackIndexes(items, finalColCounts, finalRowCounts);
        GridTrackSizing.determineIfItemCrossesFlexibleOrIntrinsicTracks(items, columns, rows);

        boolean hasBaselineItem = false;
        for (GridItem item : items) {
            if (item.participatesInBaselineAlignment()) {
                hasBaselineItem = true;
                break;
            }
        }

        GridTrackSizing.trackSizingAlgorithm(
            tx, false, innerMinW, innerMaxW, justifyContent, alignContent,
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
            tx, true, innerMinH, innerMaxH, alignContent, justifyContent,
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
                tx, false, innerMinW, innerMaxW, justifyContent, alignContent,
                availGridW, availGridH, innerW, innerH,
                columns, rows, items,
                (t, av) -> t.baseSize,
                hasBaselineItem, direction
            );

            boolean parentHIndef = !(inputs.availableHeight instanceof AvailableSpace.Definite);
            boolean rerunRow = parentHIndef && hasPctRow;
            if (!rerunRow) {
                for (GridItem item : items) {
                    if (!item.crossesIntrinsicRow) continue;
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
                    tx, true, innerMinH, innerMaxH, alignContent, justifyContent,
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

        // Upstream publishes DetailedGridInfo right before the out-of-flow pass; capture the
        // document-order items and the final aligned tracks here so later re-sorting cannot leak in.
        if (inputs.runMode == LayoutInput.RUN_PERFORM_LAYOUT) {
            tx.stageDetailedGridInfo(node, buildDetailedGridInfo(
                style, direction, finalRowCounts, finalColCounts, rows, columns, items,
                colRes[0], rowRes[0]
            ));
        }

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
            item.baseline = res[4];
        }

        Rect area = PositionedLayout.paddingBox(containerW, containerH, border, scrollGutterX, scrollGutterY, direction);
        Rect contentArea = new Rect(
            area.x() + padding.left(),
            area.y() + padding.top(),
            FloatMath.f32Max(0.0f, area.width() - padding.horizontalSum()),
            FloatMath.f32Max(0.0f, area.height() - padding.verticalSum())
        );
        boolean positioned = style.position != Position.STATIC;
        ArrayList<PositionedLayout.Candidate> candidates = new ArrayList<>();
        AbsoluteGridAreas absoluteAreas = null;

        int order = items.size();
        int itemCursor = 0;
        for (int childIndex = 0; childIndex < node.children.size(); childIndex++) {
            NodeState child = node.children.get(childIndex);
            MutableStyle cs = child.style;
            if (itemCursor < items.size() && items.get(itemCursor).sourceOrder == childIndex) {
                itemCursor++;
                PositionedLayout.collect(tx, child, candidates);
                continue;
            }
            if (cs.display == Display.NONE) {
                tx.stageUnrounded(child, new Layout(
                    order, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f,
                    Edges.ZERO, Edges.ZERO, Edges.ZERO
                ));
                LayoutEngine.performChildLayout(tx, child, LayoutInput.HIDDEN);
                order++;
                continue;
            }
            if (cs.position.isOutOfFlow()) {
                Rect staticArea = contentArea;
                if (positioned && cs.position == Position.ABSOLUTE) {
                    if (absoluteAreas == null) {
                        absoluteAreas = new AbsoluteGridAreas(
                            nameResolver, finalRowCounts, finalColCounts, rows, columns, direction == Direction.RTL);
                    }
                    staticArea = absoluteAreas.resolve(child, area);
                }
                Direction childDirection = child.resolveDirection();
                Align justify = cs.justifySelf == Align.AUTO ? style.justifyItems : cs.justifySelf;
                Align align = cs.alignSelf == Align.AUTO ? style.alignItems : cs.alignSelf;
                justify = Alignment.resolveSelfRelative(justify, childDirection, direction, true);
                align = Alignment.resolveSelfRelative(align, childDirection, direction, false);
                candidates.add(PositionedLayout.candidate(child, order, childDirection,
                    PositionedLayout.anchor(staticArea.x(), staticArea.x() + staticArea.width(), justify,
                        direction == Direction.RTL),
                    PositionedLayout.anchor(staticArea.y(), staticArea.y() + staticArea.height(), align, false)));
                order++;
            }
        }

        if (absoluteAreas == null && (positioned || node.parent == null) && !candidates.isEmpty()) {
            absoluteAreas = new AbsoluteGridAreas(
                nameResolver, finalRowCounts, finalColCounts, rows, columns, direction == Direction.RTL);
        }

        LayoutOutput output;
        if (items.isEmpty()) {
            output = LayoutOutput.fromOuterSize(containerW, containerH);
        } else {
            items.sort(Comparator.comparingInt(item -> item.rowIdxStart));
            int firstRow = items.get(0).rowIdxStart;
            GridItem baselineItem = null;
            for (int i = 0; i < items.size() && items.get(i).rowIdxStart == firstRow; i++) {
                if (items.get(i).participatesInBaselineAlignment()) {
                    baselineItem = items.get(i);
                    break;
                }
            }
            if (baselineItem == null) {
                baselineItem = items.get(0);
            }
            float containerBaseline = baselineItem.yPosition + FloatMath.or(baselineItem.baseline, baselineItem.height);
            output = new LayoutOutput(
                containerW, containerH, contentW, contentH,
                containerBaseline,
                CollapsibleMarginSet.ZERO, CollapsibleMarginSet.ZERO, false
            );
        }
        return PositionedLayout.resolve(tx, node, direction, output, candidates, area, absoluteAreas);
    }

    /**
     * Resolve the static-position grid area of an out-of-flow child, matching Taffy's
     * {@code resolve_static_position_grid_area}. The returned rectangle is in border-box
     * coordinates; {@code fallback} supplies the edges of an auto line.
     */
    private static final class AbsoluteGridAreas implements PositionedLayout.GridArea {
        private final NamedLineResolver nameResolver;
        private final GridTrackCounts rowCounts;
        private final GridTrackCounts columnCounts;
        private final AxisEdges rowEdges;
        private final AxisEdges columnEdges;

        AbsoluteGridAreas(NamedLineResolver nameResolver, GridTrackCounts rowCounts, GridTrackCounts columnCounts,
                          ArrayList<GridTrack> rows, ArrayList<GridTrack> columns, boolean columnsReversed) {
            this.nameResolver = nameResolver;
            this.rowCounts = rowCounts;
            this.columnCounts = columnCounts;
            this.rowEdges = new AxisEdges(rows, rowCounts, false);
            this.columnEdges = new AxisEdges(columns, columnCounts, columnsReversed);
        }

        @Override
        public Rect resolve(NodeState child, Rect fallback) {
            MutableStyle cs = child.style;
            GridPlacementEngine.OzPlacement colP = GridPlacementEngine.toOriginZero(
                nameResolver.resolveColumnNames(cs.gridColumnStart, cs.gridColumnEnd), columnCounts.explicit);
            int[] colOz = colP.resolveAbsPos(columnCounts.explicit, false);
            int colIdxStart = colOz[0] == Integer.MIN_VALUE ? -1 : absoluteTrackIndex(colOz[0], columnCounts);
            int colIdxEnd = colOz[1] == Integer.MIN_VALUE ? -1 : absoluteTrackIndex(colOz[1], columnCounts);

            GridPlacementEngine.OzPlacement rowP = GridPlacementEngine.toOriginZero(
                nameResolver.resolveRowNames(cs.gridRowStart, cs.gridRowEnd), rowCounts.explicit);
            int[] rowOz = rowP.resolveAbsPos(rowCounts.explicit, false);
            int rowIdxStart = rowOz[0] == Integer.MIN_VALUE ? -1 : absoluteTrackIndex(rowOz[0], rowCounts);
            int rowIdxEnd = rowOz[1] == Integer.MIN_VALUE ? -1 : absoluteTrackIndex(rowOz[1], rowCounts);

            float fallbackRight = fallback.x() + fallback.width();
            float fallbackBottom = fallback.y() + fallback.height();
            float colStart = columnEdges.startPosition(colIdxStart, fallback.x(), fallbackRight);
            float colEnd = columnEdges.endPosition(colIdxEnd, fallback.x(), fallbackRight);
            float rowStart = rowEdges.startPosition(rowIdxStart, fallback.y(), fallbackBottom);
            float rowEnd = rowEdges.endPosition(rowIdxEnd, fallback.y(), fallbackBottom);

            float left = columnEdges.reversed ? FloatMath.f32Min(colStart, colEnd) : colStart;
            float right = columnEdges.reversed ? colStart : FloatMath.f32Max(colStart, colEnd);
            return new Rect(left, rowStart, right - left, Math.max(0f, rowEnd - rowStart));
        }
    }

    /**
     * Precomputed absolute-positioning edges for one axis. Taffy resolves absolute grid areas
     * against tracks in logical order; this engine stores columns physically reversed for RTL, so
     * the logical-to-physical slot mapping is applied once here rather than per candidate.
     */
    private static final class AxisEdges {
        private final float[] startEdges;
        private final float[] endEdges;
        private final int trackCount;
        private final float firstStart;
        private final float lastEnd;
        private final boolean reversed;

        AxisEdges(ArrayList<GridTrack> tracks, GridTrackCounts counts, boolean reversed) {
            this.reversed = reversed;
            int count = counts.len();
            this.trackCount = count;
            int reversedStart = counts.explicit <= 1 ? 0 : counts.negativeImplicit;
            int reversedEnd = counts.explicit <= 1 ? count - 1 : reversedStart + counts.explicit - 1;
            this.startEdges = new float[count];
            this.endEdges = new float[count];
            if (count == 0) {
                this.firstStart = this.lastEnd = tracks.get(0).offset;
                return;
            }
            GridTrack first = logicalTrack(tracks, 0, reversedStart, reversedEnd, reversed);
            GridTrack last = logicalTrack(tracks, count - 1, reversedStart, reversedEnd, reversed);
            this.firstStart = reversed ? first.offset + first.baseSize : first.offset;
            this.lastEnd = reversed ? last.offset : last.offset + last.baseSize;

            // A collapsed run shares its adjacent live edges, bypassing the overlapping gutter.
            float previousEnd = Float.NaN;
            for (int i = 0; i < count; i++) {
                GridTrack track = logicalTrack(tracks, i, reversedStart, reversedEnd, reversed);
                float end = reversed ? track.offset : track.offset + track.baseSize;
                if (!track.isCollapsed) previousEnd = end;
                endEdges[i] = FloatMath.or(previousEnd, end);
            }
            float nextStart = Float.NaN;
            for (int i = count - 1; i >= 0; i--) {
                GridTrack track = logicalTrack(tracks, i, reversedStart, reversedEnd, reversed);
                float start = reversed ? track.offset + track.baseSize : track.offset;
                if (!track.isCollapsed) nextStart = start;
                startEdges[i] = FloatMath.or(nextStart, start);
            }
        }

        private static GridTrack logicalTrack(ArrayList<GridTrack> tracks, int index, int reversedStart,
                                              int reversedEnd, boolean reversed) {
            int physical = reversed && index >= reversedStart && index <= reversedEnd
                ? reversedStart + reversedEnd - index : index;
            return tracks.get(2 * physical + 1);
        }

        float startPosition(int startIndex, float paddingStart, float paddingEnd) {
            if (startIndex < 0) return reversed ? paddingEnd : paddingStart;
            return startIndex < trackCount ? startEdges[startIndex] : lastEnd;
        }

        float endPosition(int endIndex, float paddingStart, float paddingEnd) {
            if (endIndex < 0) return reversed ? paddingStart : paddingEnd;
            return endIndex > 0 ? endEdges[endIndex - 1] : firstStart;
        }
    }

    private static int absoluteTrackIndex(int ozLine, GridTrackCounts counts) {
        if (ozLine < -counts.negativeImplicit || ozLine > counts.explicit + counts.positiveImplicit) {
            return -1;
        }
        return ozLine + counts.negativeImplicit;
    }

    private static float sumTrackBaseSizes(ArrayList<GridTrack> tracks) {
        float sum = 0.0f;
        for (GridTrack track : tracks) {
            sum += track.baseSize;
        }
        return sum;
    }

    /**
     * Builds the immutable detailed Grid snapshot published for upstream {@code DetailedGridInfo}
     * parity. Called once tracks are aligned and items are back in document order, before
     * out-of-flow children are positioned.
     */
    private static DetailedGridInfo buildDetailedGridInfo(
        MutableStyle style,
        Direction direction,
        GridTrackCounts rowCounts,
        GridTrackCounts columnCounts,
        ArrayList<GridTrack> rows,
        ArrayList<GridTrack> columns,
        List<GridItem> items,
        int columnAutoRepetitions,
        int rowAutoRepetitions
    ) {
        boolean columnsReversed = direction == Direction.RTL;
        return new DetailedGridInfo(
            buildTracksInfo(rowCounts, rows, false, style.rowTemplate, rowAutoRepetitions),
            buildTracksInfo(columnCounts, columns, columnsReversed, style.columnTemplate, columnAutoRepetitions),
            buildItemInfos(items, columnCounts, columnsReversed)
        );
    }

    /**
     * Snapshot of one axis. Columns are stored physically reversed for RTL, so {@code positions}
     * is emitted in logical track order (upstream parity) while keeping the physical border-box
     * coordinates, using the same slot mapping as the absolute-positioning {@link AxisEdges}.
     */
    private static DetailedGridTracksInfo buildTracksInfo(
        GridTrackCounts counts,
        ArrayList<GridTrack> tracks,
        boolean reversed,
        GridTemplate template,
        int autoRepetitions
    ) {
        int trackCount = counts.len();
        // RTL mirrors the whole logical grid: GUIL stores columns left-to-right in physical order, so
        // the logical track list is that vector reversed. Implicit tracks swap sides with the mirror,
        // which is why upstream reports the physical positive-implicit count as logical negatives.
        int logicalNegative = reversed ? counts.positiveImplicit : counts.negativeImplicit;
        int logicalPositive = reversed ? counts.negativeImplicit : counts.positiveImplicit;
        ArrayList<GridTrackExtent> positions = new ArrayList<>(trackCount);
        for (int logical = 0; logical < trackCount; logical++) {
            int physical = reversed ? trackCount - 1 - logical : logical;
            GridTrack track = tracks.get(2 * physical + 1);
            positions.add(new GridTrackExtent(track.offset, track.offset + track.baseSize));
        }
        LineNameCollector collector = new LineNameCollector(counts.explicit + 1);
        collector.append(template, autoRepetitions);
        ArrayList<List<String>> lineNames = new ArrayList<>(trackCount + 1);
        for (int line = 0; line < trackCount + 1; line++) {
            lineNames.add(collector.namesAt(line - logicalNegative));
        }
        return new DetailedGridTracksInfo(
            logicalNegative, counts.explicit, logicalPositive, positions, lineNames
        );
    }

    private static List<DetailedGridItemsInfo> buildItemInfos(
        List<GridItem> items,
        GridTrackCounts columnCounts,
        boolean columnsReversed
    ) {
        ArrayList<DetailedGridItemsInfo> infos = new ArrayList<>(items.size());
        for (GridItem item : items) {
            int columnStartLine = item.colIdxStart / 2 + 1;
            int columnEndLine = item.colIdxEnd / 2 + 1;
            if (columnsReversed) {
                // GUIL stores RTL columns mirrored, so every physical line maps to the opposite
                // logical boundary of the full track list (implicit tracks included).
                int mirroredStart = mirrorColumnLine(columnStartLine, columnCounts);
                int mirroredEnd = mirrorColumnLine(columnEndLine, columnCounts);
                // Mirroring flips the direction, so the physical start line becomes the logical end.
                columnStartLine = Math.min(mirroredStart, mirroredEnd);
                columnEndLine = Math.max(mirroredStart, mirroredEnd);
            }
            infos.add(new DetailedGridItemsInfo(
                item.rowIdxStart / 2 + 1, item.rowIdxEnd / 2 + 1, columnStartLine, columnEndLine
            ));
        }
        return infos;
    }

    /**
     * Maps a physical 1-based column line to the logical line it represents. {@link
     * #reverseColumnTracks} mirrors the stored columns against the logical grid (explicit tracks in
     * place, implicit tracks swapping sides), so line {@code p} maps to {@code trackCount + 2 - p}
     * over the full list.
     */
    private static int mirrorColumnLine(int physicalLine, GridTrackCounts counts) {
        return counts.len() + 2 - physicalLine;
    }

    /**
     * Collects explicitly written template line names in source order, keeping the first occurrence
     * of a name on a line. Mirrors the flat walk in {@link NamedLineResolver} so snapshot names
     * agree with placement, and drops the implicit {@code <area>-start}/{@code <area>-end} names
     * that upstream also omits from detailed line names.
     */
    private static final class LineNameCollector {
        private final List<List<String>> lines;
        private int currentLine = 1;

        LineNameCollector(int lineCount) {
            lines = new ArrayList<>(Collections.nCopies(lineCount, List.of()));
        }

        void append(GridTemplate template, int autoRepetitions) {
            if (template == null || template.isEmpty()) return;
            int lastLine = GridCoordinates.MAX_GRID_TRACKS + 1;
            for (GridTemplate.Entry entry : template.entries()) {
                if (currentLine > lastLine) return;
                if (entry instanceof GridTemplate.LineEntry lineEntry) {
                    if (currentLine <= lines.size()) {
                        int index = currentLine - 1;
                        List<String> names = lines.get(index);
                        if (names.isEmpty()) {
                            names = new ArrayList<>(lineEntry.names().size());
                            lines.set(index, names);
                        }
                        for (String name : lineEntry.names()) {
                            if (!names.contains(name)) names.add(name);
                        }
                    }
                } else if (entry instanceof GridTemplate.TrackEntry) {
                    currentLine += 1;
                } else if (entry instanceof GridTemplate.RepeatEntry repeat) {
                    int count = repeat.mode() == GridTemplate.RepeatMode.COUNT ? repeat.count() : autoRepetitions;
                    for (int repetition = 0; repetition < count && currentLine <= lastLine; repetition++) {
                        append(repeat.template(), autoRepetitions);
                    }
                }
            }
        }

        List<String> namesAt(int explicitLineIndex) {
            return explicitLineIndex < 0 || explicitLineIndex >= lines.size()
                ? List.of() : lines.get(explicitLineIndex);
        }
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

    private static void reverseColumnTracks(ArrayList<GridTrack> tracks, GridTrackCounts counts) {
        if (counts.explicit <= 1) {
            Collections.reverse(tracks);
            return;
        }
        int first = 2 * counts.negativeImplicit;
        // Gutters collapse in logical order during auto-fit and move with the tracks they separate.
        Collections.reverse(tracks.subList(first, first + 2 * counts.explicit + 1));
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
