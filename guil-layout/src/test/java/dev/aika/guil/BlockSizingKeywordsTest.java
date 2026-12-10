package dev.aika.guil;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Block-layout support for the CSS sizing keywords ({@code min-content}, {@code max-content},
 * {@code fit-content}, {@code fit-content(...)}, {@code stretch}).
 *
 * <p>Each case uses a leaf whose intrinsic sizes are known exactly: 50px min-content width,
 * 300px max-content width and 10px content height.
 */
class BlockSizingKeywordsTest {

    private static final float MIN_CONTENT_W = 50.0f;
    private static final float MAX_CONTENT_W = 300.0f;
    private static final float CONTENT_H = 10.0f;

    /** Leaf measure: min-content 50, max-content 300, clamped to a definite available width. */
    private static Measure content() {
        return input -> {
            float width;
            if (input.knownWidth().isPresent()) {
                width = (float) input.knownWidth().getAsDouble();
            } else if (input.availableWidth() == AvailableSpace.Intrinsic.MIN_CONTENT) {
                width = MIN_CONTENT_W;
            } else if (input.availableWidth() instanceof AvailableSpace.Definite definite) {
                width = Math.min(definite.value(), MAX_CONTENT_W);
            } else {
                width = MAX_CONTENT_W;
            }
            width = Math.max(width, MIN_CONTENT_W);
            float height = input.knownHeight().isPresent()
                ? (float) input.knownHeight().getAsDouble()
                : CONTENT_H;
            return new Size(width, height);
        };
    }

    private static Node leaf() {
        return Node.leaf(content());
    }

    @Test
    void minContentWidthShrinksBelowTheStretchWidth() {
        Node child = leaf().width(Length.minContent());
        Node root = Node.block(child).size(400, 200);

        root.computeLayout(400, 200);

        assertEquals(MIN_CONTENT_W, child.layout().width());
        assertEquals(0.0f, child.layout().x());
    }

    @Test
    void maxContentWidthIgnoresTheStretchWidth() {
        Node child = leaf().width(Length.maxContent());
        Node root = Node.block(child).size(400, 200);

        root.computeLayout(400, 200);

        assertEquals(MAX_CONTENT_W, child.layout().width());
    }

    @Test
    void fitContentClampsMaxContentToTheStretchWidth() {
        Node child = leaf().width(Length.fitContent());
        Node root = Node.block(child).size(400, 200);

        root.computeLayout(400, 200);

        assertEquals(MAX_CONTENT_W, child.layout().width());
    }

    @Test
    void fitContentLimitIsUsedAsTheAvailableWidth() {
        Node byPx = leaf().width(Length.fitContent(Length.px(120)));
        Node byPercent = leaf().width(Length.fitContent(Length.percent(25)));
        Node root = Node.block(byPx, byPercent).size(400, 200);

        root.computeLayout(400, 200);

        assertEquals(120.0f, byPx.layout().width());
        // 25% of the 400px containing block
        assertEquals(100.0f, byPercent.layout().width());
    }

    @Test
    void stretchWidthFillsTheContainingBlockMinusMargins() {
        Node child = leaf().width(Length.stretch()).margin(0, 15);
        Node root = Node.block(child).size(400, 200);

        root.computeLayout(400, 200);

        assertEquals(370.0f, child.layout().width());
    }

    @Test
    void stretchHeightFillsTheDefiniteContainerHeightMinusNonAdjoiningMargins() {
        // The root's block-axis margins are not collapsible, so the item's margins are
        // subtracted from the stretch size.
        Node child = leaf().height(Length.stretch()).margin(10, 0);
        Node root = Node.block(child).size(400, 200);

        root.computeLayout(400, 200);

        assertEquals(180.0f, child.layout().height());
        assertEquals(10.0f, child.layout().y());
    }

    @Test
    void stretchHeightIgnoresMarginsThatAdjoinTheContainingBlocksEdges() {
        Node grandchild = leaf().height(Length.stretch()).margin(10, 0);
        Node middle = Node.block(grandchild).size(400, 200);
        Node root = Node.block(middle).size(400, 600);

        root.computeLayout(400, 600);

        assertEquals(200.0f, grandchild.layout().height());
        assertEquals(0.0f, grandchild.layout().y());
    }

    @Test
    void stretchHeightFallsBackToContentWhenTheContainerHeightIsIndefinite() {
        Node child = leaf().height(Length.stretch());
        Node root = Node.block(child).width(400);

        root.computeLayout(400, 600);

        assertEquals(CONTENT_H, child.layout().height());
    }

    @Test
    void otherHeightKeywordsBehaveLikeAuto() {
        Node child = leaf().height(Length.maxContent());
        Node root = Node.block(child).size(400, 200);

        root.computeLayout(400, 200);

        assertEquals(CONTENT_H, child.layout().height());
    }

    @Test
    void contentBasedContainerWidthUsesTheChildsKeywordMeasureSpace() {
        Node child = leaf().width(Length.minContent());
        Node root = Node.block(child);

        root.computeLayout();

        assertEquals(MIN_CONTENT_W, root.layout().width());
        assertEquals(MIN_CONTENT_W, child.layout().width());
    }

    @Test
    void contentBasedContainerWidthUsesAFitContentLimit() {
        Node child = leaf().width(Length.fitContent(Length.px(120)));
        Node root = Node.block(child);

        root.computeLayout();

        assertEquals(120.0f, root.layout().width());
        assertEquals(120.0f, child.layout().width());
    }
}
