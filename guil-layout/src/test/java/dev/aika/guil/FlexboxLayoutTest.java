package dev.aika.guil;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class FlexboxLayoutTest {

    @Test
    void specExample1RowGap() {
        var first = Node.leaf().size(100, 50);
        var second = Node.leaf().size(100, 50);
        var root = Node.row(first, second).gap(10);

        root.computeLayout(800, 600);
        assertEquals(110f, second.layout().x());
        assertEquals(210f, root.layout().width());
        assertEquals(50f, root.layout().height());
    }

    @Test
    void percentageRowGapRequiresDefiniteHeight() {
        Node first = Node.leaf().size(50, 50);
        Node second = Node.leaf().size(50, 50);
        Node column = Node.column(first, second).gapY(Length.percent(10));

        column.computeLayout(100, 200);
        assertEquals(100f, column.layout().height());
        assertEquals(50f, second.layout().y());

        column.minHeight(150).maxHeight(150).computeLayout(100, 200);
        assertEquals(150f, column.layout().height());
        assertEquals(50f, second.layout().y());

        column.height(150).computeLayout(100, 200);
        assertEquals(65f, second.layout().y());
    }

    @Test
    void percentageRowGapUsesDefiniteFlexItemHeight() {
        Node first = Node.leaf().size(50, 50);
        Node second = Node.leaf().size(50, 50);
        Node column = Node.column(first, second).gapY(Length.percent(10)).flexGrow(1);
        Node parent = Node.column(column).minHeight(150);

        parent.computeLayout(100, 200);
        assertEquals(150f, column.layout().height());
        assertEquals(50f, second.layout().y());

        parent.height(150).computeLayout(100, 200);
        assertEquals(150f, column.layout().height());
        assertEquals(65f, second.layout().y());

        column.width(150).aspectRatio(1);
        parent.height(Length.AUTO).minHeight(Length.AUTO).computeLayout(200, 200);
        assertEquals(150f, column.layout().height());
        assertEquals(65f, second.layout().y());

        Node fixedBasisFirst = Node.leaf().size(50, 50);
        Node fixedBasisSecond = Node.leaf().size(50, 50);
        Node fixedBasisColumn = Node.column(fixedBasisFirst, fixedBasisSecond)
            .gapY(Length.percent(10))
            .flexBasis(Length.px(150));
        Node autoParent = Node.column(fixedBasisColumn);
        autoParent.computeLayout(100, 200);
        assertEquals(150f, fixedBasisColumn.layout().height());
        assertEquals(65f, fixedBasisSecond.layout().y());
    }

    @Test
    void percentageRowGapRespectsDefiniteHeightDuringCrossMeasureAndBaseline() {
        Node wrapFirst = Node.leaf().size(50, 50);
        Node wrapSecond = Node.leaf().size(50, 50);
        Node wrapping = Node.column(wrapFirst, wrapSecond)
            .flexWrap(FlexWrap.WRAP)
            .gapY(Length.percent(10))
            .flexGrow(1);
        Node colParent = Node.column(wrapping).minHeight(100).alignItems(Align.START);

        colParent.computeLayout(200, 200);
        assertEquals(50f, wrapping.layout().width());
        assertEquals(50f, wrapSecond.layout().y());

        colParent.height(100).computeLayout(200, 200);
        assertEquals(100f, wrapping.layout().width());
        assertEquals(50f, wrapSecond.layout().x());

        Node baseFirst = Node.leaf().size(50, 50);
        Node baseSecond = Node.leaf().size(50, 50);
        Node baseColumn = Node.column(baseFirst, baseSecond).gapY(Length.percent(10));
        Node baselineRow = Node.row(baseColumn, Node.leaf().size(20, 20)).alignItems(Align.BASELINE);

        baselineRow.computeLayout(200, 200);
        assertEquals(50f, baseSecond.layout().y());
    }

    @Test
    void percentageRowGapUsesStretchedFlexItemHeight() {
        Node first = Node.leaf().size(50, 50).flexShrink(0);
        Node second = Node.leaf().size(50, 50).flexShrink(0);
        Node column = Node.column(first, second).gapY(Length.percent(10));
        Node parent = Node.row(column);

        parent.computeLayout(100, 200);
        assertEquals(100f, column.layout().height());
        assertEquals(60f, second.layout().y());

        column.heightPercent(100);
        parent.computeLayout(100, 200);
        assertEquals(100f, column.layout().height());
        assertEquals(50f, second.layout().y());

        parent.height(100).computeLayout(100, 200);
        assertEquals(60f, second.layout().y());

        column.height(Length.AUTO);
        parent.height(Length.AUTO).alignItems(Align.START).computeLayout(100, 200);
        assertEquals(100f, column.layout().height());
        assertEquals(50f, second.layout().y());
    }

    @Test
    void percentageRowGapUsesAspectRatioWithStretchedWidth() {
        Node first = Node.leaf().size(50, 50).flexShrink(0);
        Node second = Node.leaf().size(50, 50).flexShrink(0);
        Node column = Node.column(first, second).aspectRatio(1).gapY(Length.percent(10));
        Node parent = Node.column(column).width(100);

        parent.computeLayout(100, 200);
        assertEquals(100f, column.layout().width());
        assertEquals(100f, column.layout().height());
        assertEquals(60f, second.layout().y());
    }

    @Test
    void percentageRowGapUsesPercentageFlexBasisOnlyWithDefiniteParentHeight() {
        Node first = Node.leaf().size(50, 50).flexShrink(0);
        Node second = Node.leaf().size(50, 50).flexShrink(0);
        Node column = Node.column(first, second).height(100).flexBasis(Length.percent(100))
            .gapY(Length.percent(10));
        Node parent = Node.column(column).width(100);

        parent.computeLayout(100, 200);
        assertEquals(100f, column.layout().height());
        assertEquals(50f, second.layout().y());

        parent.minHeight(100).maxHeight(100).computeLayout(100, 200);
        assertEquals(50f, second.layout().y());

        parent.height(100).computeLayout(100, 200);
        assertEquals(100f, column.layout().height());
        assertEquals(60f, second.layout().y());
    }

    @Test
    void percentageRowGapInAbsoluteFlexboxRequiresDefiniteHeight() {
        for (Display parentDisplay : new Display[]{Display.BLOCK, Display.FLEX, Display.GRID}) {
            Node first = Node.leaf().size(50, 50);
            Node second = Node.leaf().size(50, 50);
            Node column = Node.column(first, second).position(Position.ABSOLUTE).top(0).gapY(Length.percent(10));
            Node parent = Node.column(column).display(parentDisplay).size(100, 150);

            parent.computeLayout(100, 150);
            assertEquals(50f, second.layout().y(), parentDisplay.name());

            column.bottom(0);
            parent.computeLayout(100, 150);
            assertEquals(65f, second.layout().y(), parentDisplay.name());
        }
    }

    @Test
    void rowStretchesAutoHeightChildrenAndAllowsExplicitCentering() {
        Node auto = Node.leaf().width(10);
        Node fixed = Node.leaf().size(10, 10);
        Node row = Node.row(auto, fixed).size(40, 40);

        row.computeLayout(40, 40);
        assertEquals(40f, auto.layout().height());
        assertEquals(10f, fixed.layout().height());
        assertEquals(0f, fixed.layout().y());

        row.alignItems(Align.CENTER).computeLayout(40, 40);
        assertEquals(15f, fixed.layout().y());
    }

    @Test
    void specGrowVsFlexGrow() {
        var a1 = Node.leaf().width(50).grow(1);
        var b1 = Node.leaf().width(100).grow(1);
        var r1 = Node.row(a1, b1).width(300);
        r1.computeLayout(300, 100);
        assertEquals(150f, a1.layout().width());
        assertEquals(150f, b1.layout().width());

        var a2 = Node.leaf().width(50).flexGrow(1);
        var b2 = Node.leaf().width(100).flexGrow(1);
        var r2 = Node.row(a2, b2).width(300);
        r2.computeLayout(300, 100);
        assertEquals(125f, a2.layout().width());
        assertEquals(175f, b2.layout().width());
    }

    @Test
    void specExample3TextWrapAndInvalidateMeasure() {
        var text = new StringBuilder("Hi");
        var label = Node.leaf(input -> {
            var width = input.availableWidth();
            int perLine = Math.max(1, text.length());
            if (width instanceof AvailableSpace.Definite finite) {
                perLine = Math.max(1, (int) (finite.value() / 10));
            } else if (width == AvailableSpace.Intrinsic.MIN_CONTENT) {
                perLine = 1;
            }
            int lines = Math.max(1, (int) Math.ceil((double) text.length() / perLine));
            return new Size(Math.min(text.length(), perLine) * 10, lines * 20);
        }).padding(0, 8);
        var root = Node.column(label).width(60);
        var availableWidth = AvailableSpace.available(60);
        var availableHeight = AvailableSpace.maxContent();

        root.computeLayout(availableWidth, availableHeight);
        assertEquals(20f, label.layout().height());
        assertEquals(60f, label.layout().width());

        text.replace(0, text.length(), "Hello GUIL");
        label.invalidateMeasure();
        root.computeLayout(availableWidth, availableHeight);
        assertEquals(60f, label.layout().height());
        assertEquals(60f, label.layout().width());
    }

    @Test
    void mainAxisOnlyQueryDoesNotMeasureItemCrossSizes() {
        // The outer row asks the inner row for its main (horizontal) size only. Sizing the inner
        // row's cross axis would measure the leaf's height at every width it is tried at, which is
        // the expensive part of the query. (Without the short-circuit the leaf is measured 9 times.)
        var calls = new AtomicInteger();
        Node leaf = Node.leaf(countingText(calls));
        Node root = Node.row(Node.row(leaf)).width(50);

        root.computeLayout(AvailableSpace.maxContent(), AvailableSpace.maxContent());

        assertEquals(50f, leaf.layout().width());
        assertEquals(20f, leaf.layout().height());
        assertEquals(7, calls.get());
    }

    @Test
    void stretchedItemInSingleLineWithDefiniteCrossSizeSkipsHypotheticalCrossMeasure() {
        var stretchedCalls = new AtomicInteger();
        Node stretchedLeaf = Node.leaf(countingText(stretchedCalls));
        Node stretched = Node.row(stretchedLeaf).height(100.0f);

        stretched.computeLayout(AvailableSpace.maxContent(), AvailableSpace.maxContent());

        assertEquals(80f, stretchedLeaf.layout().width());
        assertEquals(100f, stretchedLeaf.layout().height());

        var startCalls = new AtomicInteger();
        Node startLeaf = Node.leaf(countingText(startCalls));
        Node start = Node.row(startLeaf).height(100.0f).alignItems(Align.START);

        start.computeLayout(AvailableSpace.maxContent(), AvailableSpace.maxContent());

        assertEquals(80f, startLeaf.layout().width());
        assertEquals(10f, startLeaf.layout().height());
        assertEquals(startCalls.get() - 1, stretchedCalls.get());
    }

    private static Measure countingText(AtomicInteger calls) {
        return input -> {
            calls.incrementAndGet();
            AvailableSpace space = input.availableWidth();
            float width = space instanceof AvailableSpace.Definite d ? Math.max(20, Math.min(d.value(), 80))
                : space == AvailableSpace.Intrinsic.MIN_CONTENT ? 20 : 80;
            float height = 10f * (float) Math.ceil(4.0 / (int) (width / 20));
            return new Size(width, (float) input.knownHeight().orElse(height));
        };
    }

    @Test
    void columnReverseAutoMarginGapAccumulationMatchesBaselineRounding() {
        Node first = Node.leaf().height(13.5f).marginTop(0.76f).marginBottom(2.25f);
        Node second = Node.leaf().height(99.25f).marginTop(Length.AUTO).marginBottom(8.25f);
        Node root = Node.column(first, second).flexDirection(FlexDirection.COLUMN_REVERSE)
            .width(42).padding(2).gap(4).justifyContent(Justify.START);

        root.computeLayout(AvailableSpace.available(210), AvailableSpace.available(150), LayoutOptions.DEFAULT);
        assertEquals(108f, first.layout().y());
        assertEquals(2f, second.layout().y());
    }
}
