package dev.aika.guil.ui;

import dev.aika.guil.Node;
import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TabsTest {
    private static final UiTheme PADDED = UiTheme.builder().metrics(m -> m.tabPadding(6, 10).tabGap(2)).build();

    private static UiHost host() {
        return () -> text -> new Size(text.length() * 6f, 10f);
    }

    private static final class FeedbackHost implements UiHost {
        final List<Feedback> events = new ArrayList<>();

        @Override public TextMeasurer textMeasurer() { return host().textMeasurer(); }
        @Override public void onFeedback(Feedback event, UiNode node) { events.add(event); }
    }

    private static UiNode fixed(float width, float height) {
        return new UiNode(Node.leaf().size(width, height), List.of(), false);
    }

    private static void click(UiRuntime runtime, UiRect bounds) {
        double x = bounds.left() + Math.max(1, bounds.width() / 2.0);
        double y = bounds.top() + Math.max(1, bounds.height() / 2.0);
        assertTrue(runtime.mouseDown(x, y, 0));
        assertTrue(runtime.mouseUp(x, y, 0));
    }

    @Test
    void showsOnlySelectedTabAndRetainsOthersInLayout() {
        UiNode first = fixed(30, 20);
        UiNode second = fixed(50, 40);
        AtomicReference<Tabs> ref = new AtomicReference<>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            Tabs tabs = Ui.tabs(new Tabs.Tab("One", first), new Tabs.Tab("Two", second));
            ref.set(tabs);
            return tabs;
        }, host(), 300, 200)) {
            Tabs tabs = ref.get();
            assertEquals(0, tabs.selectedIndex());
            assertEquals(2, tabs.tabCount());
            UiNode firstTab = tabs.header(0);
            assertSame(firstTab, tabs.selectedHeader());
            assertEquals(firstTab.children().get(0).bounds(), firstTab.bounds());
            assertEquals(firstTab.bounds().right(), tabs.header(1).bounds().left());
            assertEquals(firstTab.bounds().bottom(), first.bounds().top());
            assertFalse(first.bounds().isEmpty());
            assertTrue(second.bounds().isEmpty());
            int firstLayoutHeight = tabs.bounds().height();
            int firstContentHeight = first.bounds().height();

            tabs.selectedIndex(1);
            runtime.hitTest(0, 0);

            assertTrue(first.bounds().isEmpty());
            assertFalse(second.bounds().isEmpty());
            assertEquals(firstLayoutHeight - firstContentHeight + second.bounds().height(),
                tabs.bounds().height());
        }
    }

    @Test
    void pagePartFillsTheContentAreaWithoutStretchingHeadersOrCallerNodes() {
        UiNode first = fixed(30, 20);
        UiNode second = fixed(50, 40);
        Tabs tabs = Ui.tabs(new Tabs.Tab("One", first), new Tabs.Tab("Two", second))
            .styleSheet(GcssStyleSheet.parse("""
                tabs { height: 150px; }
                tabs::part(content), tabs::part(page) { flex-grow: 1; }
                """));
        try (UiRuntime runtime = new UiRuntime(scope -> tabs, host(), 300, 200)) {
            int headerHeight = tabs.header(0).bounds().height();
            assertEquals(10, headerHeight);
            assertEquals(150 - headerHeight, first.parent().bounds().height());
            assertEquals(20, first.bounds().height());
            assertTrue(second.parent().bounds().isEmpty());

            tabs.selectedIndex(1);
            runtime.layout();
            assertSame(tabs.header(1), tabs.selectedHeader());
            assertTrue(first.parent().bounds().isEmpty());
            assertEquals(150 - headerHeight, second.parent().bounds().height());
            assertEquals(40, second.bounds().height());
        }
    }

    @Test
    void pointerAndKeyboardChangeSelection() {
        AtomicReference<Tabs> ref = new AtomicReference<>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            Tabs tabs = new Tabs(
                new Tabs.Tab("One", fixed(10, 10)),
                new Tabs.Tab("Two", fixed(10, 10)),
                new Tabs.Tab("Three", fixed(10, 10)));
            ref.set(tabs);
            return tabs;
        }, host(), 300, 200)) {
            Tabs tabs = ref.get();

            UiNode last = tabs.header(2);
            click(runtime, last.bounds());
            assertEquals(2, tabs.selectedIndex());
            assertSame(last, tabs.selectedHeader());
            assertSame(tabs, runtime.focused());

            assertTrue(runtime.keyDown(UiKey.RIGHT, 0));
            assertEquals(0, tabs.selectedIndex());
            assertSame(tabs.header(0), tabs.selectedHeader());
            assertTrue(runtime.keyDown(UiKey.LEFT, 0));
            assertEquals(2, tabs.selectedIndex());
            assertTrue(runtime.keyDown(UiKey.HOME, 0));
            assertEquals(0, tabs.selectedIndex());
            assertTrue(runtime.keyDown(UiKey.END, 0));
            assertEquals(2, tabs.selectedIndex());
        }
    }

    @Test
    void overflowArrowsScrollWithoutSelectingOrCoveringLabels() {
        FeedbackHost host = new FeedbackHost();
        List<Integer> changes = new ArrayList<>();
        Tabs tabs = new Tabs(new Tabs.Tab("Route", fixed(10, 10)), new Tabs.Tab("Config", fixed(10, 10)),
            new Tabs.Tab("Role", fixed(10, 10)), new Tabs.Tab("Status", fixed(10, 10)))
            .style(s -> s.widthPercent(100)).onChange(changes::add);
        tabs.theme(PADDED);
        try (UiRuntime runtime = new UiRuntime(scope -> tabs, host, 130, 100)) {
            UiNode first = tabs.header(0);
            UiNode last = tabs.header(3);
            int inset = first.bounds().left();
            assertTrue(inset > 0);
            assertTrue(last.visibleBounds().isEmpty());
            UiRect left = new UiRect(0, 0, inset, first.bounds().bottom());
            UiRect right = left.translate(130 - inset, 0);
            for (int i = 0; i < tabs.tabCount() && !last.bounds().equals(last.visibleBounds()); i++) {
                int before = last.bounds().right();
                click(runtime, right);
                runtime.layout();
                assertTrue(last.bounds().right() < before);
            }
            assertEquals(right.left(), last.bounds().right());
            assertEquals(last.bounds(), last.visibleBounds());
            assertTrue(first.visibleBounds().isEmpty());
            runtime.mouseDown(right.left() + 2, 5, 0);
            runtime.mouseUp(right.left() + 2, 5, 0);
            runtime.layout();
            assertEquals(right.left(), last.bounds().right());
            click(runtime, left);
            runtime.layout();
            assertTrue(last.bounds().right() > right.left());
            assertEquals(0, tabs.selectedIndex());
            assertTrue(changes.isEmpty());
            assertTrue(host.events.isEmpty());

            click(runtime, tabs.header(2).visibleBounds());
            assertEquals(2, tabs.selectedIndex());
            assertTrue(runtime.keyDown(UiKey.END, 0));
            runtime.layout();
            assertEquals(last.bounds(), last.visibleBounds());
            assertTrue(runtime.keyDown(UiKey.RIGHT, 0));
            runtime.layout();
            assertEquals(first.bounds(), first.visibleBounds());
            assertEquals(List.of(2, 3, 0), changes);
        }
    }

    @Test
    void homeAndEndRevealAnAlreadySelectedTabAfterManualScrolling() {
        FeedbackHost host = new FeedbackHost();
        List<Integer> changes = new ArrayList<>();
        Tabs tabs = new Tabs(new Tabs.Tab("Route", fixed(10, 10)), new Tabs.Tab("Config", fixed(10, 10)),
            new Tabs.Tab("Role", fixed(10, 10))).onChange(changes::add);
        tabs.theme(PADDED);
        try (UiRuntime runtime = new UiRuntime(scope -> tabs, host, 110, 100)) {
            for (int index : List.of(0, 2)) {
                tabs.selectedIndex(index);
                runtime.layout();
                UiNode active = tabs.header(index);
                int x = index == 0 ? 105 : 5;
                click(runtime, new UiRect(x - 2, 0, x + 2, 20));
                runtime.layout();
                assertTrue(active.visibleBounds().width() < active.bounds().width());
                assertTrue(runtime.keyDown(index == 0 ? UiKey.HOME : UiKey.END, 0));
                runtime.layout();
                assertEquals(active.bounds(), active.visibleBounds());
                assertEquals(index, tabs.selectedIndex());
            }
            assertTrue(changes.isEmpty());
            assertTrue(host.events.isEmpty());
        }
    }

    @Test
    void resizingAcrossExactFitRevealsSelectedTabAndRestoresFullWidth() {
        Tabs tabs = new Tabs(new Tabs.Tab("Route", fixed(10, 10)), new Tabs.Tab("Config", fixed(10, 10)),
            new Tabs.Tab("Role", fixed(10, 10))).selectedIndex(2);
        try (UiRuntime runtime = new UiRuntime(scope -> tabs, host(), 300, 100)) {
            UiNode last = tabs.header(2);
            int fit = last.bounds().right();
            runtime.resize(fit - 1, 100);
            runtime.layout();
            assertTrue(last.bounds().right() < fit - 1);
            assertEquals(last.bounds(), last.visibleBounds());
            runtime.resize(fit, 100);
            runtime.layout();
            assertEquals(0, tabs.header(0).bounds().left());
            assertEquals(fit, last.bounds().right());
            click(runtime, tabs.header(0).bounds());
            assertEquals(0, tabs.selectedIndex());
        }
    }

    @Test
    void bindingAndOnChangeReportOnlyUserChanges() {
        FeedbackHost host = new FeedbackHost();
        List<Integer> changes = new ArrayList<>();
        AtomicReference<Tabs> ref = new AtomicReference<>();
        AtomicReference<State<Integer>> stateRef = new AtomicReference<>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            State<Integer> selected = scope.state(0);
            stateRef.set(selected);
            Tabs tabs = new Tabs(new Tabs.Tab("One", fixed(10, 10)), new Tabs.Tab("Two", fixed(10, 10)))
                .selectedIndex(selected)
                .onChange(changes::add);
            ref.set(tabs);
            return tabs;
        }, host, 300, 200)) {
            Tabs tabs = ref.get();

            click(runtime, tabs.header(0).bounds());
            assertTrue(host.events.isEmpty());
            click(runtime, tabs.header(1).bounds());
            assertEquals(1, tabs.selectedIndex());
            assertEquals(1, stateRef.get().get().intValue());
            assertEquals(List.of(1), changes);
            assertEquals(List.of(UiHost.Feedback.TAB_SELECT), host.events);

            stateRef.get().set(0);
            runtime.hitTest(0, 0);
            assertEquals(0, tabs.selectedIndex());
            assertEquals(List.of(1), changes);

            stateRef.get().set(9);
            runtime.hitTest(0, 0);
            assertEquals(0, tabs.selectedIndex());
            assertEquals(List.of(1), changes);
            assertEquals(List.of(UiHost.Feedback.TAB_SELECT), host.events);
            assertTrue(runtime.keyDown(UiKey.RIGHT, 0));
            assertEquals(1, tabs.selectedIndex());
            assertEquals(List.of(UiHost.Feedback.TAB_SELECT, UiHost.Feedback.TAB_SELECT), host.events);
        }
    }

    @Test
    void inactiveTabContentRetainsStateAndIsExcludedFromFocus() {
        AtomicReference<Tabs> ref = new AtomicReference<>();
        AtomicReference<Checkbox> boxRef = new AtomicReference<>();
        AtomicReference<State<Boolean>> checkedRef = new AtomicReference<>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            State<Boolean> checked = scope.state(false);
            checkedRef.set(checked);
            Checkbox box = Ui.checkbox("Keep", checked);
            boxRef.set(box);
            Tabs tabs = new Tabs(new Tabs.Tab("One", TextNode.plain("one", false)), new Tabs.Tab("Two", box));
            ref.set(tabs);
            return tabs;
        }, host(), 300, 200)) {
            Tabs tabs = ref.get();
            Checkbox box = boxRef.get();

            tabs.selectedIndex(1);
            runtime.hitTest(0, 0);
            assertFalse(box.bounds().isEmpty());
            click(runtime, box.bounds());
            assertTrue(box.checked());

            tabs.selectedIndex(0);
            runtime.hitTest(0, 0);
            assertTrue(box.bounds().isEmpty());

            runtime.keyDown(UiKey.TAB, 0);
            assertSame(tabs, runtime.focused());
            runtime.keyDown(UiKey.TAB, 0);
            assertSame(tabs, runtime.focused());

            tabs.selectedIndex(1);
            runtime.hitTest(0, 0);
            assertTrue(box.checked());
            assertEquals(Boolean.TRUE, checkedRef.get().get());
        }
    }

    @Test
    void pointerSelectsOnlyWhenReleasedOnThePressedTab() {
        FeedbackHost host = new FeedbackHost();
        AtomicReference<Tabs> ref = new AtomicReference<>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            Tabs tabs = new Tabs(
                new Tabs.Tab("One", fixed(10, 10)),
                new Tabs.Tab("Two", fixed(10, 10)),
                new Tabs.Tab("Three", fixed(10, 10)));
            ref.set(tabs);
            return tabs;
        }, host, 300, 200)) {
            Tabs tabs = ref.get();
            UiRect first = tabs.header(0).bounds();
            UiRect second = tabs.header(1).bounds();

            assertTrue(runtime.mouseDown(first.left() + 2, first.top() + 2, 0));
            assertTrue(runtime.mouseUp(second.left() + 2, second.top() + 2, 0));
            assertEquals(0, tabs.selectedIndex(), "release on another tab must not select it");

            assertTrue(runtime.mouseDown(second.left() + 2, second.top() + 2, 0));
            assertTrue(runtime.mouseUp(280, 180, 0));
            assertEquals(0, tabs.selectedIndex(), "release outside must not select");
            assertTrue(host.events.isEmpty());

            tabs.disabled(true);
            runtime.mouseDown(second.left() + 2, second.top() + 2, 0);
            runtime.mouseUp(second.left() + 2, second.top() + 2, 0);
            runtime.keyDown(UiKey.RIGHT, 0);
            assertEquals(0, tabs.selectedIndex());
            assertTrue(host.events.isEmpty());
            tabs.disabled(false);

            assertTrue(runtime.mouseDown(second.left() + 2, second.top() + 2, 0));
            assertTrue(runtime.mouseUp(second.left() + 2, second.top() + 2, 0));
            assertEquals(1, tabs.selectedIndex());
        }
    }

    @Test
    void preservesCallerVisibilityOnTabContent() {
        UiNode hidden = fixed(10, 10);
        hidden.visible(false);
        AtomicReference<Tabs> ref = new AtomicReference<>();
        AtomicReference<UiNode> boundRef = new AtomicReference<>();
        AtomicReference<State<Boolean>> visibleRef = new AtomicReference<>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            State<Boolean> visible = scope.state(false);
            visibleRef.set(visible);
            UiNode bound = fixed(10, 10);
            bound.visible(visible);
            boundRef.set(bound);
            Tabs tabs = new Tabs(
                new Tabs.Tab("Hidden", hidden),
                new Tabs.Tab("Bound", bound),
                new Tabs.Tab("Shown", fixed(10, 10)));
            ref.set(tabs);
            return tabs;
        }, host(), 300, 200)) {
            Tabs tabs = ref.get();
            UiNode bound = boundRef.get();

            tabs.selectedIndex(0);
            runtime.hitTest(0, 0);
            assertFalse(hidden.visible());
            assertTrue(hidden.bounds().isEmpty());

            tabs.selectedIndex(1);
            runtime.hitTest(0, 0);
            assertFalse(hidden.visible());
            assertFalse(bound.visible());
            assertFalse(visibleRef.get().get());
            assertTrue(bound.bounds().isEmpty());

            tabs.selectedIndex(2);
            runtime.hitTest(0, 0);
            assertFalse(hidden.visible());
            assertFalse(bound.visible());
            assertFalse(visibleRef.get().get());
        }
    }

    @Test
    void clippedReleaseDoesNotActivatePressedTab() {
        AtomicReference<Tabs> ref = new AtomicReference<>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            Tabs tabs = new Tabs(
                new Tabs.Tab("One", fixed(10, 10)),
                new Tabs.Tab("Two", fixed(10, 10)),
                new Tabs.Tab("Three", fixed(10, 10)));
            ref.set(tabs);
            tabs.theme(PADDED).style(s -> s.minWidth(150));
            UiNode clipped = new UiNode(Node.column(tabs.layout).size(60, 100), List.of(tabs), true);
            clipped.style(style -> style.clip(true));
            return clipped;
        }, host(), 300, 200)) {
            Tabs tabs = ref.get();
            UiRect second = tabs.header(1).bounds();
            assertTrue(second.left() < 60 && second.right() > 60, "header must cross the clip");

            assertTrue(runtime.mouseDown(second.left() + 2, second.top() + 2, 0));
            runtime.mouseUp(second.right() - 2, second.top() + 2, 0);
            assertEquals(0, tabs.selectedIndex(), "release over clipped-out header must not select");
        }
    }

    @Test
    void rejectsInvalidConfiguration() {
        assertThrows(IllegalArgumentException.class, () -> new Tabs());
        assertThrows(NullPointerException.class, () -> new Tabs((Tabs.Tab[]) null));
        assertThrows(NullPointerException.class, () -> new Tabs.Tab((TextContent) null, fixed(1, 1)));

        UiNode shared = fixed(10, 10);
        assertThrows(IllegalArgumentException.class,
            () -> new Tabs(new Tabs.Tab("a", shared), new Tabs.Tab("b", shared)));
        // A rejected page list must leave the caller's node available for reuse.
        Tabs tabs = new Tabs(new Tabs.Tab("a", shared));
        assertThrows(IndexOutOfBoundsException.class, () -> tabs.selectedIndex(1));
        assertThrows(IndexOutOfBoundsException.class, () -> tabs.selectedIndex(-1));
        assertThrows(IndexOutOfBoundsException.class, () -> tabs.header(-1));
        assertThrows(IndexOutOfBoundsException.class, () -> tabs.header(tabs.tabCount()));
    }
}
