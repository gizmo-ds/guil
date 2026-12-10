package dev.aika.guil;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Flexbox sizing parity cases mirrored from upstream Taffy regressions: automatic margins absorb free space
 * before {@code justify-content} runs, a non-stretched child is measured without its own cross margins, the
 * intrinsic main size clamps the child's known cross size by its cross limits, an aspect ratio transfers a
 * definite cross size into the main axis, and a stretched cross size never becomes negative.
 */
class FlexSizingParityTest {

    @Test
    void autoMarginsAbsorbFreeSpaceBeforeJustifyContent() {
        Node centered = Node.leaf().size(50, 50).marginLeft(Length.auto()).marginRight(Length.auto());
        Node centeredRow = Node.row(centered).justifyContent(Justify.CENTER).width(200).height(200);
        centeredRow.computeLayout();
        assertEquals(75f, centered.layout().x());

        Node trailing = Node.leaf().size(50, 50).marginLeft(Length.auto());
        Node endRow = Node.row(trailing).justifyContent(Justify.FLEX_END).width(200).height(200);
        endRow.computeLayout();
        assertEquals(150f, trailing.layout().x());

        Node leading = Node.leaf().size(50, 50).marginRight(Length.auto());
        Node leadingRow = Node.row(leading).justifyContent(Justify.CENTER).width(200).height(200);
        leadingRow.computeLayout();
        assertEquals(0f, leading.layout().x());
    }

    @Test
    void autoMarginConsumesSpaceSharedWithFollowingSiblings() {
        Node first = Node.leaf().size(50, 50).marginRight(Length.auto());
        Node second = Node.leaf().size(50, 50);
        Node row = Node.row(first, second).justifyContent(Justify.CENTER).width(200).height(200);

        row.computeLayout();
        assertEquals(0f, first.layout().x());
        assertEquals(150f, second.layout().x());
    }

    @Test
    void autoMarginsAbsorbFreeSpaceBeforeJustifyContentOnTheColumnAxis() {
        Node centered = Node.leaf().size(50, 50).marginTop(Length.auto()).marginBottom(Length.auto());
        Node column = Node.column(centered).justifyContent(Justify.CENTER).width(200).height(200);

        column.computeLayout();
        assertEquals(75f, centered.layout().y());
    }

    @Test
    void nonStretchContainerChildIsMeasuredWithoutItsOwnMargin() {
        Node text = Node.leaf(FILL_AVAILABLE_WIDTH);
        Node block = Node.block(text).alignSelf(Align.START).marginLeft(20);
        Node column = Node.column(block).width(100);

        column.computeLayout();
        assertEquals(20f, block.layout().x());
        assertEquals(80f, block.layout().width());
        assertEquals(80f, text.layout().width());
    }

    @Test
    void intrinsicMainSizeClampsKnownCrossSizeByMaxWidth() {
        Node child = Node.leaf(WIDE_CONTENT).flexBasis(Length.px(0)).flexGrow(1).widthPercent(100).maxWidth(200);
        Node column = Node.column(child).width(300);

        column.computeLayout();
        assertEquals(200f, child.layout().width());
        assertEquals(25f, child.layout().height());
        assertEquals(25f, column.layout().height());
    }

    @Test
    void definiteCrossSizeTransfersThroughAspectRatioIntoTheMainAxis() {
        Node tall = Node.leaf().aspectRatio(0.5f);
        Node column = Node.column(tall).width(100);

        column.computeLayout();
        assertEquals(100f, tall.layout().width());
        assertEquals(200f, tall.layout().height());
        assertEquals(200f, column.layout().height());

        Node wide = Node.leaf().aspectRatio(2f);
        Node row = Node.row(wide).height(100);

        row.computeLayout();
        assertEquals(200f, wide.layout().width());
        assertEquals(100f, wide.layout().height());
        assertEquals(200f, row.layout().width());
    }

    @Test
    void stretchedChildWithMarginsExceedingTheContainerHasZeroWidth() {
        Node child = Node.row(Node.leaf().size(5, 5)).height(10).marginLeft(30).marginRight(10);
        Node column = Node.column(child).width(20);

        column.computeLayout();
        assertEquals(30f, child.layout().x());
        assertEquals(0f, child.layout().width());
    }

    /** Reports the available width (up to 500px) as its content width, so a shrink-to-fit leaf tracks it. */
    private static final Measure FILL_AVAILABLE_WIDTH =
        input -> new Size(Math.min(input.resolvedWidthOr(500.0f), 500.0f), 10.0f);

    /** Reports a height that depends on whether it is measured at or below 200px. */
    private static final Measure WIDE_CONTENT = input -> {
        float width = Math.min(input.resolvedWidthOr(200.0f), 300.0f);
        return new Size(width, width > 200.0f ? 15.0f : 25.0f);
    };
}
