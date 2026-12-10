package dev.aika.guil;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Ported from upstream Taffy's {@code tests/hand_written/oof_hoisting.rs} (pinned 6d53ad8f).
 *
 * <p>Upstream asserts {@code Layout.location} relative to the box's <em>containing block</em>.
 * GUIL deliberately publishes parent-relative {@link Node#layout()} coordinates and exposes
 * root-relative {@link Node#absoluteBounds()} instead, so every upstream expectation is
 * translated to {@code absoluteBounds()} (or to the parent-relative equivalent) and the
 * translation is noted per test.
 */
class OutOfFlowHoistingTest {

    /**
     * Upstream {@code absolute_skips_static_parent}.
     *
     * <p>Translated: upstream expects a containing-block-relative location of (10, 20); the
     * containing block here sits at the root origin, so {@code absoluteBounds()} carries the
     * same numbers, and the parent-relative value is offset by the static parent's margin.
     */
    @Test
    void absoluteSkipsStaticParent() {
        for (Display display : new Display[] { Display.BLOCK, Display.FLEX, Display.GRID }) {
            Node absolute = Node.leaf().absolute().left(10).top(20).size(30, 30);
            Node staticParent = Node.block(absolute)
                .editStyle(style -> style.display(display))
                .margin(40, 40)
                .size(50, 50);
            Node containingBlock = Node.block(staticParent).relative().size(200, 200);

            containingBlock.computeLayout();

            assertEquals(new Rect(10, 20, 30, 30), absolute.absoluteBounds(), display.toString());
            assertEquals(new Rect(-30, -20, 30, 30), absolute.layout().bounds(), display.toString());
        }
    }

    /**
     * Upstream {@code static_position_is_containing_block_relative}.
     *
     * <p>Translated: the containing block is at the root origin, so {@code absoluteBounds()}
     * equals upstream's containing-block-relative location.
     */
    @Test
    void staticPositionIsContainingBlockRelative() {
        for (Display display : new Display[] { Display.BLOCK, Display.FLEX, Display.GRID }) {
            Node absolute = Node.leaf().absolute().size(30, 30);
            Node sibling = Node.leaf().size(50, 50);
            Node staticParent = Node.block(sibling, absolute)
                .editStyle(style -> style.display(display))
                .margin(40, 40)
                .size(100, 100);
            Node containingBlock = Node.block(staticParent).relative().size(200, 200);

            containingBlock.computeLayout();

            // Block: below the in-flow sibling. Flex/grid: at the content-box start.
            Rect expected = display == Display.BLOCK
                ? new Rect(40, 90, 30, 30)
                : new Rect(40, 40, 30, 30);
            assertEquals(expected, absolute.absoluteBounds(), display.toString());
        }
    }

    /**
     * Upstream {@code fixed_hoists_to_root}.
     *
     * <p>Translated: upstream expects a root-relative location of (5, 5); that is exactly
     * {@code absoluteBounds()} in GUIL, while the parent-relative value is shifted by the
     * positioned parent's 50px margin.
     */
    @Test
    void fixedHoistsToRoot() {
        Node fixed = Node.leaf().position(Position.FIXED).left(5).top(5).size(10, 10);
        Node positionedParent = Node.block(fixed).relative().margin(50, 50).size(50, 50);
        Node root = Node.block(positionedParent).size(200, 200);

        root.computeLayout();

        assertEquals(new Rect(5, 5, 10, 10), fixed.absoluteBounds());
        assertEquals(new Rect(-45, -45, 10, 10), fixed.layout().bounds());
    }

    /**
     * Upstream {@code absolute_within_absolute}.
     *
     * <p>Translated: the inner box's parent <em>is</em> its containing block (no padding or
     * border), so its parent-relative {@code layout()} matches upstream's location verbatim;
     * {@code absoluteBounds()} additionally includes the outer box's offset.
     */
    @Test
    void absoluteWithinAbsolute() {
        Node inner = Node.leaf().absolute().right(0).bottom(0).size(10, 10);
        Node outer = Node.block(inner).absolute().left(20).top(20).size(50, 50);
        Node root = Node.block(outer).size(200, 200);

        root.computeLayout();

        assertEquals(new Rect(20, 20, 50, 50), outer.absoluteBounds());
        assertEquals(new Rect(40, 40, 10, 10), inner.layout().bounds());
        assertEquals(new Rect(60, 60, 10, 10), inner.absoluteBounds());
    }

    /**
     * Upstream {@code fixed_within_absolute_hoists_to_root}.
     *
     * <p>Translated: the absolute box is positioned against the relative ancestor (parent is
     * that same ancestor, so {@code layout()} matches upstream); the fixed box is asserted
     * root-relative via {@code absoluteBounds()}, which upstream's location also is.
     */
    @Test
    void fixedWithinAbsoluteHoistsToRoot() {
        Node fixed = Node.leaf().position(Position.FIXED).left(1).top(2).size(10, 10);
        Node absolute = Node.block(fixed).absolute().left(20).top(20).size(50, 50);
        Node containingBlock = Node.block(absolute).relative().margin(30, 30).size(100, 100);
        Node root = Node.block(containingBlock).size(200, 200);

        root.computeLayout();

        assertEquals(new Rect(20, 20, 50, 50), absolute.layout().bounds());
        assertEquals(new Rect(50, 50, 50, 50), absolute.absoluteBounds());
        assertEquals(new Rect(1, 2, 10, 10), fixed.absoluteBounds());
    }

    /**
     * Upstream {@code hoisting_survives_cache_hits}.
     *
     * <p>Translated: upstream dirties the containing block with {@code mark_dirty(cb)}; GUIL has
     * no public dirty-marking API and any style edit clears the node <em>and all its ancestors</em>.
     * The equivalent "relayout with a hot descendant cache" is produced by editing a trailing
     * sibling spacer, which clears only the spacer and the root, so the four static ancestors keep
     * their cached outputs and must still re-propagate the hoisted candidate. Upstream's
     * containing-block-relative (10, 20) becomes {@code absoluteBounds()} since the containing
     * block is the root.
     */
    @Test
    void hoistingSurvivesCacheHits() {
        Node absolute = Node.leaf().absolute().left(10).top(20).size(30, 30);
        Node staticAncestor = Node.block(absolute).size(50, 50);
        for (int i = 0; i < 3; i++) {
            staticAncestor = Node.block(staticAncestor).size(50, 50);
        }
        Node spacer = Node.leaf().height(0);
        Node containingBlock = Node.block(staticAncestor, spacer).relative().size(200, 200);

        containingBlock.computeLayout();
        assertEquals(new Rect(10, 20, 30, 30), absolute.absoluteBounds());

        // Recompute without dirtying anything: everything hits the cache.
        containingBlock.computeLayout();
        assertEquals(new Rect(10, 20, 30, 30), absolute.absoluteBounds());
        assertEquals(1L, absolute.layoutRevision());

        // Relayout with the same constraints: the static ancestors are served from the cache.
        long ancestorRevision = staticAncestor.layoutRevision();
        spacer.height(10);
        containingBlock.computeLayout();
        assertEquals(new Rect(10, 20, 30, 30), absolute.absoluteBounds());
        assertEquals(ancestorRevision, staticAncestor.layoutRevision());
        assertEquals(1L, absolute.layoutRevision());

        // Changing the abspos box's styles relays it out through its containing block.
        absolute.left(15);
        containingBlock.computeLayout();
        assertEquals(new Rect(15, 20, 30, 30), absolute.absoluteBounds());
    }

    /**
     * Upstream {@code rounding_uses_containing_block_offsets}.
     *
     * <p>Translated: rounding is on by default in GUIL. The containing block's cumulative x
     * rounds 20.3 to 20 and the absolute box's cumulative x rounds 30.9 to 31, so the
     * parent-relative {@code layout()} is 11 (as upstream's containing-block-relative value)
     * and {@code absoluteBounds()} is 31.
     */
    @Test
    void roundingUsesContainingBlockOffsets() {
        Node absolute = Node.leaf().absolute().left(10.6f).top(10.6f).size(10, 10);
        Node staticParent = Node.block(absolute).size(50, 50);
        Node containingBlock = Node.block(staticParent).relative().margin(20.3f, 20.3f).size(100, 100);
        Node root = Node.block(containingBlock).size(200, 200);

        root.computeLayout();

        assertEquals(new Rect(20, 20, 100, 100), containingBlock.layout().bounds());
        assertEquals(new Rect(11, 11, 10, 10), absolute.layout().bounds());
        assertEquals(new Rect(31, 31, 10, 10), absolute.absoluteBounds());
    }

    /**
     * Upstream {@code claim_change_relayouts_with_hot_cache}.
     *
     * <p>Translated: upstream's containing-block-relative location stays (10, 20) across the
     * claim change. GUIL's parent-relative {@code layout()} is (10, 20) only while the middle
     * node owns the box; while the box is hoisted past the static middle node it is offset by
     * that node's 40px margin, and {@code absoluteBounds()} stays (10, 20) until the middle
     * node claims the box, after which it gains the middle node's 40px offset.
     */
    @Test
    void claimChangeRelayoutsWithHotCache() {
        Node absolute = Node.leaf().absolute().left(10).top(20).size(30, 30);
        Node middle = Node.block(absolute).margin(40, 40).size(50, 50);
        Node containingBlock = Node.block(middle).relative().size(200, 200);

        containingBlock.computeLayout();
        assertEquals(new Rect(-30, -20, 30, 30), absolute.layout().bounds());
        assertEquals(new Rect(10, 20, 30, 30), absolute.absoluteBounds());

        // Making the middle node positioned lets it claim the abspos box.
        middle.position(Position.RELATIVE);
        containingBlock.computeLayout();
        assertEquals(new Rect(10, 20, 30, 30), absolute.layout().bounds());
        assertEquals(new Rect(40, 40, 50, 50), middle.layout().bounds());
        assertEquals(new Rect(50, 60, 30, 30), absolute.absoluteBounds());

        // Back to static: the outer containing block claims it again.
        middle.position(Position.STATIC);
        containingBlock.computeLayout();
        assertEquals(new Rect(-30, -20, 30, 30), absolute.layout().bounds());
        assertEquals(new Rect(40, 40, 50, 50), middle.layout().bounds());
        assertEquals(new Rect(10, 20, 30, 30), absolute.absoluteBounds());
    }

    /**
     * Upstream {@code fixed_claim_change_relayouts_with_hot_cache}.
     *
     * <p>Translated: upstream's fixed box is root-relative in both assertions, which is exactly
     * GUIL's {@code absoluteBounds()}. Note that GUIL never lets an intermediate ancestor claim
     * fixed boxes ({@code internal/PositionedLayout.split} only claims {@code ABSOLUTE}), so the
     * claim-change half of upstream's doc comment has no GUIL behaviour to assert; the upstream
     * body only dirties the fixed box, which is what is ported here.
     */
    @Test
    void fixedClaimChangeRelayoutsWithHotCache() {
        Node fixed = Node.leaf().position(Position.FIXED).left(5).top(5).size(10, 10);
        Node absolute = Node.block(fixed).absolute().left(50).top(50).size(80, 80);
        Node root = Node.block(absolute).size(200, 200);

        root.computeLayout();
        assertEquals(new Rect(5, 5, 10, 10), fixed.absoluteBounds());
        assertEquals(new Rect(50, 50, 80, 80), absolute.absoluteBounds());

        // Dirty only the fixed box: it must still be re-laid out via the root.
        fixed.left(7);
        root.computeLayout();
        assertEquals(new Rect(7, 5, 10, 10), fixed.absoluteBounds());
        assertEquals(new Rect(50, 50, 80, 80), absolute.absoluteBounds());
    }

    /**
     * Upstream {@code content_change_inside_hoisted_subtree}.
     *
     * <p>Translated: upstream only checks the hoisted box's size; its location (10, 10) is
     * additionally asserted root-relative.
     */
    @Test
    void contentChangeInsideHoistedSubtree() {
        Node inner = Node.leaf().size(10, 10);
        Node absolute = Node.block(inner).absolute().left(10).top(10);
        Node staticParent = Node.block(absolute).size(50, 50);
        Node containingBlock = Node.block(staticParent).relative().size(200, 200);

        containingBlock.computeLayout();
        assertEquals(new Rect(10, 10, 10, 10), absolute.absoluteBounds());

        // Grow the inner leaf: the hoisted abspos box must resize.
        inner.size(20, 30);
        containingBlock.computeLayout();
        assertEquals(new Rect(10, 10, 20, 30), absolute.absoluteBounds());
    }

    /**
     * Upstream {@code hiding_an_ancestor_zeroes_out_of_flow_layout}.
     *
     * <p>Translated: GUIL has no {@code Layout.size} accessor, so the zero size is asserted on
     * the width/height of both the rounded and the unrounded snapshot.
     */
    @Test
    void hidingAnAncestorZeroesOutOfFlowLayout() {
        for (Position position : new Position[] { Position.ABSOLUTE, Position.FIXED }) {
            for (Position parentPosition : new Position[] { Position.STATIC, Position.RELATIVE }) {
                Node outOfFlow = Node.leaf().position(position).size(30, 30);
                Node parent = Node.block(outOfFlow).position(parentPosition).size(50, 50);
                Node root = Node.block(parent).size(200, 200);
                String label = position + " in " + parentPosition;

                root.computeLayout();
                assertEquals(30f, outOfFlow.layout().width(), label);
                assertEquals(30f, outOfFlow.layout().height(), label);

                parent.editStyle(style -> style.display(Display.NONE));
                root.computeLayout();
                assertEquals(0f, outOfFlow.unroundedLayout().width(), label);
                assertEquals(0f, outOfFlow.unroundedLayout().height(), label);
                assertEquals(0f, outOfFlow.layout().width(), label);
                assertEquals(0f, outOfFlow.layout().height(), label);
            }
        }
    }

    /**
     * Upstream {@code initial_containing_block::inset_zero_fills_viewport}.
     *
     * <p>Translated: upstream's location (-10, -20) is relative to the root's border box, so the
     * parent-relative {@code layout()} keeps that value and {@code absoluteBounds()} places the
     * box at the viewport origin.
     */
    @Test
    void insetZeroFillsViewport() {
        for (Position position : new Position[] { Position.ABSOLUTE, Position.FIXED }) {
            Node outOfFlow = Node.leaf().position(position).inset(0);
            Node root = initialContainingBlockRoot(outOfFlow);

            root.computeLayout(800, 600);

            assertEquals(new Rect(-10, -20, 800, 600), outOfFlow.layout().bounds(), position.toString());
            assertEquals(new Rect(0, 0, 800, 600), outOfFlow.absoluteBounds(), position.toString());
        }
    }

    /**
     * Upstream {@code initial_containing_block::static_position_is_unaffected}.
     *
     * <p>Translated: upstream's location (5, 5) is relative to the root's border box, so the
     * parent-relative {@code layout()} keeps that value and {@code absoluteBounds()} adds the
     * root's own margin offset.
     */
    @Test
    void staticPositionIsUnaffected() {
        Node outOfFlow = Node.leaf().absolute().size(50, 50);
        Node root = initialContainingBlockRoot(outOfFlow);

        root.computeLayout(800, 600);

        assertEquals(new Rect(5, 5, 50, 50), outOfFlow.layout().bounds());
        assertEquals(new Rect(15, 25, 50, 50), outOfFlow.absoluteBounds());
    }

    /**
     * Upstream {@code initial_containing_block::fixed_root_is_positioned_by_its_insets}.
     *
     * <p>Translated: the root has no parent, so {@code layout()} and {@code absoluteBounds()}
     * share the same frame; both are asserted.
     */
    @Test
    void fixedRootIsPositionedByItsInsets() {
        Node root = Node.leaf().position(Position.FIXED)
            .top(Length.percent(10)).right(10).size(100, 50);

        root.computeLayout(800, 600);

        assertEquals(new Rect(690, 60, 100, 50), root.layout().bounds());
        assertEquals(new Rect(690, 60, 100, 50), root.absoluteBounds());
    }

    /** Root of upstream's initial-containing-block fixture: block, margin 10/20, border 5. */
    private static Node initialContainingBlockRoot(Node child) {
        return Node.block(child)
            .margin(Length.px(20), Length.px(10), Length.px(20), Length.px(10))
            .border(5);
    }
}
