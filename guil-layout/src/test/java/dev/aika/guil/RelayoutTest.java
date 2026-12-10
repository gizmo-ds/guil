package dev.aika.guil;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Port of the upstream hand-written {@code tests/hand_written/relayout.rs}
 * (taffy 6d53ad8f). Upstream test names are preserved as method names.
 */
class RelayoutTest {

    @Test
    void relayout() {
        Node node1 = Node.leaf().size(8, 80);
        Node node0 = Node.flex(node1).alignSelf(Align.CENTER);
        Node node = Node.flex(node0).widthPercent(100).heightPercent(100);

        node.computeLayout(100, 100);
        Layout initial = node.layout();
        Layout initial0 = node0.layout();
        Layout initial1 = node1.layout();

        for (int i = 1; i < 10; i++) {
            node.computeLayout(100, 100);
            assertEquals(initial.x(), node.layout().x(), "root x on relayout " + i);
            assertEquals(initial.y(), node.layout().y(), "root y on relayout " + i);
            assertEquals(initial0.x(), node0.layout().x(), "node0 x on relayout " + i);
            assertEquals(initial0.y(), node0.layout().y(), "node0 y on relayout " + i);
            assertEquals(initial1.x(), node1.layout().x(), "node1 x on relayout " + i);
            assertEquals(initial1.y(), node1.layout().y(), "node1 y on relayout " + i);
        }
    }

    @Test
    void toggleRootDisplayNone() {
        Node node = Node.leaf().size(100, 100).display(Display.NONE);

        // Layout 1 (None)
        node.computeLayout();
        assertEquals(0f, node.layout().x());
        assertEquals(0f, node.layout().y());
        assertEquals(0f, node.layout().width());
        assertEquals(0f, node.layout().height());

        // Layout 2 (Flex)
        node.display(Display.FLEX);
        node.computeLayout();
        assertEquals(0f, node.layout().x());
        assertEquals(0f, node.layout().y());
        assertEquals(100f, node.layout().width());
        assertEquals(100f, node.layout().height());

        // Layout 3 (None)
        node.display(Display.NONE);
        node.computeLayout();
        assertEquals(0f, node.layout().x());
        assertEquals(0f, node.layout().y());
        assertEquals(0f, node.layout().width());
        assertEquals(0f, node.layout().height());
    }

    @Test
    void toggleRootDisplayNoneWithChildren() {
        Node child = Node.leaf().size(800, 100);
        Node parent = Node.flex(child).size(800, 100);
        Node root = Node.flex(parent);

        root.computeLayout();
        assertEquals(800f, child.layout().width());
        assertEquals(100f, child.layout().height());

        root.display(Display.NONE);
        root.computeLayout();
        assertEquals(0f, child.layout().width());
        assertEquals(0f, child.layout().height());

        root.style(LayoutStyle.DEFAULT);
        root.computeLayout();
        assertEquals(800f, parent.layout().width());
        assertEquals(100f, parent.layout().height());
        assertEquals(800f, child.layout().width());
        assertEquals(100f, child.layout().height());
    }

    @Test
    void toggleFlexChildDisplayNone() {
        Node node = Node.leaf().size(100, 100).display(Display.NONE);
        Node root = Node.flex(node).size(100, 100);

        // Layout 1 (None)
        root.computeLayout();
        assertEquals(0f, node.layout().x());
        assertEquals(0f, node.layout().y());
        assertEquals(0f, node.layout().width());
        assertEquals(0f, node.layout().height());

        // Layout 2 (Flex)
        node.display(Display.FLEX);
        root.computeLayout();
        assertEquals(0f, node.layout().x());
        assertEquals(0f, node.layout().y());
        assertEquals(100f, node.layout().width());
        assertEquals(100f, node.layout().height());

        // Layout 3 (None)
        node.display(Display.NONE);
        root.computeLayout();
        assertEquals(0f, node.layout().x());
        assertEquals(0f, node.layout().y());
        assertEquals(0f, node.layout().width());
        assertEquals(0f, node.layout().height());
    }

