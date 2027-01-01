package dev.aika.guil.ui;

import dev.aika.guil.Length;
import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class VariableVirtualListTest {
    private static final UiHost HOST = () -> text -> new Size(5 * text.length(), 10);

    private static TextNode text(ScrollView list, String label) {
        for (UiNode row : list.children()) {
            for (UiNode child : row.children()) {
                if (child instanceof TextNode text && text.text().equals(label)) return text;
            }
        }
        throw new AssertionError("Missing mounted row " + label);
    }

    @Test
    void staticListReadsItemsOnceBeforeMountAndStillMeasuresOnResize() {
        var items = new ArrayList<>(List.of("alpha beta", "tail"));
        var list = Ui.variableVirtualList(items, 12, s -> s, Ui::multilineText).style(s -> s.fill());
        items.clear();
        try (var runtime = new UiRuntime(scope -> list, HOST, 30, 50)) {
            assertEquals(20, text(list, "tail").bounds().top());
            assertEquals(30, list.contentHeight());
            runtime.resize(80, 50);
            runtime.layout();
            assertEquals(10, text(list, "tail").bounds().top());
            assertEquals(20, list.contentHeight());
        }
        assertThrows(IllegalArgumentException.class, () ->
            Ui.variableVirtualList(items, 0, s -> s, Ui::text));
        assertThrows(IllegalArgumentException.class, () ->
            Ui.variableVirtualList(List.of("a", "a"), s -> 10, s -> s, Ui::text));
    }

    @Test
    void measuresWrappedTextAtTheContentWidthAndReflowsOnResize() {
        String message = "alpha beta gamma";
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.variableVirtualList(
            scope.state(List.of(message, "tail")), 45, s -> s, Ui::multilineText, (s, node) -> { })
            .style(s -> s.fillWidth().height(50).padding(0, 5).gapY(3)), HOST, 40, 50)) {
            ScrollView list = (ScrollView) runtime.root();
            assertEquals(30, text(list, message).bounds().height());
            assertEquals(33, text(list, "tail").bounds().top());
            assertEquals(43, list.contentHeight());

            runtime.resize(100, 50);
            runtime.layout();
            assertEquals(10, text(list, message).bounds().height());
            assertEquals(13, text(list, "tail").bounds().top());
            assertEquals(23, list.contentHeight());
        }
    }

    private static int rowHeight(int index) {
        return index % 2 == 0 ? 10 : 20;
    }

    @Test
    void jumpsToDistantRowsWithExactEstimatesWithoutBuildingSkippedRows() {
        AtomicInteger built = new AtomicInteger();
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.variableVirtualList(
            scope.state(IntStream.range(0, 2000).boxed().toList()), VariableVirtualListTest::rowHeight,
            i -> i, i -> {
                built.incrementAndGet();
                return Ui.text(i.toString()).style(s -> s.height(rowHeight(i)));
            }, (i, node) -> { }).style(s -> s.size(80, 30)), HOST, 80, 30)) {
            ScrollView list = (ScrollView) runtime.root();
            assertEquals(30_000, list.contentHeight());
            list.scrollTo(0, 15_000);
            runtime.layout();
            assertEquals(0, text(list, "1000").bounds().top());
            assertEquals(10, text(list, "1001").bounds().top());
            assertEquals(30, text(list, "1001").bounds().bottom());

            list.scrollTo(0, list.maxScrollY());
            runtime.layout();
            assertEquals(30, text(list, "1999").bounds().bottom());
            assertTrue(built.get() < 20, "only rows around the three viewports should be built");
        }
    }

    @Test
    void prependingHistoryKeepsTheFirstVisibleKeyAndItsPartialOffset() {
        AtomicReference<State<List<Integer>>> state = new AtomicReference<>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            state.set(scope.state(IntStream.range(10, 40).boxed().toList()));
            return Ui.variableVirtualList(state.get(), 10, i -> i,
                i -> Ui.multilineText(i < 10 ? "older\n" + i : i.toString()), (i, node) -> { })
                .style(s -> s.size(80, 30));
        }, HOST, 80, 30)) {
            ScrollView list = (ScrollView) runtime.root();
            list.scrollTo(0, 53);
            runtime.layout();
            TextNode anchor = text(list, "15");
            assertEquals(-3, anchor.bounds().top());

            state.get().set(IntStream.range(0, 40).boxed().toList());
            runtime.layout();
            assertSame(anchor, text(list, "15"));
            assertEquals(-3, anchor.bounds().top());
            assertEquals(7, text(list, "16").bounds().top());
        }
    }

    @Test
    void followsAppendsUntilTheUserScrollsUpAndResumesAtTheBottom() {
        AtomicReference<State<List<Integer>>> state = new AtomicReference<>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            state.set(scope.state(IntStream.range(0, 8).boxed().toList()));
            return Ui.variableVirtualList(state.get(), 10, i -> i, i -> Ui.text(i.toString()), (i, node) -> { })
                .stickToBottom(true).style(s -> s.size(80, 30)).scrollStep(20);
        }, HOST, 80, 30)) {
            ScrollView list = (ScrollView) runtime.root();
            assertEquals(30, text(list, "7").bounds().bottom());
            state.get().set(IntStream.range(0, 9).boxed().toList());
            runtime.layout();
            assertEquals(30, text(list, "8").bounds().bottom());

            assertTrue(runtime.mouseScroll(5, 5, 0, 1));
            runtime.layout();
            assertEquals(0, text(list, "4").bounds().top());
            state.get().set(IntStream.range(0, 10).boxed().toList());
            runtime.layout();
            assertEquals(0, text(list, "4").bounds().top());
            assertTrue(list.scrollY() < list.maxScrollY());

            assertTrue(runtime.mouseScroll(5, 5, 0, -2));
            runtime.layout();
            state.get().set(IntStream.range(0, 11).boxed().toList());
            runtime.layout();
            assertEquals(30, text(list, "10").bounds().bottom());
        }
    }

    private record Message(int id, String body) { }

    private static VariableVirtualList<Message, Integer> messages(State<List<Message>> state) {
        return Ui.variableVirtualList(state, 10, Message::id, item -> Ui.multilineText(item.body()),
            (item, node) -> ((TextNode) node).text(item.body()));
    }

    @Test
    void failedUpdatesAreAggregatedWithoutBlockingOtherRetainedRows() {
        AtomicReference<State<List<Message>>> state = new AtomicReference<>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            state.set(scope.state(List.of(new Message(1, "one"), new Message(2, "two"), new Message(3, "old"))));
            return Ui.variableVirtualList(state.get(), 10, Message::id, item -> Ui.text(item.body()), (item, node) -> {
                if (item.id() < 3) throw new IllegalStateException(item.body());
                ((TextNode) node).text(item.body());
            }).style(s -> s.size(80, 40));
        }, HOST, 80, 40)) {
            ScrollView list = (ScrollView) runtime.root();
            TextNode row = text(list, "old");
            var failure = assertThrows(IllegalStateException.class, () -> state.get().set(List.of(
                new Message(1, "bad1"), new Message(2, "bad2"), new Message(3, "new"))));
            assertEquals("bad1", failure.getMessage());
            assertEquals(1, failure.getSuppressed().length);
            assertEquals("bad2", failure.getSuppressed()[0].getMessage());
            runtime.layout();
            assertSame(row, text(list, "new"));
        }
    }

    @Test
    void streamingIntoTheLastKeyRemeasuresTheRetainedRowAndFollowsItsBottom() {
        Message first = new Message(1, "first");
        AtomicReference<State<List<Message>>> state = new AtomicReference<>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            state.set(scope.state(List.of(first, new Message(2, "alpha"))));
            return messages(state.get()).stickToBottom(true).style(s -> s.size(30, 25));
        }, HOST, 30, 25)) {
            ScrollView list = (ScrollView) runtime.root();
            TextNode reply = text(list, "alpha");
            assertEquals(10, reply.bounds().height());
            assertEquals(0, list.maxScrollY());

            for (String body : List.of("alpha beta", "alpha beta gamma")) {
                state.get().set(List.of(first, new Message(2, body)));
                runtime.layout();
                assertSame(reply, text(list, body));
                assertEquals(body.equals("alpha beta") ? 20 : 30, reply.bounds().height());
                assertEquals(25, reply.bounds().bottom());
                assertEquals(list.maxScrollY(), list.scrollY());
            }
        }
    }

    @Test
    void updatesRetainedRowsAndClampsAfterShrinkAndClear() {
        Message anchor = new Message(3, "third");
        AtomicReference<State<List<Message>>> state = new AtomicReference<>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            state.set(scope.state(List.of(new Message(1, "one"), new Message(2, "two"), anchor,
                new Message(4, "four"), new Message(5, "five"))));
            return messages(state.get()).style(s -> s.size(80, 30));
        }, HOST, 80, 30)) {
            ScrollView list = (ScrollView) runtime.root();
            list.scrollTo(0, list.maxScrollY());
            runtime.layout();
            TextNode retained = text(list, "five");
            state.get().set(List.of(new Message(5, "a\nb\nc"), anchor));
            runtime.layout();
            assertEquals(10, list.scrollY());
            assertSame(retained, text(list, "a\nb\nc"));
            assertEquals(30, retained.bounds().height());
            assertEquals(20, text(list, "third").bounds().top());

            state.get().set(List.of());
            runtime.layout();
            assertEquals(0, list.contentHeight());
            assertEquals(0, list.scrollY());
            assertFalse(runtime.isMounted(retained));
        }
    }

    @Test
    void zeroHeightRowsLeaveNoEstimatedSpaceAndExposeTheNextRow() {
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.variableVirtualList(
            scope.state(IntStream.rangeClosed(0, 100).boxed().toList()), 30, i -> i,
            i -> i < 100 ? Ui.column() : Ui.text("last"), (i, node) -> { })
            .style(s -> s.size(80, 20)), HOST, 80, 20)) {
            ScrollView list = (ScrollView) runtime.root();
            assertEquals(0, text(list, "last").bounds().top());
            assertEquals(10, list.contentHeight());
        }
    }

    @Test
    void fractionalGapCannotProduceANegativeSpacerBeforeAZeroHeightTail() {
        // At 2^29, three gaps fall just below 1.5 double ulps. Adding them to 512 first
        // rounds up to the midpoint, making the prefix one ulp larger than the total.
        float gap = 0x1.fffffep-25f;
        var list = Ui.variableVirtualList(List.of(10, 1 << 29, 512, 0), 1, height -> height,
            height -> Ui.column().style(s -> s.height(height))).style(s -> s.fill().gapY(gap));
        try (var runtime = new UiRuntime(scope -> list, HOST, 80, 20)) {
            assertEquals((1 << 29) + 522, list.contentHeight());
            var children = list.children();
            assertEquals(0, children.get(children.size() - 1).bounds().height());
        }
    }

    @Test
    void expandsBackwardsAcrossZeroHeightRowsFromTheBottom() {
        var list = Ui.variableVirtualList(IntStream.rangeClosed(0, 100).boxed().toList(), 30, i -> i,
            i -> i == 0 ? Ui.text("first") : Ui.column()).stickToBottom(true).style(s -> s.fill());
        try (var runtime = new UiRuntime(scope -> list, HOST, 80, 20)) {
            assertEquals(0, text(list, "first").bounds().top());
            assertEquals(10, list.contentHeight());
            assertEquals(0, list.scrollY());
        }
    }

    @Test
    void resolvesPaddingAndPercentageGapsUnderAncestorClipping() {
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.scroll(Ui.variableVirtualList(
            scope.state(List.of(10, 20, 30, 40)), i -> i, i -> i,
            i -> Ui.text(i.toString()).style(s -> s.height(i)), (i, node) -> { })
            .style(s -> s.fillWidth().height(70).padding(5, 0, 7, 0).gapY(Length.percent(10))))
            .style(s -> s.height(20).fillWidth()), HOST, 50, 20)) {
            ScrollView outer = (ScrollView) runtime.root();
            ScrollView list = (ScrollView) outer.children().get(0);
            assertEquals(127, list.contentHeight());
            outer.scrollTo(0, 45);
            runtime.layout();
            assertEquals(0, text(list, "30").bounds().top());
            runtime.resize(100, 20);
            runtime.layout();
            assertEquals(142, list.contentHeight());
            assertEquals(10, text(list, "30").bounds().top() - text(list, "20").bounds().bottom());
        }
    }

    @Test
    void rejectsNonPositiveEstimatesDuplicateKeysAndOverflow() {
        for (var values : List.of(List.of(0), List.of(-1), List.of(5, 5), List.of(Integer.MAX_VALUE, 1))) {
            assertThrows(IllegalArgumentException.class, () -> new UiRuntime(scope -> Ui.variableVirtualList(
                scope.state(values), i -> i, i -> i, i -> Ui.text(i.toString()), (i, node) -> { }), HOST, 80, 30));
        }
        assertThrows(IllegalArgumentException.class, () -> new UiRuntime(scope -> Ui.variableVirtualList(
            scope.state(List.<String>of()), 0, s -> s, Ui::text, (s, node) -> { }), HOST, 80, 30));
    }

    @Test
    void rejectsOverflowWhenMeasuredHeightsReplaceEstimates() {
        assertThrows(IllegalArgumentException.class, () -> new UiRuntime(scope -> Ui.variableVirtualList(
            scope.state(List.of(0, 1, 2, 3)), i -> i == 0 ? 30 : 700_000_000, i -> i,
            i -> Ui.column().style(s -> s.height(i == 0 ? 100_000_000 : 700_000_000)), (i, node) -> { })
            .style(s -> s.size(80, 30)), HOST, 80, 30));
    }
}
