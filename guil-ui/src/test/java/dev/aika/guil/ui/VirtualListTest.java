package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class VirtualListTest {
    @Test
    void mountsASingleRowWhenViewportBecomesVisible() {
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.virtualList(scope.useState(List.of(7)), 10,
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
    void nestedAncestorClipUsesRenderedChildOriginForWindow() {
        UiRuntime runtime = new UiRuntime(scope -> {
            State<List<Integer>> values = scope.useState(IntStream.range(0, 100).boxed().toList());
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
            State<List<Integer>> values = scope.useState(IntStream.range(0, 2_000).boxed().toList());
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
}
