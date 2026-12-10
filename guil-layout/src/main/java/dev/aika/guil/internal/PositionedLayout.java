package dev.aika.guil.internal;

import dev.aika.guil.*;
import dev.aika.guil.internal.PositionedAxis.Edge;
import dev.aika.guil.internal.PositionedAxis.StaticPosition;

import java.util.ArrayList;
import java.util.List;

/** Passes out-of-flow boxes from their formatting context to their containing block. */
public final class PositionedLayout {

    private PositionedLayout() {}

    public record Candidate(NodeState node, int order, Direction direction, StaticPosition horizontal,
                            StaticPosition vertical, float parentX, float parentY) {
        Candidate translate(float x, float y) {
            return new Candidate(node, order, direction, horizontal.translated(x), vertical.translated(y),
                parentX + x, parentY + y);
        }
    }

    @FunctionalInterface
    public interface GridArea {
        Rect resolve(NodeState child, Rect fallback);
    }

    record Claimed(NodeState node, float x, float y) {}

    record Result(List<Candidate> pending, List<Claimed> claimed, GridArea gridArea) {}

    private record Box(Layout layout, LayoutOutput output) {}

    public static Candidate candidate(NodeState child, int order, Direction direction,
                                      StaticPosition horizontal, StaticPosition vertical) {
        return new Candidate(child, order, direction, horizontal, vertical, 0f, 0f);
    }

    public static StaticPosition anchor(float start, float end, Align alignment, boolean reversed) {
        Edge edge = switch (Alignment.bareKeyword(alignment)) {
            case CENTER -> Edge.CENTER;
            case END, FLEX_END -> reversed ? Edge.START : Edge.END;
            default -> reversed ? Edge.END : Edge.START;
        };
        return new StaticPosition(start, end, edge, Alignment.isSafe(alignment));
    }

    public static void collect(LayoutTransaction tx, NodeState child, List<Candidate> candidates) {
        LayoutOutput output = child.cache.lastLayout();
        if (output == null || output.positioning == null || output.positioning.pending.isEmpty()) return;
        Layout box = tx.getUnroundedForRounding(child);
        for (Candidate candidate : output.positioning.pending) {
            candidates.add(candidate.translate(box.x(), box.y()));
        }
    }

    public static LayoutOutput resolve(LayoutTransaction tx, NodeState owner, Direction direction,
                                       LayoutOutput output, List<Candidate> candidates, Rect area, GridArea gridArea) {
        if (candidates.isEmpty()) return output;
        return resolve(tx, owner, direction, output, candidates, area, gridArea, false);
    }

    private static LayoutOutput resolve(LayoutTransaction tx, NodeState owner, Direction direction,
                                        LayoutOutput output, List<Candidate> candidates, Rect area, GridArea gridArea,
                                        boolean initial) {
        ArrayList<Candidate> work = new ArrayList<>();
        ArrayList<Candidate> pending = new ArrayList<>();
        for (Candidate candidate : candidates) split(owner, initial, candidate, work, pending);
        ArrayList<Claimed> claimed = new ArrayList<>();
        float contentW = output.contentWidth;
        float contentH = output.contentHeight;
        for (int i = 0; i < work.size(); i++) {
            Candidate candidate = work.get(i);
            Rect resolvedArea = gridArea == null ? area : gridArea.resolve(candidate.node, area);
            Box box = layout(tx, candidate, resolvedArea, direction, owner.style.overflowX, owner.style.overflowY);
            Layout geometry = box.layout;
            // Public snapshots follow the node tree even when another ancestor owns positioning.
            tx.stageUnrounded(candidate.node, withPosition(geometry,
                geometry.x() - candidate.parentX, geometry.y() - candidate.parentY));
            if (box.output.positioning != null) {
                for (Candidate nested : box.output.positioning.pending) {
                    split(owner, initial, nested.translate(geometry.x(), geometry.y()), work, pending);
                }
            }
            if (!initial) {
                claimed.add(new Claimed(candidate.node, geometry.x(), geometry.y()));
                MutableStyle style = candidate.node.style;
                float x = geometry.x() - area.x();
                if (direction == Direction.RTL) x = area.width() - x - geometry.width();
                Size contribution = FloatMath.computeContentSizeContribution(x, geometry.y() - area.y(),
                    geometry.width(), geometry.height(), geometry.contentWidth(), geometry.contentHeight(),
                    style.overflowX, style.overflowY);
                contentW = Math.max(contentW, contribution.width());
                contentH = Math.max(contentH, contribution.height());
            }
        }
        if (initial) return output;
        // A grid resolver is needed again only if this node is the root claiming pending viewport boxes.
        GridArea rootGridArea = owner.parent == null && !pending.isEmpty() ? gridArea : null;
        return output.withPositioning(contentW, contentH,
            new Result(List.copyOf(pending), List.copyOf(claimed), rootGridArea));
    }