    @Test
    void toggleFlexContainerDisplayNone() {
        Node node = Node.leaf().size(100, 100).display(Display.NONE);
        Node root = Node.flex(node).size(100, 100).display(Display.NONE);

        // Layout 1 (None)
        root.computeLayout();
        assertEquals(0f, root.layout().x());
        assertEquals(0f, root.layout().y());
        assertEquals(0f, root.layout().width());
        assertEquals(0f, root.layout().height());

        // Layout 2 (Flex)
        root.display(Display.FLEX);
        root.computeLayout();
        assertEquals(0f, root.layout().x());
        assertEquals(0f, root.layout().y());
        assertEquals(100f, root.layout().width());
        assertEquals(100f, root.layout().height());

        // Layout 3 (None)
        root.display(Display.NONE);
        root.computeLayout();
        assertEquals(0f, root.layout().x());
        assertEquals(0f, root.layout().y());
        assertEquals(0f, root.layout().width());
        assertEquals(0f, root.layout().height());
    }

    @Test
    void toggleGridChildDisplayNone() {
        Node node = Node.leaf().size(100, 100).display(Display.NONE);
        Node root = Node.grid(node).size(100, 100);

        // Layout 1 (None)
        root.computeLayout();
        assertEquals(0f, node.layout().x());
        assertEquals(0f, node.layout().y());
        assertEquals(0f, node.layout().width());
        assertEquals(0f, node.layout().height());

        // Layout 2 (Grid)
        node.display(Display.GRID);
        root.computeLayout();
        assertEquals(0f, node.layout().x());
        assertEquals(0f, node.layout().y());
        assertEquals(100f, node.layout().width());
        assertEquals(100f, node.layout().height());

        // Layout 3 (None)
        node.display(Display.NONE);
        root.computeLayout();
        assertEquals(0f, node.layout().x());
        assertEquals(0f, node.layout().y());
        assertEquals(0f, node.layout().width());
        assertEquals(0f, node.layout().height());
    }

    @Test
    void toggleGridContainerDisplayNone() {
        Node node = Node.leaf().size(100, 100).display(Display.NONE);
        Node root = Node.grid(node).size(100, 100).display(Display.NONE);

        // Layout 1 (None)
        root.computeLayout();
        assertEquals(0f, root.layout().x());
        assertEquals(0f, root.layout().y());
        assertEquals(0f, root.layout().width());
        assertEquals(0f, root.layout().height());

        // Layout 2 (Grid)
        root.display(Display.GRID);
        root.computeLayout();
        assertEquals(0f, root.layout().x());
        assertEquals(0f, root.layout().y());
        assertEquals(100f, root.layout().width());
        assertEquals(100f, root.layout().height());

        // Layout 3 (None)
        root.display(Display.NONE);
        root.computeLayout();
        assertEquals(0f, root.layout().x());
        assertEquals(0f, root.layout().y());
        assertEquals(0f, root.layout().width());
        assertEquals(0f, root.layout().height());
    }

