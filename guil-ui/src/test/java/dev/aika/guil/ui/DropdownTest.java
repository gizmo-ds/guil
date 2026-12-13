package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class DropdownTest {
    @Test
    void menuInsetReservesSpaceAndKeepsBorderClicksOutOfOptions() {
        Dropdown<String> dropdown = Ui.dropdown("First", "Second").style(s -> s.width(40));
        dropdown.theme(UiTheme.builder().metrics(m -> m.dropdownMenuInset(2)).build());
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.column(dropdown),
                () -> text -> new Size(text.length() * 5, 10), 30, 40, 140, 100)) {
            assertTrue(runtime.focus(dropdown.button()));
            assertTrue(runtime.keyDown(UiKey.ENTER, 0));
            UiNode menu = runtime.focused();
            UiRect box = menu.bounds();
            assertEquals(58, box.width());
            assertEquals(40, box.height());
            assertEquals(new UiRect(box.left() + 2, box.top() + 2, box.right() - 2, box.top() + 20),
                menu.children().get(0).bounds());
            click(runtime, box.left() + 1, box.bottom() - 3);
            assertTrue(dropdown.isOpen());
            assertSame(menu, runtime.focused());
            click(runtime, box.left() + 2, box.bottom() - 3);
            assertEquals("Second", dropdown.selected());
        }
    }

    @Test
    void changingInsetInAConstrainedMenuKeepsTheLastKeyboardTargetVisible() {
        Dropdown<Integer> dropdown = Ui.dropdown(IntStream.range(0, 20).boxed().toList(), Object::toString)
            .style(s -> s.width(150));
        try (UiRuntime runtime = new UiRuntime(scope -> dropdown, () -> text -> new Size(text.length() * 5, 10), 150, 85)) {
            assertTrue(runtime.focus(dropdown.button()));
            assertTrue(runtime.keyDown(UiKey.ENTER, 0));
            assertTrue(runtime.keyDown(UiKey.END, 0));
            runtime.layout();
            UiNode menu = runtime.focused();
            UiRect box = menu.bounds();
            UiNode last = menu.children().get(19);
            assertEquals(box.bottom(), last.visibleBounds().bottom());
            runtime.theme(UiTheme.builder().metrics(m -> m.dropdownMenuInset(3)).build());
            runtime.layout();
            assertEquals(box, menu.bounds());
            assertEquals(box.bottom() - 3, last.bounds().bottom());
            assertEquals(last.bounds(), last.visibleBounds());
            assertSame(menu, runtime.hitTest(box.left() + 4, box.top() + 1));
            assertTrue(runtime.keyDown(UiKey.ENTER, 0));
            assertEquals(19, dropdown.selected());
        }
    }

    @Test
    void nativeOptionChangesResizeTheOpenMenuAndPreserveKeyboardSelection() {
        var size = new AtomicReference<>(new Size(100, 20));
        var state = new AtomicReference<State<TextContent>>();
        HostText nativeText = new HostText() {
            @Override public Size measure(float maxWidth, boolean wrap) { return size.get(); }
            @Override public void paint(PaintContext ctx, UiRect box, boolean wrap, TextHorizontalAlign align) { }
        };
        RichText rich = RichText.of(TextSpan.colored("A", 0xffff0000), TextSpan.of("B"));
        Dropdown<Integer> dropdown = Ui.dropdownContent(List.of(1, 2), i -> rich).style(s -> s.width(80));
        UiNode slot = dropdown.button().children().get(1);
        try (UiRuntime runtime = new UiRuntime(scope -> {
            state.set(scope.state(rich));
            return Ui.column(dropdown.labelContent(0, state.get(), t -> t));
        }, () -> text -> new Size(text.length() * 5, 10), 300, 200)) {
            assertTrue(runtime.focus(dropdown.button()));
            assertTrue(runtime.keyDown(UiKey.ENTER, 0));
            UiNode menu = runtime.focused();
            assertEquals(36, menu.bounds().height());
            runtime.keyDown(UiKey.DOWN, 0);
            state.get().set(nativeText);
            runtime.layout();
            assertSame(slot, dropdown.button().children().get(1));
            assertSame(menu, runtime.focused());
            assertEquals(124, menu.bounds().width());
            assertEquals(56, menu.bounds().height());
            assertNotSame(menu.children().get(0).children().get(0), dropdown.button().children().get(0));
            size.set(new Size(130, 26));
            runtime.invalidateTextMetrics();
            runtime.layout();
            assertEquals(154, menu.bounds().width());
            assertEquals(68, menu.bounds().height());
            runtime.keyDown(UiKey.ENTER, 0);
            assertEquals(2, dropdown.selected());
            assertSame(rich, ((TextNode) dropdown.button().children().get(0)).richText());
        }
    }

    @Test
    void keyboardSelectsOffscreenRowsAndRestoresTriggerFocus() {
        AtomicReference<State<Integer>> selected = new AtomicReference<>();
        List<Integer> changes = new ArrayList<>();
        List<Integer> options = IntStream.range(0, 20).boxed().toList();
        Dropdown<Integer> dropdown = Ui.dropdown(options, value -> "Option " + value).onChange(changes::add);
        try (UiRuntime runtime = new UiRuntime(scope -> {
            selected.set(scope.state(5));
            return dropdown.selectedIndex(selected.get());
        }, () -> text -> new Size(text.length() * 5, 10), 150, 85)) {
            assertTrue(runtime.focus(dropdown.button()));
            assertTrue(runtime.keyDown(UiKey.ENTER, 0));
            assertTrue(dropdown.isOpen());
            assertTrue(runtime.keyDown(UiKey.END, 0));
            assertTrue(runtime.keyDown(UiKey.UP, 0));
            assertTrue(runtime.keyDown(UiKey.SPACE, 0));
            assertEquals(18, selected.get().get());
            assertEquals(List.of(18), changes);
            assertFalse(dropdown.isOpen());
            assertSame(dropdown.button(), runtime.focused());

            assertTrue(runtime.keyDown(UiKey.SPACE, 0));
            assertTrue(runtime.keyDown(UiKey.HOME, 0));
            assertTrue(runtime.keyDown(UiKey.ESCAPE, 0));
            assertEquals(18, dropdown.selected());
            assertFalse(dropdown.isOpen());
            assertSame(dropdown.button(), runtime.focused());
        }
    }

    @Test
    void pointerOpensAboveAndSelectsOrDismissesWithoutClickThrough() {
        Dropdown<String> dropdown = Ui.dropdown("First", "Second");
        List<String> changes = new ArrayList<>();
        dropdown.onChange(changes::add);
        List<Boolean> clicks = new ArrayList<>();
        dropdown.button().onClick(() -> clicks.add(dropdown.isOpen()));
        Button behind = Ui.button("Behind").onClick(() -> changes.add("behind"));
        UiNode body = Ui.column(behind, Ui.spacer(), dropdown).style(s -> s.fill());
        try (UiRuntime runtime = new UiRuntime(scope -> body,
            () -> text -> new Size(text.length() * 5, 10), 30, 40, 140, 100)) {
            UiRect trigger = dropdown.button().bounds();
            click(runtime, trigger.left() + 1, trigger.top() + 1);
            assertTrue(dropdown.isOpen());
            assertEquals(List.of(true), clicks);
            click(runtime, trigger.left() + 1, trigger.top() - 3);
            assertEquals("Second", dropdown.selected());
            assertEquals(List.of("Second"), changes);

            click(runtime, trigger.left() + 1, trigger.top() + 1);
            assertTrue(dropdown.isOpen());
            UiRect previous = behind.bounds();
            click(runtime, previous.left() + 1, previous.top() + 1);
            assertFalse(dropdown.isOpen());
            assertEquals(List.of("Second"), changes);

            click(runtime, trigger.left() + 1, trigger.top() + 1);
            assertTrue(dropdown.isOpen());
            dropdown.disabled(true);
            assertFalse(dropdown.isOpen());
            assertFalse(runtime.focus(dropdown.button()));
        }
    }

    @Test
    void popupFollowsViewportChangesAndClosesWhenAnchorIsHidden() {
        Dropdown<String> dropdown = Ui.dropdown("First", "Second");
        UiNode body = Ui.column(Ui.spacer(), dropdown).style(s -> s.fill());
        try (UiRuntime runtime = new UiRuntime(scope -> body, () -> text -> new Size(text.length(), 10), 120, 80)) {
            assertTrue(runtime.focus(dropdown.button()));
            assertTrue(runtime.keyDown(UiKey.ENTER, 0));
            runtime.resize(100, 120);
            runtime.hitTest(1, 1);
            UiRect trigger = dropdown.button().bounds();
            assertTrue(dropdown.isOpen());
            click(runtime, trigger.left() + 1, trigger.top() - 2);
            assertEquals("Second", dropdown.selected());

            assertTrue(runtime.keyDown(UiKey.ENTER, 0));
            body.visible(false);
            runtime.hitTest(1, 1);
            assertFalse(dropdown.isOpen());
            assertNull(runtime.focused());
        }
    }

    private static void click(UiRuntime runtime, int x, int y) {
        assertTrue(runtime.mouseDown(x, y, 0));
        assertTrue(runtime.mouseUp(x, y, 0));
    }
}