    private static void split(NodeState owner, boolean initial, Candidate candidate,
                              List<Candidate> work, List<Candidate> pending) {
        if (initial || owner.style.position != Position.STATIC && candidate.node.style.position == Position.ABSOLUTE) {
            work.add(candidate);
        } else {
            pending.add(candidate);
        }
    }

    static void resolveInitial(LayoutTransaction tx, NodeState root, Direction direction, LayoutOutput output,
                               Layout box, float viewportW, float viewportH) {
        if (output.positioning == null || output.positioning.pending.isEmpty()) return;
        Rect paddingBox = paddingBox(box.width(), box.height(), box.border(), box.scrollbarWidth(), box.scrollbarHeight(), direction);
        Rect area = new Rect(
            Float.isNaN(viewportW) ? box.border().left() : -box.x(),
            Float.isNaN(viewportH) ? paddingBox.y() : -box.y(),
            Float.isNaN(viewportW) ? paddingBox.width() : Math.max(0f, viewportW - box.scrollbarWidth()),
            Float.isNaN(viewportH) ? paddingBox.height() : Math.max(0f, viewportH - box.scrollbarHeight()));
        resolve(tx, root, direction, output, output.positioning.pending, area, output.positioning.gridArea, true);
    }

    static void layoutRoot(LayoutTransaction tx, NodeState root, Direction direction, float width, float height) {
        float x = direction == Direction.RTL ? width : 0f;
        Candidate candidate = candidate(root, 0, direction, anchor(x, x, Align.START, direction == Direction.RTL),
            anchor(0f, 0f, Align.START, false));
        Box box = layout(tx, candidate, new Rect(0f, 0f, width, height), direction, Overflow.VISIBLE, Overflow.VISIBLE);
        tx.stageUnrounded(root, box.layout);
        resolveInitial(tx, root, direction, box.output, box.layout, width, height);
    }

    public static Rect paddingBox(float width, float height, Edges border, float gutterX, float gutterY, Direction direction) {
        float leftGutter = direction == Direction.RTL ? Math.min(gutterX, Math.max(0f, width - border.horizontalSum())) : 0f;
        return new Rect(border.left() + leftGutter, border.top(),
            Math.max(0f, width - border.horizontalSum() - gutterX), Math.max(0f, height - border.verticalSum() - gutterY));
    }

    private static Layout withPosition(Layout box, float x, float y) {
        return new Layout(box.order(), x, y, box.width(), box.height(), box.contentWidth(), box.contentHeight(),
            box.scrollbarWidth(), box.scrollbarHeight(), box.padding(), box.border(), box.margin(), box.scrollableOverflow());
    }