    @Test
    void relayoutIsStableWithRounding() {
        // <div style="width: 1920px; height: 1080px">
        //     <div style="width: 100%; left: 1.5px">
        //         <div style="width: 150px; justify-content: end">
        //             <div style="min-width: 300px" />
        //         </div>
        //     </div>
        // </div>
        Node inner = Node.leaf().minWidth(300);
        Node wrapper = Node.flex(inner).width(150).justifyContent(Justify.END);
        Node outer = Node.flex(wrapper).widthPercent(100).relative().left(1.5f);
        Node root = Node.flex(outer).size(1920, 1080);

        // Compute and assert initial layout (GUIL rounds by default, like upstream enable_rounding()).
        root.computeLayout();

        Layout initialRoot = root.layout();
        assertEquals(0f, initialRoot.x());
        assertEquals(0f, initialRoot.y());
        assertEquals(1920f, initialRoot.width());
        assertEquals(1080f, initialRoot.height());

        Layout initialOuter = outer.layout();
        assertEquals(2f, initialOuter.x());
        assertEquals(0f, initialOuter.y());
        assertEquals(1920f, initialOuter.width());
        assertEquals(1080f, initialOuter.height());

        Layout initialWrapper = wrapper.layout();
        assertEquals(0f, initialWrapper.x());
        assertEquals(0f, initialWrapper.y());
        assertEquals(150f, initialWrapper.width());
        assertEquals(1080f, initialWrapper.height());

        Layout initialInner = inner.layout();
        assertEquals(-150f, initialInner.x());
        assertEquals(0f, initialInner.y());
        assertEquals(300f, initialInner.width());
        assertEquals(1080f, initialInner.height());

        // Recompute and assert that the new layout matches the initial layout each time.
        // Upstream uses taffy.mark_dirty(root); GUIL has no public dirty flag, so force a full
        // recompute by invalidating the root's external measurement epoch.
        for (int i = 0; i < 5; i++) {
            root.invalidateMeasure();
            root.computeLayout();

            assertEquals(initialRoot.x(), root.layout().x(), "root x on relayout " + i);
            assertEquals(initialRoot.y(), root.layout().y(), "root y on relayout " + i);
            assertEquals(initialRoot.width(), root.layout().width(), "root width on relayout " + i);
            assertEquals(initialRoot.height(), root.layout().height(), "root height on relayout " + i);

            assertEquals(initialOuter.x(), outer.layout().x(), "outer x on relayout " + i);
            assertEquals(initialOuter.y(), outer.layout().y(), "outer y on relayout " + i);
            assertEquals(initialOuter.width(), outer.layout().width(), "outer width on relayout " + i);
            assertEquals(initialOuter.height(), outer.layout().height(), "outer height on relayout " + i);

            assertEquals(initialWrapper.x(), wrapper.layout().x(), "wrapper x on relayout " + i);
            // Upstream compares initial_wrapper.location.x against wrapper.location.y here; that is a
            // typo in relayout.rs, and it passes only because both values are zero. Compared faithfully.
            assertEquals(initialWrapper.y(), wrapper.layout().y(), "wrapper y on relayout " + i);
            assertEquals(initialWrapper.width(), wrapper.layout().width(), "wrapper width on relayout " + i);
            assertEquals(initialWrapper.height(), wrapper.layout().height(), "wrapper height on relayout " + i);

            assertEquals(initialInner.x(), inner.layout().x(), "inner x on relayout " + i);
            assertEquals(initialInner.y(), inner.layout().y(), "inner y on relayout " + i);
            assertEquals(initialInner.width(), inner.layout().width(), "inner width on relayout " + i);
            assertEquals(initialInner.height(), inner.layout().height(), "inner height on relayout " + i);
        }
    }

    @Test
    void blockChildDoesNotKeepCollapsedMarginAsFlexItem() {
        relayoutBlockParentAs(LayoutStyle.builder().display(Display.FLEX).flexDirection(FlexDirection.COLUMN).build());
    }

    @Test
    void blockChildDoesNotKeepCollapsedMarginAsGridItem() {
        relayoutBlockParentAs(LayoutStyle.builder().display(Display.GRID).build());
    }

    /**
     * ```html
     * <div style="display: block; width: 100px; height: 200px">
     *   <div style="display: block; height: 50px">
     *     <div style="display: block; height: 10px; margin-top: 20px"></div>
     *   </div>
     * </div>
     * ```
     *
     * <p>The outer box then becomes {@code container}. The inner box's margin collapses through the
     * middle box only while the middle box is in a block formatting context with its parent: as a
     * flex or grid item the middle box establishes an independent formatting context, which
     * contains the margin.
     */
    private static void relayoutBlockParentAs(LayoutStyle container) {
        LayoutStyle block = LayoutStyle.builder().display(Display.BLOCK).size(100, 200).build();
        LayoutStyle after = container.toBuilder().size(100, 200).build();

        RelayoutResult result = relayoutAndFresh(block, after, rootStyle -> {
            Node inner = Node.block().height(10).marginTop(20);
            Node middle = Node.block(inner).height(50);
            Node root = Node.block(middle).style(rootStyle);
            return List.of(root, middle, inner, root);
        });

        assertEquals(0f, result.fresh().get(1).y(), "the item is at the top of its container");
        assertEquals(20f, result.fresh().get(2).y(), "the item contains its child's margin");
        assertEquals(result.fresh(), result.relaid());
    }

