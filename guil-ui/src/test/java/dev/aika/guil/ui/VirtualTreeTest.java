package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VirtualTreeTest {
    private static final UiHost HOST = () -> text -> new Size(text.length() * 6f, 10f);

    private static Tree tree(Tree.Item... items) {
        return Ui.tree(items).virtualize(24).overscan(0)
            .style("width: 100%; height: 96px; gap: 0px");
    }

    private static void click(UiRuntime runtime, UiRect bounds) {
        assertFalse(bounds.isEmpty());
        int x = bounds.left() + bounds.width() / 2;
        int y = bounds.top() + bounds.height() / 2;
        assertTrue(runtime.mouseDown(x, y, 0));
        assertTrue(runtime.mouseUp(x, y, 0));
    }

    @Test
    void largeExpandedBranchBuildsOnlyWindowAndReusesOverlappingSlots() {
        List<Integer> built = new ArrayList<>();
        var leaves = new Tree.Item[10_000];
        Arrays.setAll(leaves, i -> new Tree.Item("Leaf").prefix(() -> {
            built.add(i);
            return Ui.spacer(8);
        }));
        var tree = tree(new Tree.Item("Root", leaves)).overscan(2);
        try (var runtime = new UiRuntime(scope -> tree, HOST, 240, 96)) {
            assertTrue(built.isEmpty());
            tree.expanded(0, true);
            runtime.layout();
            var scroll = tree.viewport();
            assertEquals(10_001 * 24 - 96, scroll.maxScrollY());
            assertEquals(List.of(0, 1, 2, 3, 4), built.stream().sorted().toList());

            built.clear();
            scroll.scrollTo(0, 5001 * 24);
            runtime.layout();
            assertEquals(List.of(4998, 4999, 5000, 5001, 5002, 5003, 5004, 5005), built.stream().sorted().toList());
            built.clear();
            scroll.scrollTo(0, 5002 * 24);
            runtime.layout();
            assertEquals(List.of(5006), built);
            tree.expanded(0, false);
            runtime.layout();
            assertEquals(0, scroll.scrollY());
            assertEquals(0, scroll.maxScrollY());
        }
    }

    @Test
    void hiddenBranchChangesTakeEffectOnRevealWithoutRenumberingSiblings() {
        var tree = tree(new Tree.Item("Root", new Tree.Item("Branch", new Tree.Item("Leaf"))),
            new Tree.Item("Leaf"));
        List<Integer> painted = new ArrayList<>();
        tree.theme(UiTheme.builder().painter(Tree.RowPainter.class, (c, index, selected) -> painted.add(index)).build());
        try (var runtime = new UiRuntime(scope -> tree, HOST, 240, 96)) {
            tree.expanded(1, true);
            runtime.render(new Canvas());
            assertEquals(List.of(0, 3), painted);
            painted.clear();
            tree.expanded(0, true);
            runtime.render(new Canvas());
            assertEquals(List.of(0, 1, 2, 3), painted);
            painted.clear();
            tree.expanded(0, false);
            runtime.render(new Canvas());
            assertEquals(List.of(0, 3), painted);
            assertTrue(tree.expanded(1));
            painted.clear();
            tree.expanded(1, false).expanded(0, true);
            runtime.render(new Canvas());
            assertEquals(List.of(0, 1, 3), painted);
        }
    }

    @Test
    void focusAndKeyboardUseVisibleAncestorWithoutLosingHiddenSelection() {
        var nested = new Tree.Item("Inner", new Tree.Item("Selected"));
        var tree = tree(new Tree.Item("Before"), new Tree.Item("Outer", nested), new Tree.Item("After"))
            .selectedIndex(3);
        List<Integer> focused = new ArrayList<>();
        List<Boolean> indicators = new ArrayList<>();
        tree.theme(UiTheme.builder().painter(Tree.RowPainter.class, (c, index, selected) -> {
            if (c.focusVisible()) focused.add(index);
        }).painter(Tree.IndicatorPainter.class, (c, expanded) -> {
            if (c.focused()) indicators.add(c.focusVisible());
        }).build());
        try (var runtime = new UiRuntime(scope -> tree, HOST, 240, 96)) {
            assertTrue(runtime.focus(tree, true));
            runtime.render(new Canvas());
            assertEquals(List.of(1), focused);
            assertEquals(List.of(true), indicators);
            assertTrue(runtime.keyDown(UiKey.RIGHT));
            assertTrue(tree.expanded(1));
            assertEquals(3, tree.selectedIndex());
            focused.clear();
            runtime.render(new Canvas());
            assertEquals(List.of(2), focused);
            assertTrue(runtime.keyDown(UiKey.DOWN));
            assertEquals(4, tree.selectedIndex());
            tree.selectedIndex(3).expanded(1, false);
            assertTrue(runtime.keyDown(UiKey.UP));
            assertEquals(0, tree.selectedIndex());
        }
    }

    @Test
    void spaceRevealsOffscreenSelectionAndActivatesTheRemountedCheckbox() {
        var items = new Tree.Item[20];
        Arrays.fill(items, new Tree.Item("Other"));
        List<Checkbox> mounted = new ArrayList<>();
        List<Boolean> changes = new ArrayList<>();
        var checked = new AtomicReference<State<Boolean>>();
        items[0] = new Tree.Item("First").suffix(() -> {
            var pin = Ui.checkbox("Pin", checked.get()).onChange(changes::add);
            mounted.add(pin);
            return pin;
        });
        var tree = tree(items).selectedIndex(0);
        try (var runtime = new UiRuntime(scope -> {
            checked.set(scope.state(false));
            return tree;
        }, HOST, 240, 96)) {
            assertTrue(runtime.focus(tree, true));
            var scroll = tree.viewport();
            scroll.scrollTo(0, scroll.maxScrollY());
            runtime.layout();
            assertTrue(scroll.scrollY() >= 96);

            assertTrue(runtime.keyDown(UiKey.SPACE));
            runtime.layout();
            assertEquals(0, scroll.scrollY());
            assertEquals(2, mounted.size());
            assertFalse(mounted.get(0).checked());
            assertTrue(mounted.get(1).checked());
            assertTrue(checked.get().get());
            assertEquals(List.of(true), changes);
            assertSame(tree, runtime.focused());
        }
    }

    @Test
    void spaceTogglesVisibleAncestorWithoutReplacingHiddenSelection() {
        var parent = Ui.checkbox("Parent");
        var child = Ui.checkbox("Child");
        var branch = new Tree.Item("Branch", new Tree.Item("Leaf").prefix(child)).prefix(parent);
        var tree = tree(new Tree.Item("Before"), branch).expanded(1, true).selectedIndex(2);
        try (var runtime = new UiRuntime(scope -> tree, HOST, 240, 96)) {
            assertTrue(runtime.focus(tree, true));
            tree.expanded(1, false);
            runtime.layout();
            assertTrue(runtime.keyDown(UiKey.SPACE));
            assertTrue(parent.checked());
            assertFalse(child.checked());
            assertFalse(tree.expanded(1));
            assertEquals(2, tree.selectedIndex());
        }
    }

    @Test
    void spaceKeepsAlreadyVisibleLastRowInShortOuterView() {
        var box = Ui.checkbox("Keep");
        var tree = tree(new Tree.Item("A"), new Tree.Item("B"), new Tree.Item("C"),
            new Tree.Item("Last").prefix(box)).selectedIndex(3);
        var outer = Ui.scroll(tree).style(s -> s.size(240, 48));
        try (var runtime = new UiRuntime(scope -> outer, HOST, 240, 48)) {
            outer.scrollTo(0, 48);
            assertTrue(runtime.focus(tree, true));
            assertTrue(runtime.keyDown(UiKey.SPACE));
            assertEquals(48, outer.scrollY());
            assertTrue(box.checked());
        }
    }

    @Test
    void endAndArrowKeysRevealVirtualRowThroughNestedViewsBeforeSpace() {
        for (int overscan : new int[]{0, 1}) {
            var box = Ui.checkbox("Keep");
            var items = new Tree.Item[10];
            Arrays.fill(items, new Tree.Item("Other"));
            items[9] = new Tree.Item("Last").prefix(box);
            var tree = tree(items).overscan(overscan);
            var middle = Ui.scroll(tree).style(s -> s.size(240, 72));
            var outer = Ui.scroll(middle).style(s -> s.size(240, 48));
            try (var runtime = new UiRuntime(scope -> outer, HOST, 240, 48)) {
                assertTrue(runtime.focus(tree, true));
                assertTrue(runtime.keyDown(UiKey.END));
                assertFalse(box.visibleBounds().isEmpty());
                assertTrue(runtime.keyDown(UiKey.SPACE));
                assertTrue(box.checked());
                assertTrue(runtime.keyDown(UiKey.UP));
                assertTrue(runtime.keyDown(UiKey.UP));
                assertEquals(7, tree.selectedIndex());
                assertEquals(0, outer.scrollY());
                assertTrue(runtime.keyDown(UiKey.DOWN));
                assertTrue(runtime.keyDown(UiKey.DOWN));
                assertFalse(box.visibleBounds().isEmpty());
            }
        }
    }

    @Test
    void spaceRevealsVirtualizedTreeInsideOuterScrollViewAndTogglesCheckbox() {
        var box = Ui.checkbox("Keep");
        var tree = tree(new Tree.Item("First"), new Tree.Item("Second").prefix(box)).selectedIndex(1);
        var outer = Ui.scroll(Ui.spacer(80), tree).style(s -> s.size(240, 96));
        try (var runtime = new UiRuntime(scope -> outer, HOST, 240, 96)) {
            assertTrue(runtime.focus(tree, true));
            assertTrue(runtime.keyDown(UiKey.SPACE));
            assertTrue(outer.scrollY() > 0);
            assertTrue(box.checked());
        }
    }

    @Test
    void ancestorClipAndInnerScrollShareHalfOpenRowBoundaries() {
        var items = new Tree.Item[10];
        Arrays.fill(items, new Tree.Item("Leaf"));
        var marker = Ui.checkbox();
        items[2] = new Tree.Item("Third").prefix(marker);
        var tree = tree(items).style("width: 100%; height: 96px; gap: 2.5%");
        var view = tree.viewport().style("padding-top: 4px");
        var outer = Ui.scroll(tree, Ui.spacer(96)).style(s -> s.size(240, 60));
        try (var runtime = new UiRuntime(scope -> outer, HOST, 240, 60)) {
            // 24px rows + 6px gaps. The two scroll offsets expose exactly [60, 120).
            view.scrollTo(0, 34);
            outer.scrollTo(0, 30);
            runtime.layout();
            assertEquals(2, view.children().size());
            assertEquals(0, view.children().get(0).bounds().top());
            assertEquals(30, view.children().get(1).bounds().top());
            assertFalse(marker.visibleBounds().isEmpty());

            outer.scrollBy(0, 1);
            runtime.layout();
            assertEquals(3, view.children().size());
            assertEquals(1, view.children().get(2).visibleBounds().height());

            tree.overscan(2);
            outer.scrollTo(0, 96);
            runtime.layout();
            assertTrue(view.children().isEmpty());
            assertNull(marker.parent);
            outer.scrollTo(0, 30);
            runtime.layout();
            assertEquals(6, view.children().size());
            assertFalse(marker.visibleBounds().isEmpty());
        }
    }

    @Test
    void remountedRowsUseCurrentMetricsHeightAndGap() {
        var items = new Tree.Item[40];
        Arrays.fill(items, new Tree.Item("Leaf"));
        var tree = tree(new Tree.Item("Root", items)).expanded(0, true);
        try (var runtime = new UiRuntime(scope -> tree, HOST, 240, 96)) {
            var view = tree.viewport();
            tree.theme(UiTheme.builder().metrics(m -> m.treeIndent(17)).build()).leafIndent(4)
                .virtualize(30).style("width: 100%; height: 96px; gap: 3px");
            runtime.layout();
            assertEquals(30, view.children().get(0).bounds().height());
            view.scrollTo(0, 33 * 20);
            runtime.layout();
            var row = view.children().get(0);
            assertEquals(21, row.children().get(2).bounds().left());
            assertEquals(30, row.bounds().height());
            assertEquals(33, view.children().get(1).bounds().top() - row.bounds().top());
        }
    }

    @Test
    void keyboardRevealsSelectedPreorderIndexAcrossCollapsedSubtreesAndGaps() {
        var items = new Tree.Item[100];
        Arrays.fill(items, new Tree.Item("Same"));
        items[0] = new Tree.Item("Same", new Tree.Item("Hidden"));
        var tree = tree(items).virtualize(20).style("width: 100%; height: 96px; gap: 6px");
        List<Integer> selectedRows = new ArrayList<>();
        tree.theme(UiTheme.builder().painter(Tree.RowPainter.class, (c, index, selected) -> {
            if (selected) selectedRows.add(index);
        }).build());
        try (var runtime = new UiRuntime(scope -> tree, HOST, 240, 96)) {
            var scroll = tree.viewport();
            assertEquals(100 * 20 + 99 * 6 - 96, scroll.maxScrollY());
            assertTrue(runtime.focus(tree));
            assertTrue(runtime.keyDown(UiKey.END, 0));
            runtime.render(new Canvas());
            assertEquals(100, tree.selectedIndex());
            assertEquals(List.of(100), selectedRows);
            assertEquals(scroll.maxScrollY(), scroll.scrollY());
            assertTrue(runtime.keyDown(UiKey.HOME, 0));
            runtime.layout();
            assertEquals(0, scroll.scrollY());
            for (int i = 0; i < 4; i++) assertTrue(runtime.keyDown(UiKey.DOWN, 0));
            selectedRows.clear();
            runtime.render(new Canvas());
            assertEquals(List.of(5), selectedRows);
            assertTrue(scroll.scrollY() >= 4 * 26 + 20 - 96);
            assertSame(tree, runtime.focused());
        }
    }

    @Test
    void returningRowRestoresSelectionLabelDirectPrefixAndBoundSuffix() {
        var icon = Ui.custom(c -> {}).style(s -> s.size(12, 12));
        List<Checkbox> actions = new ArrayList<>();
        List<Integer> changes = new ArrayList<>();
        List<Integer> selectedRows = new ArrayList<>();
        var ref = new AtomicReference<Tree>();
        try (var runtime = new UiRuntime(scope -> {
            var pinned = scope.state(false);
            var items = new Tree.Item[20];
            Arrays.fill(items, new Tree.Item("Other"));
            items[1] = new Tree.Item("First").prefix(icon).suffix(() -> {
                var action = Ui.checkbox("Pin").checked(pinned);
                actions.add(action);
                return action;
            });
            var tree = tree(items).onChange(changes::add);
            tree.theme(UiTheme.builder().painter(Tree.RowPainter.class, (c, index, selected) -> {
                if (selected) selectedRows.add(index);
            }).build());
            ref.set(tree);
            return tree;
        }, HOST, 240, 96)) {
            var tree = ref.get();
            var scroll = tree.viewport();
            click(runtime, actions.get(0).visibleBounds());
            assertEquals(-1, tree.selectedIndex());
            click(runtime, icon.visibleBounds());
            assertEquals(1, tree.selectedIndex());
            scroll.scrollTo(0, scroll.maxScrollY());
            runtime.layout();
            tree.label(1, "Renamed");
            scroll.scrollTo(0, 0);
            var canvas = new Canvas();
            runtime.render(canvas);
            assertTrue(canvas.text.contains("Renamed"));
            assertEquals(List.of(1), selectedRows);
            assertEquals(List.of(1), changes);
            assertEquals(2, actions.size());
            assertTrue(actions.get(1).checked());
            click(runtime, actions.get(1).visibleBounds());
            assertFalse(actions.get(1).checked());
            tree.selectedIndex(-1);
            click(runtime, icon.visibleBounds());
            assertEquals(1, tree.selectedIndex());
        }
    }

    @Test
    void offscreenParentTrunkCrossesGapsAndStopsAtLastVisibleChild() {
        var leaves = new Tree.Item[40];
        Arrays.fill(leaves, new Tree.Item("Leaf"));
        List<Tree.Line> lines = new ArrayList<>();
        var tree = tree(new Tree.Item("Root", leaves)).expanded(0, true).showLines(true)
            .style("width: 100%; height: 96px; gap: 6px");
        tree.theme(UiTheme.builder().metrics(m -> m.treeIndent(20))
            .painter(Tree.LinePainter.class, (c, line) -> lines.add(line)).build());
        try (var runtime = new UiRuntime(scope -> tree, HOST, 240, 96)) {
            var scroll = tree.viewport();
            scroll.scrollTo(0, scroll.maxScrollY());
            runtime.render(new Canvas());
            int x = scroll.bounds().left() + 10;
            int end = scroll.bounds().bottom() - 12;
            var elbow = lines.stream().filter(line -> !line.vertical() && line.index() == 40)
                .findFirst().orElseThrow().bounds();
            assertTrue(elbow.contains(x + 1, end));
            var trunk = lines.stream().filter(line -> line.vertical() && line.index() == 0)
                .map(Tree.Line::bounds).toList();
            for (int y = scroll.bounds().top(); y <= end; y++) {
                int pixel = y;
                assertTrue(trunk.stream().anyMatch(rect -> rect.contains(x, pixel)), "Missing trunk at y=" + y);
            }
            assertTrue(trunk.stream().noneMatch(rect -> rect.bottom() > elbow.bottom()));
        }
    }

    @Test
    void inspectingChildrenBeforeMountDoesNotBuildSlotsOrChooseRenderingMode() {
        var built = new ArrayList<Integer>();
        var items = new Tree.Item[50];
        Arrays.setAll(items, i -> new Tree.Item("Leaf").prefix(() -> {
            built.add(i);
            return Ui.spacer(8);
        }));
        var tree = Ui.tree(items).style("width: 100%; height: 96px");
        assertTrue(tree.children().isEmpty());
        assertTrue(built.isEmpty());
        assertNull(tree.viewport());
        tree.virtualize(24);
        ScrollView viewport = tree.viewport();
        assertNotNull(viewport);
        assertTrue(built.isEmpty());
        try (var runtime = new UiRuntime(scope -> tree, HOST, 240, 96)) {
            assertSame(viewport, tree.viewport());
            assertEquals(List.of(0, 1, 2, 3, 4), built);
        }
    }

    @Test
    void styledRowsRemainClickableThroughTheLastPixelOfTheLastRow() {
        var items = new Tree.Item[100];
        Arrays.fill(items, new Tree.Item("Leaf"));
        var tree = tree(items).style("width: 100%; height: 96px; gap: 3px");
        tree.styleSheet(GcssStyleSheet.parse("""
            tree::part(row) { margin-top: 8px; height: 40px; padding: 2px; border: 1px solid #abcdef; }
            """));
        try (var runtime = new UiRuntime(scope -> tree, HOST, 240, 96)) {
            var view = tree.viewport();
            view.scrollTo(0, view.maxScrollY());
            runtime.layout();
            var last = view.children().get(view.children().size() - 1).bounds();
            assertEquals(24, last.height());
            assertEquals(view.bounds().bottom(), last.bottom());
            int x = last.left() + 40, y = last.bottom() - 1;
            assertTrue(runtime.mouseDown(x, y, 0));
            assertTrue(runtime.mouseUp(x, y, 0));
            assertEquals(99, tree.selectedIndex());
        }
    }

    @Test
    void rejectsInvalidWindowDimensionsAndModeChangesAfterMount() {
        var tree = Ui.tree(new Tree.Item("Root"));
        assertThrows(IllegalArgumentException.class, () -> tree.virtualize(0));
        assertThrows(IllegalArgumentException.class, () -> tree.virtualize(-1));
        assertThrows(IllegalArgumentException.class, () -> tree.overscan(-1));
        try (var runtime = new UiRuntime(scope -> tree, HOST, 240, 96)) {
            assertThrows(IllegalStateException.class, () -> tree.virtualize(24));
            assertNull(tree.viewport());
        }
    }

    private static final class Canvas implements PaintCanvas {
        final List<String> text = new ArrayList<>();
        @Override public void fillRect(int left, int top, int right, int bottom, int argb) { }
        @Override public void drawText(String text, int x, int y, int argb, boolean shadow) { this.text.add(text); }
        @Override public void pushClip(int left, int top, int right, int bottom) { }
        @Override public void popClip() { }
    }
}
