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
    private static UiHost host() {
        return () -> text -> new Size(text.length() * 6f, 10f);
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
            List<UiNode> headers = tabs.children().get(0).children();

            click(runtime, headers.get(2).bounds());
            assertEquals(2, tabs.selectedIndex());
            assertSame(tabs, runtime.focused());

            assertTrue(runtime.keyDown(UiKey.RIGHT, false));
            assertEquals(0, tabs.selectedIndex());
            assertTrue(runtime.keyDown(UiKey.LEFT, false));
            assertEquals(2, tabs.selectedIndex());
            assertTrue(runtime.keyDown(UiKey.HOME, false));
            assertEquals(0, tabs.selectedIndex());
            assertTrue(runtime.keyDown(UiKey.END, false));
            assertEquals(2, tabs.selectedIndex());
        }
    }

    @Test
    void bindingAndOnChangeReportOnlyUserChanges() {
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
        }, host(), 300, 200)) {
            Tabs tabs = ref.get();
            List<UiNode> headers = tabs.children().get(0).children();

            click(runtime, headers.get(1).bounds());
            assertEquals(1, tabs.selectedIndex());
            assertEquals(1, stateRef.get().get().intValue());
            assertEquals(List.of(1), changes);

            stateRef.get().set(0);
            runtime.hitTest(0, 0);
            assertEquals(0, tabs.selectedIndex());
            assertEquals(List.of(1), changes);

            stateRef.get().set(9);
            runtime.hitTest(0, 0);
            assertEquals(0, tabs.selectedIndex());
            assertEquals(List.of(1), changes);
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
            Checkbox box = new Checkbox("Keep").checked(checked);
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

            runtime.keyDown(UiKey.TAB, false);
            assertSame(tabs, runtime.focused());
            runtime.keyDown(UiKey.TAB, false);
            assertSame(tabs, runtime.focused());

            tabs.selectedIndex(1);
            runtime.hitTest(0, 0);
            assertTrue(box.checked());
            assertEquals(Boolean.TRUE, checkedRef.get().get());
        }
    }

    @Test
    void pointerSelectsOnlyWhenReleasedOnThePressedTab() {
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
            List<UiNode> headers = tabs.children().get(0).children();
            UiRect first = headers.get(0).bounds();
            UiRect second = headers.get(1).bounds();

            assertTrue(runtime.mouseDown(first.left() + 2, first.top() + 2, 0));
            assertTrue(runtime.mouseUp(second.left() + 2, second.top() + 2, 0));
            assertEquals(0, tabs.selectedIndex(), "release on another tab must not select it");

            assertTrue(runtime.mouseDown(second.left() + 2, second.top() + 2, 0));
            assertTrue(runtime.mouseUp(280, 180, 0));
            assertEquals(0, tabs.selectedIndex(), "release outside must not select");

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
            UiNode clipped = new UiNode(Node.column(tabs.layout).size(60, 100), List.of(tabs), true);
            clipped.style(style -> style.clip(true));
            return clipped;
        }, host(), 300, 200)) {
            Tabs tabs = ref.get();
            List<UiNode> headers = tabs.children().get(0).children();
            UiRect second = headers.get(1).bounds();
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
        assertThrows(NullPointerException.class, () -> new Tabs.Tab(null, fixed(1, 1)));

        UiNode shared = fixed(10, 10);
        assertThrows(IllegalArgumentException.class,
            () -> new Tabs(new Tabs.Tab("a", shared), new Tabs.Tab("b", shared)));

        Tabs tabs = new Tabs(new Tabs.Tab("a", fixed(10, 10)));
        assertThrows(IndexOutOfBoundsException.class, () -> tabs.selectedIndex(1));
        assertThrows(IndexOutOfBoundsException.class, () -> tabs.selectedIndex(-1));
    }
}
