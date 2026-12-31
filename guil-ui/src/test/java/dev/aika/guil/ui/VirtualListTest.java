package dev.aika.guil.ui;

import dev.aika.guil.Size;
import dev.aika.guil.Length;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class VirtualListTest {
    @Test
    void mountsASingleRowWhenViewportBecomesVisible() {
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.virtualList(scope.state(List.of(7)), 10,
            value -> value, value -> Ui.text(value.toString()), (value, node) -> { })
            .style(style -> style.size(40, 20)), () -> text -> new Size(8, 10), 40, 0)) {
            assertEquals(2, runtime.root().children().size());
            runtime.resize(40, 20);
            runtime.mouseMove(1, 1);

            UiNode row = runtime.root().children().get(1);
            assertEquals("7", ((TextNode) row.children().get(0)).text());
            assertEquals(40, row.bounds().width());
        }
    }

    @Test
    void scopedStylesFollowTheMountedWindowWithoutExpandingIt() {
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.virtualList(
            scope.state(IntStream.range(0, 100).boxed().toList()), 10,
            value -> value, value -> Ui.row().attribute("item", value.toString()).style(s -> s.fill()), (value, node) -> { })
            .style(style -> style.size(40, 20)).styleSheet(GcssStyleSheet.parse("""
                :root > * > row[item] { color: blue; }
                :root > * > row[item="50"] { color: red; }
                """)), () -> text -> new Size(8, 10), 40, 20)) {
            ScrollView view = (ScrollView) runtime.root();
            for (int y : new int[]{0, 500, 980}) {
                view.scrollTo(0, y);
                runtime.layout();
                assertTrue(view.children().size() <= 6);
                var row = runtime.hitTest(1, 1);
                assertEquals(Integer.toString(y / 10), row.attribute("item"));
                assertEquals(y == 500 ? 0xffff0000 : 0xff0000ff, row.style().textColor());
            }
        }
    }

    @Test
    void nestedAncestorClipUsesRenderedChildOriginForWindow() {
        UiRuntime runtime = new UiRuntime(scope -> {
            State<List<Integer>> values = scope.state(IntStream.range(0, 100).boxed().toList());
            ScrollView inner = Ui.virtualList(values, 10, value -> value,
                value -> Ui.text(Integer.toString(value)),
                (value, node) -> ((TextNode) node).text(Integer.toString(value)))
                .style(style -> style.height(40).fillWidth());
            return Ui.scroll(inner).style(style -> style.height(20).fillWidth());
        }, () -> text -> new Size(8, 10), 120, 20);

        ScrollView outer = (ScrollView) runtime.root();
        VirtualList<?, ?> inner = (VirtualList<?, ?>) outer.children().get(0);
        outer.scrollTo(0, 20);
        runtime.mouseMove(1, 1);

        assertEquals(-20, inner.bounds().top());
        assertEquals("1", ((TextNode) inner.children().get(1).children().get(0)).text());
        runtime.close();
    }

    @Test
    void mountsBoundedRowsAndTracksScrollAndResize() {
        AtomicReference<State<List<Integer>>> state = new AtomicReference<>();
        UiRuntime runtime = new UiRuntime(scope -> {
            State<List<Integer>> values = scope.state(IntStream.range(0, 2_000).boxed().toList());
            state.set(values);
            return Ui.virtualList(values, 10, value -> value,
                value -> Ui.text(Integer.toString(value)),
                (value, node) -> ((TextNode) node).text(Integer.toString(value)))
                .style(style -> style.height(40).fillWidth());
        }, () -> text -> new Size(8, 10), 120, 40);

        ScrollView view = (ScrollView) runtime.root();
        assertTrue(view.children().size() <= 8, "only viewport rows and the two spacers should be mounted");
        assertEquals(20_000, view.contentHeight());

        view.scrollTo(0, 500);
        runtime.mouseMove(1, 1); // commits the bounds pass after the controlled scroll update
        assertTrue(view.children().size() <= 8);
        assertEquals("49", ((TextNode) view.children().get(1).children().get(0)).text());

        view.scrollTo(0, 15_000);
        runtime.mouseMove(1, 1);
        assertTrue(view.children().size() <= 8, "distant scrolling must not retain off-window rows as children");
        assertEquals("1499", ((TextNode) view.children().get(1).children().get(0)).text());

        runtime.resize(120, 20);
        runtime.mouseMove(1, 1);
        assertTrue(view.children().size() <= 7);
        assertEquals("1499", ((TextNode) view.children().get(1).children().get(0)).text());

        state.get().set(IntStream.range(0, 100).boxed().toList());
        runtime.mouseMove(1, 1);
        assertTrue(view.children().size() <= 6);
        assertEquals(1_000, view.contentHeight());
        runtime.close();
    }

    @Test
    void preservesPaddingAndVerticalGapInVirtualGeometry() {
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.virtualList(
            scope.state(IntStream.range(0, 100).boxed().toList()), 10,
            value -> value, value -> Ui.text(Integer.toString(value)), (value, node) -> { })
            .style(style -> style.size(40, 25).padding(5, 0, 7, 0).gapY(3)),
            () -> text -> new Size(8, 10), 40, 25)) {
            VirtualList<?, ?> list = (VirtualList<?, ?>) runtime.root();
            UiNode firstRow = list.children().get(1);
            assertEquals(5, firstRow.bounds().top());
            assertEquals(10, firstRow.bounds().height());
            assertEquals(1_309, list.contentHeight());

            list.scrollTo(0, 100);
            runtime.mouseMove(1, 1);
            assertEquals("6", ((TextNode) list.children().get(1).children().get(0)).text());
            assertEquals(-17, list.children().get(1).bounds().top());
        }
    }

    @Test
    void retainsKeysAcrossShrinkUntilTheClampedWindowIsRebuilt() {
        AtomicReference<State<List<Integer>>> state = new AtomicReference<>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            state.set(scope.state(IntStream.range(0, 200).boxed().toList()));
            return Ui.virtualList(state.get(), 10, value -> value,
                value -> Ui.textField().text(value.toString()).style(style -> style.size(40, 10).minSize(0, 0).padding(0)),
                (value, node) -> ((TextField) node).text(value.toString()))
                .style(style -> style.height(20).fillWidth());
        }, () -> text -> new Size(8, 10), 40, 20)) {
            VirtualList<?, ?> list = (VirtualList<?, ?>) runtime.root();
            list.scrollTo(0, 1_010);
            runtime.mouseMove(1, 1);
            UiNode previouslyMounted = list.children().get(3).children().get(0);
            assertEquals("102", ((TextField) previouslyMounted).text());
            assertTrue(runtime.mouseDown(1, 15, 0));
            assertSame(previouslyMounted, runtime.focused());

            List<Integer> shortened = new ArrayList<>(IntStream.range(0, 90).boxed().toList());
            shortened.addAll(List.of(100, 101, 103, 102, 104));
            state.get().set(shortened);
            runtime.mouseMove(1, 1);

            assertTrue(list.children().size() <= 7, "the clamped viewport remains bounded");
            assertEquals(950, list.contentHeight());
            assertSame(previouslyMounted, runtime.focused());
            assertEquals(930, list.scrollY());
        }
    }

    @Test
    void fractionalPercentGapUpdatesSpacersWhenViewportWidthChanges() {
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.virtualList(
            scope.state(IntStream.range(0, 10).boxed().toList()), 10,
            value -> value, value -> Ui.text(Integer.toString(value)), (value, node) -> { })
            .style(style -> style.height(30).fillWidth().padding(5, 0, 7, 0).gapY(Length.percent(12.5f))),
            () -> text -> new Size(8, 10), 35, 30)) {
            VirtualList<?, ?> list = (VirtualList<?, ?>) runtime.root();
            assertEquals(34, list.children().get(3).bounds().top());

            runtime.resize(43, 30);
            runtime.mouseMove(1, 1);

            assertEquals(36, list.children().get(3).bounds().top());
            assertEquals(160, list.contentHeight());
        }
    }

    @Test
    void rejectsTotalExtentThatOverflowsOnceRowGapsAreIncluded() {
        assertThrows(IllegalArgumentException.class, () -> new UiRuntime(scope -> Ui.virtualList(
            scope.state(IntStream.range(0, 80_000).boxed().toList()), 20_000,
            value -> value, value -> Ui.text(Integer.toString(value)), (value, node) -> { })
            .style(style -> style.size(40, 20).gapY(10_000)),
            () -> text -> new Size(8, 10), 40, 20));
    }

    @Test
    void updaterFailureStillCommitsListStateAndUpdatesRemainingRows() {
        record Item(int id, String label) { }
        AtomicReference<State<List<Item>>> state = new AtomicReference<>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            State<List<Item>> items = scope.state(List.of(
                new Item(1, "a1"), new Item(2, "b1"), new Item(3, "c1"), new Item(4, "d1")));
            state.set(items);
            return Ui.virtualList(items, 10, Item::id, item -> Ui.text(item.label()), (item, node) -> {
                if (item.label().startsWith("bad")) throw new IllegalStateException(item.label());
                ((TextNode) node).text(item.label());
            }).style(style -> style.size(80, 50));
        }, () -> text -> new Size(8 * text.length(), 10), 80, 50)) {
            ScrollView list = (ScrollView) runtime.root();
            IllegalStateException failure = assertThrows(IllegalStateException.class, () -> state.get().set(List.of(
                new Item(1, "a2"), new Item(2, "bad1"), new Item(3, "c2"), new Item(4, "bad2"), new Item(5, "e2"))));
            assertEquals("bad1", failure.getMessage());
            assertEquals(1, failure.getSuppressed().length);
            assertEquals("bad2", failure.getSuppressed()[0].getMessage());
            runtime.layout();

            assertEquals(50, list.contentHeight());
            assertEquals("a2", ((TextNode) list.children().get(1).children().get(0)).text());
            assertEquals("b1", ((TextNode) list.children().get(2).children().get(0)).text());
            assertEquals("c2", ((TextNode) list.children().get(3).children().get(0)).text());
            assertEquals("d1", ((TextNode) list.children().get(4).children().get(0)).text());
            assertEquals("e2", ((TextNode) list.children().get(5).children().get(0)).text());

            state.get().set(List.of(
                new Item(1, "a2"), new Item(2, "b2"), new Item(3, "c2"), new Item(4, "d2"), new Item(5, "e2")));
            runtime.layout();

            assertEquals("a2", ((TextNode) list.children().get(1).children().get(0)).text());
            assertEquals("b2", ((TextNode) list.children().get(2).children().get(0)).text());
            assertEquals("c2", ((TextNode) list.children().get(3).children().get(0)).text());
            assertEquals("d2", ((TextNode) list.children().get(4).children().get(0)).text());
            assertEquals("e2", ((TextNode) list.children().get(5).children().get(0)).text());
        }
    }
}
