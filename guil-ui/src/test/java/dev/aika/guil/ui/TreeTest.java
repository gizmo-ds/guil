package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TreeTest {
    private static UiHost host() {
        return () -> text -> new Size(text.length() * 6f, 10f);
    }

    private static UiHost host(UiTheme theme) {
        return new UiHost() {
            @Override public TextMeasurer textMeasurer() { return text -> new Size(text.length() * 6f, 10f); }
            @Override public UiTheme theme() { return theme; }
        };
    }

    private static void click(UiRuntime runtime, UiRect bounds) {
        double x = bounds.left() + Math.max(1, bounds.width() / 2.0);
        double y = bounds.top() + Math.max(1, bounds.height() / 2.0);
        assertTrue(runtime.mouseDown(x, y, 0));
        assertTrue(runtime.mouseUp(x, y, 0));
    }

    private static List<String> labels(Tree tree) {
        return tree.children().stream()
            .map(row -> ((TextNode) row.children().get(2)).text())
            .toList();
    }

    @Test
    void keepsDuplicateLabelsDistinctByPreorderIndexAndUsesOneFocusTarget() {
        Tree tree = Ui.tree(new Tree.Item("Same", new Tree.Item("Same")),
            new Tree.Item("Same"));
        tree.expanded(0, true);
        try (UiRuntime runtime = new UiRuntime(scope -> tree, host(), 240, 100)) {
            assertEquals(List.of("Same", "Same", "Same"), labels(tree));
            assertEquals(-1, tree.selectedIndex());

            click(runtime, tree.children().get(1).bounds());
            assertEquals(1, tree.selectedIndex());
            assertSame(tree, runtime.focused());
            click(runtime, tree.children().get(2).bounds());
            assertEquals(2, tree.selectedIndex());
            assertSame(tree, runtime.focused());
        }
    }

    @Test
    void indicatorTogglesOnlyExpansionAndRowsSelectWithoutToggling() {
        Tree tree = Ui.tree(new Tree.Item("Root", new Tree.Item("Child")),
            new Tree.Item("Sibling"));
        try (UiRuntime runtime = new UiRuntime(scope -> tree, host(), 240, 100)) {
            UiNode root = tree.children().get(0);
            UiNode indicator = root.children().get(1);
            assertFalse(tree.expanded(0));

            click(runtime, root.bounds());
            assertEquals(0, tree.selectedIndex());
            assertFalse(tree.expanded(0));

            click(runtime, indicator.bounds());
            runtime.layout();
            assertTrue(tree.expanded(0));
            assertEquals(0, tree.selectedIndex());
            click(runtime, tree.children().get(1).bounds());
            assertEquals(1, tree.selectedIndex());
            assertTrue(tree.expanded(0));
        }
    }

    @Test
    void collapseHidesDescendantsAndRestoreRetainsTheirExpansionState() {
        Tree tree = Ui.tree(new Tree.Item("Root", new Tree.Item("Leaf"),
            new Tree.Item("Branch", new Tree.Item("Grandchild"))), new Tree.Item("Sibling"));
        tree.expanded(0, true).expanded(2, true);
        try (UiRuntime runtime = new UiRuntime(scope -> tree, host(), 240, 120)) {
            assertEquals(List.of("Root", "Leaf", "Branch", "Grandchild", "Sibling"), labels(tree));
            assertFalse(tree.children().get(3).visibleBounds().isEmpty());

            tree.expanded(0, false);
            runtime.layout();
            assertTrue(tree.children().get(1).visibleBounds().isEmpty());
            assertTrue(tree.children().get(2).visibleBounds().isEmpty());
            assertTrue(tree.children().get(3).visibleBounds().isEmpty());
            assertFalse(tree.children().get(4).visibleBounds().isEmpty());

            tree.expanded(0, true);
            runtime.layout();
            assertFalse(tree.children().get(1).visibleBounds().isEmpty());
            assertFalse(tree.children().get(3).visibleBounds().isEmpty());
            assertTrue(tree.expanded(2));
        }
    }

    @Test
    void keyboardNavigatesVisibleRowsAndUsesTreeAsTheFocusTarget() {
        Tree tree = Ui.tree(new Tree.Item("Root", new Tree.Item("Leaf"),
            new Tree.Item("Branch", new Tree.Item("Grandchild"))), new Tree.Item("Sibling"));
        tree.expanded(0, true);
        try (UiRuntime runtime = new UiRuntime(scope -> tree, host(), 240, 120)) {
            assertTrue(runtime.focus(tree));
            assertSame(tree, runtime.focused());

            assertTrue(runtime.keyDown(UiKey.HOME, 0));
            assertEquals(0, tree.selectedIndex());
            assertTrue(runtime.keyDown(UiKey.RIGHT, 0));
            assertEquals(1, tree.selectedIndex());
            assertTrue(runtime.keyDown(UiKey.DOWN, 0));
            assertEquals(2, tree.selectedIndex());
            assertTrue(runtime.keyDown(UiKey.RIGHT, 0));
            assertEquals(2, tree.selectedIndex());
            assertTrue(tree.expanded(2));
            assertTrue(runtime.keyDown(UiKey.RIGHT, 0));
            assertEquals(3, tree.selectedIndex());
            assertTrue(runtime.keyDown(UiKey.LEFT, 0));
            assertEquals(2, tree.selectedIndex());
            assertTrue(tree.expanded(2));
            assertTrue(runtime.keyDown(UiKey.LEFT, 0));
            assertEquals(2, tree.selectedIndex());
            assertFalse(tree.expanded(2));
            assertTrue(runtime.keyDown(UiKey.LEFT, 0));
            assertEquals(0, tree.selectedIndex());
            assertTrue(runtime.keyDown(UiKey.END, 0));
            assertEquals(4, tree.selectedIndex());
            assertTrue(runtime.keyDown(UiKey.HOME, 0));
            assertTrue(runtime.keyDown(UiKey.ENTER, 0));
            assertEquals(0, tree.selectedIndex());
            assertTrue(runtime.keyDown(UiKey.SPACE, 0));
            assertEquals(0, tree.selectedIndex());
            assertSame(tree, runtime.focused());
        }
    }

    @Test
    void spaceActivatesOnlyThePrimaryCheckboxWhileEnterSelectsTheRow() {
        var primary = Ui.checkbox("All").indeterminate(true).checked(true);
        var secondary = Ui.checkbox("Pin");
        var tree = Ui.tree(new Tree.Item("Root", new Tree.Item("Leaf")).prefix(primary).suffix(secondary));
        try (var runtime = new UiRuntime(scope -> tree, host(), 240, 100)) {
            assertTrue(runtime.focus(tree));
            assertTrue(runtime.keyDown(UiKey.SPACE, 0));
            assertFalse(primary.indeterminate());
            assertFalse(primary.checked());
            assertFalse(secondary.checked());
            assertEquals(-1, tree.selectedIndex());
            assertFalse(tree.expanded(0));
            assertSame(tree, runtime.focused());

            assertTrue(runtime.keyDown(UiKey.ENTER, 0));
            assertEquals(0, tree.selectedIndex());
            assertFalse(primary.checked());
            assertTrue(runtime.keyDown(UiKey.TAB, 0));
            assertSame(secondary, runtime.focused());
            assertTrue(runtime.keyDown(UiKey.SPACE, 0));
            assertTrue(secondary.checked());
            assertFalse(primary.checked());
        }
    }

    @Test
    void disabledAndNestedCheckboxesDoNotInterceptRowSelection() {
        var disabled = Ui.checkbox("Pin").disabled(true);
        var nested = Ui.checkbox("Edit");
        var tree = Ui.tree(new Tree.Item("Root").prefix(disabled).suffix(Ui.row(nested)));
        try (var runtime = new UiRuntime(scope -> tree, host(), 240, 100)) {
            assertTrue(runtime.focus(tree));
            assertTrue(runtime.keyDown(UiKey.SPACE, 0));
            assertEquals(0, tree.selectedIndex());
            assertFalse(disabled.checked());
            assertFalse(nested.checked());
            assertTrue(runtime.keyDown(UiKey.TAB, 0));
            assertSame(nested, runtime.focused());
            assertTrue(runtime.keyDown(UiKey.SPACE, 0));
            assertTrue(nested.checked());
        }
    }

    @Test
    void arrowsStartAtTheClickedCheckboxEvenWhenAnotherRowIsSelected() {
        var box = Ui.checkbox();
        var tree = Ui.tree(new Tree.Item("Before"), new Tree.Item("Branch", new Tree.Item("Child")).prefix(box),
            new Tree.Item("After")).selectedIndex(0);
        try (var runtime = new UiRuntime(scope -> tree, host(), 240, 120)) {
            click(runtime, box.bounds());
            assertEquals(0, tree.selectedIndex());
            assertTrue(runtime.keyDown(UiKey.DOWN));
            assertSame(tree, runtime.focused());
            assertTrue(runtime.focusVisible());
            assertEquals(3, tree.selectedIndex());
            click(runtime, box.bounds());
            assertTrue(runtime.keyDown(UiKey.RIGHT));
            assertSame(tree, runtime.focused());
            assertEquals(1, tree.selectedIndex());
            assertTrue(tree.expanded(1));
            assertFalse(box.checked());
        }
    }

    @Test
    void directlyFocusedSuffixUsesTheTreesTabPositionInBothDirections() {
        var before = Ui.button("Before");
        var action = Ui.button("Open");
        var pin = Ui.checkbox("Pin");
        var tree = Ui.tree(new Tree.Item("First").suffix(action), new Tree.Item("Last").suffix(pin));
        try (var runtime = new UiRuntime(scope -> Ui.column(before, tree), host(), 240, 120)) {
            assertTrue(runtime.focus(tree));
            assertTrue(runtime.keyDown(UiKey.END, 0));
            assertTrue(runtime.keyDown(UiKey.SPACE, 0));
            assertTrue(pin.checked());
            click(runtime, pin.bounds());
            assertSame(pin, runtime.focused());
            assertTrue(runtime.keyDown(UiKey.TAB, 0));
            assertSame(action, runtime.focused());
            assertTrue(runtime.keyDown(UiKey.TAB, KeyModifiers.SHIFT));
            assertSame(tree, runtime.focused());
            assertTrue(runtime.focus(pin));
            assertTrue(runtime.keyDown(UiKey.TAB, KeyModifiers.SHIFT));
            assertSame(before, runtime.focused());
            assertEquals(1, tree.selectedIndex());
        }
    }

    @Test
    void disablingTreeInSelectionChangeStopsBranchToggleFromFocusedCheckbox() {
        var box = Ui.checkbox("Branch");
        var tree = Ui.tree(new Tree.Item("Root", new Tree.Item("Child")).prefix(box));
        tree.onChange(index -> tree.disabled(true));
        try (var runtime = new UiRuntime(scope -> tree, host(), 240, 100)) {
            click(runtime, box.bounds());
            assertTrue(runtime.keyDown(UiKey.RIGHT));
            assertTrue(tree.disabled());
            assertEquals(0, tree.selectedIndex());
            assertFalse(tree.expanded(0));
        }
    }

    @Test
    void bindingsRouteUserChangesAndIgnoreExternalUpdatesInCallbacks() {
        AtomicReference<State<Integer>> selectedRef = new AtomicReference<>();
        AtomicReference<State<Boolean>> expandedRef = new AtomicReference<>();
        List<Integer> selectedChanges = new ArrayList<>();
        List<String> expansionChanges = new ArrayList<>();
        AtomicReference<Tree> treeRef = new AtomicReference<>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            State<Integer> selected = scope.state(-1);
            State<Boolean> expanded = scope.state(false);
            selectedRef.set(selected);
            expandedRef.set(expanded);
            Tree tree = Ui.tree(new Tree.Item("Root", new Tree.Item("Child")),
                    new Tree.Item("Sibling"))
                .selectedIndex(selected)
                .expanded(0, expanded)
                .onChange(selectedChanges::add)
                .onExpand((index, open) -> expansionChanges.add(index + ":" + open));
            treeRef.set(tree);
            return tree;
        }, host(), 240, 100)) {
            Tree tree = treeRef.get();
            click(runtime, tree.children().get(2).bounds());
            assertEquals(2, selectedRef.get().get());
            assertEquals(List.of(2), selectedChanges);

            selectedRef.get().set(0);
            assertEquals(0, tree.selectedIndex());
            assertEquals(List.of(2), selectedChanges);

            click(runtime, tree.children().get(0).children().get(1).bounds());
            assertTrue(expandedRef.get().get());
            assertEquals(List.of("0:true"), expansionChanges);
            expandedRef.get().set(false);
            runtime.layout();
            assertFalse(tree.expanded(0));
            assertEquals(List.of("0:true"), expansionChanges);
        }
    }

    @Test
    void disabledTreeCannotFocusOrChangeSelectionOrExpansion() {
        Tree tree = Ui.tree(new Tree.Item("Root", new Tree.Item("Child")),
            new Tree.Item("Sibling")).disabled(true);
        try (UiRuntime runtime = new UiRuntime(scope -> tree, host(), 240, 100)) {
            assertFalse(runtime.focus(tree));
            UiNode root = tree.children().get(0);
            UiRect indicator = root.children().get(1).bounds();
            runtime.mouseDown(root.bounds().left() + 1, root.bounds().top() + 1, 0);
            runtime.mouseUp(root.bounds().left() + 1, root.bounds().top() + 1, 0);
            runtime.mouseDown(indicator.left() + 1, indicator.top() + 1, 0);
            runtime.mouseUp(indicator.left() + 1, indicator.top() + 1, 0);
            assertEquals(-1, tree.selectedIndex());
            assertFalse(tree.expanded(0));
            assertFalse(runtime.keyDown(UiKey.DOWN, 0));
        }
    }

    @Test
    void scopedThemePainterAndIndentMetricApplyAndClearTogether() {
        List<Integer> runtimePainted = new ArrayList<>();
        UiTheme runtimeTheme = UiTheme.builder()
            .metrics(m -> m.treeIndent(19))
            .painter(Tree.RowPainter.class, (context, index, selected) -> runtimePainted.add(index))
            .build();
        List<Integer> scopedPainted = new ArrayList<>();
        List<Boolean> indicators = new ArrayList<>();
        UiTheme scoped = UiTheme.builder()
            .metrics(m -> m.treeIndent(31))
            .painter(Tree.RowPainter.class, (context, index, selected) -> scopedPainted.add(index))
            .painter(Tree.IndicatorPainter.class, (context, expanded) -> indicators.add(expanded))
            .build();
        Tree tree = Ui.tree(new Tree.Item("Root", new Tree.Item("Child")),
            new Tree.Item("Leaf"));
        tree.expanded(0, true).selectedIndex(1).theme(scoped);
        try (UiRuntime runtime = new UiRuntime(scope -> tree, host(runtimeTheme), 240, 100)) {
            runtime.render(new NoopCanvas());
            assertEquals(List.of(0, 1, 2), scopedPainted);
            assertEquals(List.of(true), indicators);
            assertEquals(31, tree.children().get(1).children().get(0).bounds().width());

            tree.theme(null);
            runtime.layout();
            runtime.render(new NoopCanvas());
            assertEquals(List.of(0, 1, 2), runtimePainted);
            assertEquals(19, tree.children().get(1).children().get(0).bounds().width());
        }
    }

    @Test
    void leafIndentMovesOnlyLeafContentAndKeepsZeroWidthConnectors() {
        List<Tree.Line> lines = new ArrayList<>();
        var theme = UiTheme.builder().metrics(m -> m.treeIndent(20))
            .painter(Tree.LinePainter.class, (context, line) -> lines.add(line)).build();
        var prefix = Ui.checkbox();
        var tree = Ui.tree(new Tree.Item("Blocks", new Tree.Item("Stone",
            new Tree.Item("Cobblestone").prefix(prefix)))).expanded(0, true).expanded(1, true).showLines(true);
        try (var runtime = new UiRuntime(scope -> tree, host(theme), 240, 120)) {
            UiRect branch = indicator(tree, 1);
            assertEquals(60, prefix.bounds().left());
            for (int pixels : new int[]{8, 0, -1}) {
                lines.clear();
                tree.leafIndent(pixels);
                runtime.render(new NoopCanvas());
                assertEquals(branch, indicator(tree, 1));
                assertEquals(40 + (pixels == -1 ? 20 : pixels), prefix.bounds().left());
                var arm = lines.stream().filter(line -> !line.vertical() && line.index() == 2)
                    .findFirst().orElseThrow();
                assertEquals(prefix.bounds().left() - 4, arm.bounds().right());
            }
        }
    }

    private static UiRect indicator(Tree tree, int index) {
        return tree.children().get(index).children().get(1).bounds();
    }

    private static void assertTrunk(List<Tree.Line> lines, int parent, int x, int top, int bottom) {
        var segments = lines.stream().filter(line -> line.vertical() && line.index() == parent)
            .map(Tree.Line::bounds).toList();
        for (int y = top; y < bottom; y++) {
            int pixel = y;
            assertTrue(segments.stream().anyMatch(rect -> rect.contains(x, pixel)), "Missing trunk at y=" + y);
        }
    }

    @Test
    void trunksStayUnderParentArrowsAndConnectBranchesAndLeavesAcrossGaps() {
        List<Tree.Line> lines = new ArrayList<>();
        var theme = UiTheme.builder().painter(Tree.LinePainter.class, (context, line) -> lines.add(line)).build();
        var tree = Ui.tree(new Tree.Item("Root",
            new Tree.Item("Branch", new Tree.Item("First"), new Tree.Item("Last")),
            new Tree.Item("Sibling")), new Tree.Item("Other root"))
            .expanded(0, true).expanded(1, true).style("gap: 6px");
        try (var runtime = new UiRuntime(scope -> tree, host(theme), 240, 220)) {
            runtime.render(new NoopCanvas());
            assertTrue(lines.isEmpty());
            tree.showLines(true);
            runtime.render(new NoopCanvas());
            assertEquals(List.of(1, 2, 3, 4), lines.stream().filter(line -> !line.vertical())
                .map(Tree.Line::index).sorted().toList());
            UiRect root = indicator(tree, 0);
            UiRect first = indicator(tree, 2);
            UiRect last = indicator(tree, 3);
            UiRect sibling = indicator(tree, 4);
            assertTrunk(lines, 0, root.left() + root.width() / 2, indicator(tree, 1).top(), sibling.top() + sibling.height() / 2);
            UiRect branch = indicator(tree, 1);
            int x = branch.left() + branch.width() / 2;
            UiRect arm = lines.stream().filter(line -> !line.vertical() && line.index() == 1)
                .findFirst().orElseThrow().bounds();
            assertEquals(root.left() + root.width() / 2 + 1, arm.left());
            assertTrue(arm.right() > branch.left() && arm.right() < x);
            assertEquals(branch.top() + branch.height() / 2, arm.top());
            int y = last.top() + last.height() / 2;
            assertTrunk(lines, 1, x, first.top() + first.height() / 2, y);
            UiRect elbow = lines.stream().filter(line -> !line.vertical() && line.index() == 3)
                .findFirst().orElseThrow().bounds();
            assertTrunk(lines, 1, x, y, y + 1);
            assertTrue(elbow.contains(x + 1, y));
            assertEquals(last.right() - 4, elbow.right());
            assertFalse(lines.stream().anyMatch(line -> line.vertical() && line.index() == 1 && line.bounds().bottom() > elbow.bottom()));

            lines.clear();
            tree.expanded(1, false);
            runtime.layout();
            runtime.render(new NoopCanvas());
            assertTrue(lines.stream().allMatch(line -> line.vertical() ? line.index() == 0 : line.index() == 1 || line.index() == 4));
            UiRect moved = indicator(tree, 4);
            assertTrunk(lines, 0, root.left() + root.width() / 2, indicator(tree, 1).top(), moved.top() + moved.height() / 2);
            lines.clear();
            tree.expanded(0, false);
            runtime.layout();
            runtime.render(new NoopCanvas());
            assertTrue(lines.isEmpty());
        }
    }

    @Test
    void lastExpandedBranchEndsItsParentsTrunkAtTheArrowNotBelowItsChildren() {
        List<Tree.Line> lines = new ArrayList<>();
        var theme = UiTheme.builder().painter(Tree.LinePainter.class, (context, line) -> lines.add(line)).build();
        var tree = Ui.tree(new Tree.Item("Blocks",
            new Tree.Item("Stone", new Tree.Item("Granite")),
            new Tree.Item("Wood", new Tree.Item("Oak"))))
            .expanded(0, true).expanded(1, true).expanded(3, true).showLines(true).style("gap: 6px");
        try (var runtime = new UiRuntime(scope -> tree, host(theme), 240, 180)) {
            runtime.render(new NoopCanvas());
            UiRect wood = indicator(tree, 3);
            UiRect trunk = lines.stream().filter(line -> line.vertical() && line.index() == 0)
                .findFirst().orElseThrow().bounds();
            UiRect arm = lines.stream().filter(line -> !line.vertical() && line.index() == 3)
                .findFirst().orElseThrow().bounds();
            assertEquals(wood.top() + wood.height() / 2, arm.top());
            assertEquals(arm.bottom(), trunk.bottom());
            assertEquals(trunk.right(), arm.left());
            assertTrunk(lines, 3, wood.left() + wood.width() / 2, wood.bottom(), indicator(tree, 4).top() + 1);
        }
    }

    @Test
    void linePartStylesBothAxesAndMirrorsLeafElbowsInRtl() {
        List<Tree.Line> lines = new ArrayList<>();
        var theme = UiTheme.builder().painter(Tree.LinePainter.class, (context, line) -> lines.add(line)).build();
        var tree = Ui.tree(new Tree.Item("Root", new Tree.Item("Leaf")))
            .expanded(0, true).showLines(true).leafIndent(8).style("width: 100%; direction: rtl")
            .styleSheet(GcssStyleSheet.parse("tree::part(line) { background-color: #43efbd; width: 3px; }"));
        try (var runtime = new UiRuntime(scope -> tree, host(theme), 240, 100)) {
            runtime.render(new NoopCanvas());
            UiRect leaf = indicator(tree, 1);
            assertEquals(8, leaf.width());
            UiRect root = indicator(tree, 0);
            int x = root.left() + root.width() / 2;
            int y = leaf.top() + leaf.height() / 2;
            assertTrunk(lines, 0, x, leaf.top(), y);
            for (Tree.Line line : lines) {
                assertEquals(0xff43efbd, line.color());
                assertEquals(3, line.vertical() ? line.bounds().width() : line.bounds().height());
            }
            UiRect elbow = lines.stream().filter(line -> !line.vertical()).findFirst().orElseThrow().bounds();
            assertEquals(leaf.left() + 4, elbow.left());
            assertEquals(x - 1, elbow.right());
            assertTrue(elbow.contains(x - 2, y));
        }
    }

    @Test
    void lineUsesOwnerEffectsAndClearingAnOverrideRestoresDerivedColor() {
        var theme = UiTheme.builder().treeLineColor(0xffabcdef).build().toBuilder()
            .treeLineColor(null).textColor(0x80112233).build();
        var tree = Ui.tree(new Tree.Item("Parent", new Tree.Item("Child")))
            .showLines(true).expanded(0, true).theme(theme)
            .styleSheet(GcssStyleSheet.parse("tree::part(line):hover { opacity: 0; }"));
        var fills = new ArrayList<Integer>();
        var canvas = new NoopCanvas() {
            @Override public void fillRect(int left, int top, int right, int bottom, int argb) { fills.add(argb); }
        };
        try (var runtime = new UiRuntime(scope -> tree, host(), 240, 100)) {
            runtime.render(canvas);
            assertTrue(fills.contains(0x1a112233));
            fills.clear();
            tree.partHandle("line").hovered(true);
            runtime.render(canvas);
            assertFalse(fills.contains(0x1a112233));
            assertTrue(fills.contains(0x80112233));
        }
    }

    @Test
    void pointerFollowsTopmostTransformedRowAndCancelsOnResize() {
        var tree = Ui.tree(new Tree.Item("Behind"), new Tree.Item("In front"));
        try (var runtime = new UiRuntime(scope -> tree, host(), 240, 100)) {
            tree.children().get(1).visual(v -> v.translateY(-24));
            runtime.render(new NoopCanvas() {
                @Override public boolean supportsTransforms() { return true; }
            });
            UiRect first = tree.children().get(0).bounds();
            assertEquals(first, tree.children().get(1).visibleBounds());
            assertTrue(runtime.mouseDown(32, 10, 0));
            runtime.resize(240, 120);
            runtime.mouseUp(32, 10, 0);
            assertEquals(-1, tree.selectedIndex());
            click(runtime, first);
            assertEquals(1, tree.selectedIndex());
        }
    }

    @Test
    void customPrefixAndInteractiveSuffixKeepTheirLayoutAndInput() {
        List<Integer> colors = new ArrayList<>();
        var icon = Ui.custom(c -> colors.add(c.textColor())).style(s -> s.size(12, 12));
        var action = Ui.checkbox("Pin");
        var tree = Ui.tree(new Tree.Item("Root", new Tree.Item("Child").prefix(icon).suffix(action)))
            .expanded(0, true).style(s -> s.fillWidth())
            .styleSheet(GcssStyleSheet.parse("tree::part(prefix) { color: #43efbd; }"));
        try (var runtime = new UiRuntime(scope -> tree, host(), 240, 100)) {
            runtime.render(new NoopCanvas());
            assertEquals(List.of(0xff43efbd), colors);
            assertEquals(48, icon.bounds().left());
            assertEquals(240, action.bounds().right());
            click(runtime, action.bounds());
            assertTrue(action.checked());
            assertEquals(-1, tree.selectedIndex());
            click(runtime, icon.bounds());
            assertEquals(1, tree.selectedIndex());
            tree.label(1, "Long label".repeat(10)).expanded(0, false);
            runtime.layout();
            assertTrue(action.visibleBounds().isEmpty());
            tree.expanded(0, true);
            runtime.layout();
            assertTrue(action.checked());
            assertEquals(240, action.bounds().right());
            tree.disabled(true);
            assertFalse(runtime.focus(action));
            tree.disabled(false);
            assertTrue(runtime.focus(action));
        }
    }

    @Test
    void repeatedItemBuildsIndependentSlotsOnceAndMirrorsInRtl() {
        List<Button> actions = new ArrayList<>();
        var item = new Tree.Item("Repeated").prefix(() -> Ui.spacer(8)).suffix(() -> {
            var action = Ui.button("Open");
            actions.add(action);
            return action;
        });
        var tree = Ui.tree(item, item).style("width: 100%; direction: rtl");
        try (var runtime = new UiRuntime(scope -> tree, host(), 240, 100)) {
            runtime.render(new NoopCanvas());
            runtime.resize(300, 100);
            runtime.render(new NoopCanvas());
            assertEquals(2, actions.size());
            assertEquals(0, actions.get(0).bounds().left());
            assertEquals(0, actions.get(1).bounds().left());
            assertTrue(actions.get(0).bounds().bottom() <= actions.get(1).bounds().top());
        }
    }

    private static class NoopCanvas implements PaintCanvas {
        @Override public void fillRect(int left, int top, int right, int bottom, int argb) { }
        @Override public void drawText(String text, int x, int y, int argb, boolean shadow) { }
        @Override public void pushClip(int left, int top, int right, int bottom) { }
        @Override public void popClip() { }
    }
}