    /**
     * ```html
     * <div style="display: grid; width: 100px">
     *   <div style="display: grid; flex-grow: 1; min-width: 40px; height: 20px"></div>
     *   <div style="display: block; flex-grow: 1; height: 20px"></div>
     * </div>
     * ```
     *
     * <p>The outer box then becomes {@code display: flex}. The grid container measured the first
     * item with {@code SizingMode::InherentSize}, which applies the item's {@code min-width}. The
     * flex container measures the same item's flex base size with {@code SizingMode::ContentSize},
     * which does not: both items have a flex base size of zero and grow equally.
     */
    @Test
    void flexBaseSizeIsNotAnsweredByAnInherentSizeMeasurement() {
        LayoutStyle grid = LayoutStyle.builder().display(Display.GRID).width(100).build();
        LayoutStyle flex = LayoutStyle.builder().display(Display.FLEX).width(100).build();

        RelayoutResult result = relayoutAndFresh(grid, flex, rootStyle -> {
            Node first = Node.leaf().display(Display.GRID).flexGrow(1).height(20).minWidth(40);
            Node second = Node.leaf().display(Display.BLOCK).flexGrow(1).height(20);
            Node root = Node.block(first, second).style(rootStyle);
            return List.of(root, first, second, root);
        });

        assertEquals(50f, result.fresh().get(1).width());
        assertEquals(50f, result.fresh().get(2).width());
        assertEquals(result.fresh(), result.relaid());
    }

    /**
     * <pre>
     * &lt;div style="display:flex;flex-direction:column;width:78px"&gt;
     *   &lt;div style="width:78px;height:62px"&gt;
     *     &lt;div style="display:flex;width:31px;height:86%"&gt; &lt;div style="height:19px"&gt;&lt;/div&gt;
     * &lt;/div&gt;&lt;/div&gt;&lt;/div&gt;
     * </pre>
     *
     * <p>Then the middle block's height becomes auto: the item's percentage no longer resolves
     * (CSS 2.1 §10.5) and it is 19px tall, not 53.32px.
     */
    @Test
    void aPercentageHeightIsNotReusedAfterItsContainingBlockLosesItsHeight() {
        LayoutStyle withHeight = LayoutStyle.builder().display(Display.BLOCK).width(78).height(62).build();
        LayoutStyle autoHeight = LayoutStyle.builder().display(Display.BLOCK).width(78).build();

        RelayoutResult result = relayoutAndFresh(withHeight, autoHeight, middleStyle -> {
            Node leaf = Node.block().height(19);
            Node item = Node.flex(leaf).width(31).heightPercent(86);
            Node middle = Node.block(item).style(middleStyle);
            Node root = Node.flex(middle).width(78).editStyle(b -> b.flexDirection(FlexDirection.COLUMN));
            return List.of(middle, item, leaf, root);
        });

        assertEquals(19f, result.fresh().get(1).height());
        assertEquals(result.fresh(), result.relaid());
    }

    // ---- Helpers ----

    private record RelayoutResult(List<Rect> relaid, List<Rect> fresh) {
    }

    /**
     * Lays out the tree that {@code build} makes with {@code before}, restyles the node that
     * {@code build} returns first with {@code after} and lays the tree out again. Returns the
     * unrounded layout of every node that {@code build} returns, alongside those of a fresh tree
     * built with {@code after} directly. {@code build} returns the root last.
     */
    private static RelayoutResult relayoutAndFresh(
        LayoutStyle before,
        LayoutStyle after,
        Function<LayoutStyle, List<Node>> build
    ) {
        List<Node> ids = build.apply(before);
        Node root = ids.get(ids.size() - 1);
        root.computeLayout();
        ids.get(0).style(after);
        root.computeLayout();
        List<Rect> relaid = geometry(ids);

        List<Node> freshIds = build.apply(after);
        Node freshRoot = freshIds.get(freshIds.size() - 1);
        freshRoot.computeLayout();
        return new RelayoutResult(relaid, geometry(freshIds));
    }

    private static List<Rect> geometry(List<Node> ids) {
        List<Rect> layouts = new ArrayList<>(ids.size());
        for (Node node : ids) {
            Layout layout = node.unroundedLayout();
            layouts.add(new Rect(layout.x(), layout.y(), layout.width(), layout.height()));
        }
        return layouts;
    }
}