    private static Box layout(LayoutTransaction tx, Candidate candidate, Rect area, Direction direction,
                              Overflow overflowX, Overflow overflowY) {
        NodeState node = candidate.node;
        MutableStyle style = node.style;
        float w = area.width();
        float h = area.height();
        Edges pad = FloatMath.resolveEdgesOrZero(style.paddingTop, style.paddingRight, style.paddingBottom, style.paddingLeft, w);
        Edges border = FloatMath.resolveEdgesOrZero(style.borderTop, style.borderRight, style.borderBottom, style.borderLeft, w);
        float pbW = pad.horizontalSum() + border.horizontalSum();
        float pbH = pad.verticalSum() + border.verticalSum();
        float adjW = style.boxSizing == BoxSizing.CONTENT_BOX ? pbW : 0f;
        float adjH = style.boxSizing == BoxSizing.CONTENT_BOX ? pbH : 0f;
        float ratio = style.aspectRatio;
        float rawW = FloatMath.maybeResolve(style.width, w);
        float rawH = FloatMath.maybeResolve(style.height, h);
        float rawMinW = FloatMath.maybeResolve(style.minWidth, w);
        float rawMinH = FloatMath.maybeResolve(style.minHeight, h);
        float rawMaxW = FloatMath.maybeResolve(style.maxWidth, w);
        float rawMaxH = FloatMath.maybeResolve(style.maxHeight, h);
        float minW = Math.max(pbW, FloatMath.or(FloatMath.arAddW(rawMinW, rawMinH, ratio, adjW), pbW));
        float minH = Math.max(pbH, FloatMath.or(FloatMath.arAddH(rawMinW, rawMinH, ratio, adjH), pbH));
        float maxW = FloatMath.arAddW(rawMaxW, rawMaxH, ratio, adjW);
        float maxH = FloatMath.arAddH(rawMaxW, rawMaxH, ratio, adjH);
        float knownW = FloatMath.maybeClamp(FloatMath.arAddW(rawW, rawH, ratio, adjW), minW, maxW);
        float knownH = FloatMath.maybeClamp(FloatMath.arAddH(rawW, rawH, ratio, adjH), minH, maxH);

        float left = FloatMath.maybeResolve(style.insetLeft, w);
        float right = FloatMath.maybeResolve(style.insetRight, w);
        float top = FloatMath.maybeResolve(style.insetTop, h);
        float bottom = FloatMath.maybeResolve(style.insetBottom, h);
        float marginLeft = FloatMath.maybeResolve(style.marginLeft, w);
        float marginRight = FloatMath.maybeResolve(style.marginRight, w);
        float marginTop = FloatMath.maybeResolve(style.marginTop, w);
        float marginBottom = FloatMath.maybeResolve(style.marginBottom, w);
        float marginW = FloatMath.or(marginLeft, 0f) + FloatMath.or(marginRight, 0f);
        float marginH = FloatMath.or(marginTop, 0f) + FloatMath.or(marginBottom, 0f);
        Align justify = Alignment.resolveSelfRelative(style.justifySelf, candidate.direction, direction, true);
        Align align = Alignment.resolveSelfRelative(style.alignSelf, candidate.direction, direction, false);
        PositionedAxis horizontal = new PositionedAxis(w, left, right, marginLeft, marginRight,
            candidate.horizontal.translated(-area.x()), justify, true, direction == Direction.RTL, FloatMath.isScrollContainer(overflowX));
        PositionedAxis vertical = new PositionedAxis(h, top, bottom, marginTop, marginBottom,
            candidate.vertical.translated(-area.y()), align, false, false, FloatMath.isScrollContainer(overflowY));

        float stretchW = horizontal.stretchSize();
        float stretchH = vertical.stretchSize();
        float roomW = style.itemIsTable ? Math.min(stretchW, Math.max(0f, w - marginW)) : stretchW;
        float roomH = style.itemIsTable ? Math.min(stretchH, Math.max(0f, h - marginH)) : stretchH;
        // Leaf and flex sizing remove their own margins from the incoming constraint.
        boolean subtractsMargins = node.children.isEmpty() || style.display == Display.FLEX;
        float marginAdjustmentW = subtractsMargins ? marginW : 0f;
        float marginAdjustmentH = subtractsMargins ? marginH : 0f;
        AvailableSpace availW = AvailableSpace.available(FloatMath.maybeClamp(roomW, minW, maxW) + marginAdjustmentW);
        AvailableSpace availH = AvailableSpace.available(FloatMath.maybeClamp(roomH, minH, maxH) + marginAdjustmentH);
        boolean keywordW = style.width.isSizingKeyword();
        boolean keywordH = style.height.isSizingKeyword();
        boolean measuredHeight = false;
        if (keywordW || keywordH) {
            float keywordStretchW = Math.max(0f, w - FloatMath.or(left, 0f) - FloatMath.or(right, 0f) - marginW);
            float keywordStretchH = Math.max(0f, h - FloatMath.or(top, 0f) - FloatMath.or(bottom, 0f) - marginH);
            if (style.width.kind() == Length.Kind.STRETCH) knownW = keywordStretchW;
            if (style.height.kind() == Length.Kind.STRETCH) knownH = keywordStretchH;
            AvailableSpace keywordSpaceW = SizingKeywords.measureSpace(style.width, keywordStretchW, w);
            AvailableSpace keywordSpaceH = SizingKeywords.measureSpace(style.height, keywordStretchH, h);
            if (keywordSpaceW != null) availW = FloatMath.maybeAdd(keywordSpaceW, marginAdjustmentW);
            if (keywordSpaceH != null) availH = FloatMath.maybeAdd(keywordSpaceH, marginAdjustmentH);
            if (keywordSpaceW != null || keywordSpaceH != null) {
                LayoutOutput measured = measure(tx, candidate, w, h, knownW, knownH, availW, availH);
                if (keywordSpaceW != null) knownW = measured.width;
                if (keywordSpaceH != null) {
                    knownH = measured.height;
                    measuredHeight = true;
                }
            }
            knownW = FloatMath.maybeClamp(FloatMath.applyAspectRatioWidth(knownW, knownH, ratio), minW, maxW);
            knownH = FloatMath.maybeClamp(FloatMath.applyAspectRatioHeight(knownW, knownH, ratio), minH, maxH);
        }

        boolean stretchAutoW = Float.isNaN(knownW) && !keywordW && horizontal.stretchesAutoSize(style.itemIsReplaced || style.itemIsTable);
        boolean stretchAutoH = Float.isNaN(knownH) && !keywordH && vertical.stretchesAutoSize(style.itemIsReplaced || style.itemIsTable);
        float stretchRatio = stretchAutoW && stretchAutoH && justify == Align.STRETCH && align == Align.STRETCH ? Float.NaN : ratio;
        if (stretchAutoW) {
            if (style.itemIsTable) {
                minW = Math.max(minW, stretchW);
            } else {
                knownW = FloatMath.maybeClamp(stretchW, minW, maxW);
                knownH = FloatMath.maybeClamp(FloatMath.applyAspectRatioHeight(knownW, knownH, stretchRatio), minH, maxH);
            }
        }
        if (Float.isNaN(knownH) && stretchAutoH) {
            if (style.itemIsTable) {
                minH = Math.max(minH, stretchH);
            } else {
                knownH = FloatMath.maybeClamp(stretchH, minH, maxH);
                knownW = FloatMath.maybeClamp(FloatMath.applyAspectRatioWidth(knownW, knownH, stretchRatio), minW, maxW);
            }
        }

        boolean definiteHeight = !Float.isNaN(knownH) && !measuredHeight;
        if (Float.isNaN(knownW) || Float.isNaN(knownH)) {
            LayoutOutput measured = measure(tx, candidate, w, h, knownW, knownH, availW, availH);
            knownW = FloatMath.maybeClamp(FloatMath.or(knownW, measured.width), minW, maxW);
            knownH = FloatMath.maybeClamp(FloatMath.or(knownH, measured.height), minH, maxH);
        }
        LayoutOutput output = LayoutEngine.performChildLayout(tx, node, new LayoutInput(
            LayoutInput.RUN_PERFORM_LAYOUT, LayoutInput.SIZE_CONTENT, LayoutInput.AXIS_BOTH,
            knownW, knownH, w, h, availW, availH, false, false, candidate.direction, definiteHeight));
        PositionedAxis.Placement x = horizontal.place(knownW);
        PositionedAxis.Placement y = vertical.place(knownH);
        float gutterX = style.overflowY == Overflow.SCROLL ? style.scrollbarWidth : 0f;
        float gutterY = style.overflowX == Overflow.SCROLL ? style.scrollbarWidth : 0f;
        Layout box = new Layout(candidate.order, area.x() + x.offset(), area.y() + y.offset(), knownW, knownH,
            output.contentWidth, output.contentHeight, gutterX, gutterY, pad, border,
            new Edges(y.startMargin(), x.endMargin(), y.endMargin(), x.startMargin()));
        return new Box(box, output);
    }

    private static LayoutOutput measure(LayoutTransaction tx, Candidate candidate, float w, float h, float knownW,
                                        float knownH, AvailableSpace availW, AvailableSpace availH) {
        return LayoutEngine.performChildLayout(tx, candidate.node, new LayoutInput(
            LayoutInput.RUN_COMPUTE_SIZE, LayoutInput.SIZE_CONTENT, LayoutInput.AXIS_BOTH,
            knownW, knownH, w, h, availW, availH, false, false, candidate.direction));
    }
}
