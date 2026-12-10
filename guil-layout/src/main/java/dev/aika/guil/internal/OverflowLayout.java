package dev.aika.guil.internal;

import dev.aika.guil.Contain;
import dev.aika.guil.Direction;
import dev.aika.guil.Display;
import dev.aika.guil.Edges;
import dev.aika.guil.FlexDirection;
import dev.aika.guil.Layout;
import dev.aika.guil.Overflow;
import dev.aika.guil.ScrollableOverflow;

import java.util.List;

/** Computes scrollable overflow when publishing a newly laid-out node, after its children. */
final class OverflowLayout {

    private OverflowLayout() {}

    static Layout update(LayoutTransaction tx, NodeState node, Direction direction) {
        Layout layout = tx.getUnroundedForRounding(node);
        if (node.stagedUnrounded == null || node.style.display == Display.NONE) {
            return layout;
        }
        ScrollableOverflow overflow = compute(tx, node, layout, direction == Direction.RTL);
        if (overflow.equals(layout.scrollableOverflow())) {
            return layout;
        }
        Layout updated = new Layout(layout.order(), layout.x(), layout.y(), layout.width(), layout.height(),
            layout.contentWidth(), layout.contentHeight(), layout.scrollbarWidth(), layout.scrollbarHeight(),
            layout.padding(), layout.border(), layout.margin(), overflow);
        tx.stageUnrounded(node, updated);
        return updated;
    }

    private static ScrollableOverflow compute(LayoutTransaction tx, NodeState node, Layout layout, boolean rtl) {
        MutableStyle style = node.style;
        float clientW = Math.max(0f, layout.width() - layout.border().horizontalSum() - layout.scrollbarWidth());
        float clientH = Math.max(0f, layout.height() - layout.border().verticalSum() - layout.scrollbarHeight());
        boolean scroll = isScrollContainer(style);
        Edges padding = layout.padding();
        if (node.children.isEmpty()) {
            float contentW = Math.max(0f, layout.contentWidth() - padding.horizontalSum());
            float contentH = Math.max(0f, layout.contentHeight() - padding.verticalSum());
            float inlineEnd = contentW + (rtl ? padding.right() : padding.left())
                + (scroll ? (rtl ? padding.left() : padding.right()) : 0f);
            return new ScrollableOverflow(rtl ? Math.min(0f, clientW - inlineEnd) : 0f, 0f,
                rtl ? clientW : inlineEnd, padding.top() + contentH + (scroll ? padding.bottom() : 0f),
                scroll && rtl, false);
        }

        boolean reverseX = rtl;
        boolean reverseY = false;
        if (style.display == Display.FLEX) {
            FlexDirection flexDirection = style.flexDirection;
            boolean column = flexDirection == FlexDirection.COLUMN || flexDirection == FlexDirection.COLUMN_REVERSE;
            boolean reverseMain = flexDirection == FlexDirection.ROW_REVERSE || flexDirection == FlexDirection.COLUMN_REVERSE;
            boolean reverseCross = style.flexWrap.isReverse();
            reverseX ^= column ? reverseCross : reverseMain;
            reverseY = column ? reverseMain : reverseCross;
        }

        float left = scroll && rtl ? Math.min(0f, clientW - padding.left()) : 0f;
        float top = 0f;
        float right = rtl ? clientW : (scroll ? padding.right() : 0f);
        float bottom = scroll ? padding.bottom() : 0f;
        float offsetX = layout.border().left() + (rtl ? layout.scrollbarWidth() : 0f);
        float offsetY = layout.border().top();
        boolean block = style.display == Display.BLOCK || style.display == Display.FLOW_ROOT;

        LayoutOutput output = node.cache.lastLayout();
        List<PositionedLayout.Claimed> claimed = output == null || output.positioning == null
            ? List.of() : output.positioning.claimed();
        int childCount = node.children.size();
        for (int i = 0; i < childCount + claimed.size(); i++) {
            boolean outOfFlow = i >= childCount;
            PositionedLayout.Claimed positioned = outOfFlow ? claimed.get(i - childCount) : null;
            NodeState child = outOfFlow ? positioned.node() : node.children.get(i);
            if (!outOfFlow && child.style.position.isOutOfFlow()) continue;
            Layout box = tx.getUnroundedForRounding(child);
            ScrollableOverflow overflow = box.scrollableOverflow();
            boolean propagate = child.style.contain == Contain.NONE && !isScrollContainer(child.style);
            boolean propagateX = propagate && child.style.overflowX == Overflow.VISIBLE;
            boolean propagateY = propagate && child.style.overflowY == Overflow.VISIBLE;
            float endX = propagateX ? Math.max(box.width(), overflow.right() + box.border().left()) : box.width();
            float endY = propagateY ? Math.max(box.height(), overflow.bottom() + box.border().top()) : box.height();
            if (endX <= 0f || endY <= 0f) continue;

            float x = (outOfFlow ? positioned.x() : box.x()) - offsetX;
            float y = (outOfFlow ? positioned.y() : box.y()) - offsetY;
            float childLeft = x + (propagateX ? Math.min(0f, overflow.left() + box.border().left()) : 0f);
            float childTop = y + (propagateY ? Math.min(0f, overflow.top() + box.border().top()) : 0f);
            float childRight = x + endX;
            float childBottom = y + endY;
            if (scroll && ((reverseX ? childLeft >= clientW : childRight <= 0f)
                || (reverseY ? childTop >= clientH : childBottom <= 0f))) continue;

            if (scroll && !outOfFlow) {
                float marginX = reverseX ? box.margin().left() : box.margin().right();
                float marginY = reverseY ? box.margin().top() : box.margin().bottom();
                if (block) {
                    marginX = Math.min(0f, marginX);
                    marginY = Math.min(0f, marginY);
                }
                float padX = Math.max(0f, (reverseX ? padding.left() : padding.right()) + marginX);
                float padY = Math.max(0f, (reverseY ? padding.top() : padding.bottom()) + marginY);
                if (reverseX) childLeft = Math.min(childLeft, x - padX);
                else childRight = Math.max(childRight, x + box.width() + padX);
                if (reverseY) childTop = Math.min(childTop, y - padY);
                else childBottom = Math.max(childBottom, y + box.height() + padY);
            }

            left = Math.min(left, childLeft);
            top = Math.min(top, childTop);
            right = Math.max(right, childRight);
            bottom = Math.max(bottom, childBottom);
        }

        if (scroll) {
            if (reverseX) right = Math.min(right, clientW);
            else left = 0f;
            if (reverseY) bottom = Math.min(bottom, clientH);
            else top = 0f;
        }
        return new ScrollableOverflow(left, top, right, bottom, scroll && reverseX, scroll && reverseY);
    }

    static ScrollableOverflow round(ScrollableOverflow overflow, float x, float y, float roundedX, float roundedY) {
        if (overflow == ScrollableOverflow.ZERO) return overflow;
        return new ScrollableOverflow(
            FloatMath.round(x + overflow.left()) - roundedX,
            FloatMath.round(y + overflow.top()) - roundedY,
            FloatMath.round(x + overflow.right()) - roundedX,
            FloatMath.round(y + overflow.bottom()) - roundedY,
            overflow.reversedX(), overflow.reversedY());
    }

    private static boolean isScrollContainer(MutableStyle style) {
        return FloatMath.isScrollContainer(style.overflowX) || FloatMath.isScrollContainer(style.overflowY);
    }
}
