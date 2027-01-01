package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class DropdownTest {
    @Test
    void virtualRowsRequirePositiveHeight() {
        var dropdown = Ui.dropdown("A", "B");
        assertThrows(IllegalArgumentException.class, () -> dropdown.virtualize(0));
        assertThrows(IllegalArgumentException.class, () -> dropdown.virtualize(-1));
        assertThrows(IllegalArgumentException.class, () -> dropdown.overscan(-1));
    }

    @Test
    void changingOverscanWhileOpenKeepsTheSameVisibleOptions() {
        var dropdown = Ui.dropdown(IntStream.range(0, 100).boxed().toList(), Object::toString)
            .virtualize(16).overscan(0).style(s -> s.width(80));
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.column(dropdown),
                () -> text -> new Size(10, 10), 240, 220)) {
            assertTrue(runtime.focus(dropdown.button()));
            assertTrue(runtime.keyDown(UiKey.ENTER, 0));
            UiNode menu = runtime.focused();
            assertEquals(8, menu.children().size());
            UiNode first = menu.children().get(0);
            dropdown.overscan(3);
            runtime.layout();
            assertEquals(11, menu.children().size());
            assertSame(first, menu.children().get(0));
        }
    }

    @Test
    void virtualHighlightUsesPaddedWindowEdgesWithoutOverscan() {
        var dropdown = Ui.dropdown(IntStream.range(0, 10).boxed().toList(), Object::toString)
            .virtualize(16).overscan(0).style(s -> s.width(80));
        dropdown.styleSheet(GcssStyleSheet.parse("dropdown::part(menu) { height: 44px; padding: 4px; gap: 4px; }"));
        try (var runtime = new UiRuntime(scope -> Ui.column(dropdown),
                () -> text -> new Size(10, 10), 240, 220)) {
            assertTrue(runtime.focus(dropdown.button()));
            assertTrue(runtime.keyDown(UiKey.ENTER));
            var menu = (ScrollView) runtime.focused();
            assertEquals(2, menu.children().size());
            assertEquals(menu.bounds().top() + 4, menu.children().get(0).bounds().top());

            assertTrue(runtime.keyDown(UiKey.END));
            runtime.layout();
            assertEquals(3, menu.children().size());
            assertEquals(4, menu.children().get(0).visibleBounds().height());
            assertEquals(menu.bounds().bottom(), menu.children().get(2).bounds().bottom());
            assertTrue(runtime.keyDown(UiKey.ENTER));
            assertEquals(9, dropdown.selected());
        }
    }

    @Test
    void largeVirtualMenuFormatsOnlyVisitedWindowsAndPaintsAbsoluteIndices() {
        var formatted = new HashSet<Integer>();
        var dropdown = Ui.dropdown(IntStream.range(0, 100_000).boxed().toList(), i -> {
            assertTrue(formatted.add(i), () -> "Formatted twice: " + i);
            return "Option " + i;
        }).virtualize(16).selectedIndex(50_000).style(s -> s.width(80));
        assertTrue(formatted.size() <= 2);
        record Row(int index, boolean selected, boolean highlighted) { }
        List<Row> painted = new ArrayList<>();
        RecordingCanvas canvas = new RecordingCanvas();
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.column(dropdown),
                () -> text -> new Size(text.length() * 8, 10), 240, 220)) {
            runtime.theme(UiTheme.builder().painter(Dropdown.OptionPainter.class, (ctx, i, selected, highlighted) ->
                painted.add(new Row(i, selected, highlighted))).build());
            assertTrue(runtime.focus(dropdown.button()));
            assertTrue(runtime.keyDown(UiKey.ENTER, 0));
            UiNode menu = runtime.focused();
            runtime.render(canvas, -1, -1);
            assertEquals(dropdown.button().bounds().width(), menu.bounds().width());
            assertEquals(8 * 16, menu.bounds().height());
            assertTrue(menu.children().size() <= 12);
            assertTrue(formatted.size() <= 24);
            assertEquals(8, painted.size());
            assertTrue(painted.contains(new Row(50_000, true, true)));

            painted.clear();
            assertTrue(runtime.keyDown(UiKey.HOME, 0));
            runtime.render(canvas, -1, -1);
            assertTrue(painted.contains(new Row(0, false, true)));
            dropdown.label(99_999, "Last").selectedIndex(99_999);
            canvas.labels.clear();
            runtime.render(canvas, -1, -1);
            assertEquals("Last", canvas.labels.get(0));

            painted.clear();
            canvas.labels.clear();
            assertTrue(runtime.keyDown(UiKey.END, 0));
            runtime.render(canvas, -1, -1);
            assertTrue(painted.contains(new Row(99_999, true, true)));
            assertEquals(2, canvas.labels.stream().filter("Last"::equals).count());
            assertTrue(menu.children().size() <= 12);
            assertTrue(formatted.size() <= 48);
            assertTrue(runtime.keyDown(UiKey.UP, 0));
            assertTrue(runtime.keyDown(UiKey.ENTER, 0));
            assertEquals(99_998, dropdown.selected());
        }
    }

    @Test
    void virtualRowsKeepTheirOuterHeightAndGapThroughWheelAndPointerSelection() {
        var dropdown = Ui.dropdown(IntStream.range(0, 100).boxed().toList(), Object::toString)
            .virtualize(18).style(s -> s.width(70));
        dropdown.styleSheet(GcssStyleSheet.parse("""
            dropdown::part(menu) { width: 120px; height: 64px; border: 2px solid #123456; gap: 3px; }
            dropdown::part(option) { height: 40px; padding: 2px; border: 1px solid #abcdef; }
            """));
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.column(dropdown),
                () -> text -> new Size(10, 10), 200, 160)) {
            assertTrue(runtime.focus(dropdown.button()));
            assertTrue(runtime.keyDown(UiKey.ENTER, 0));
            UiNode menu = runtime.focused();
            UiRect box = menu.bounds();
            assertEquals(120, box.width());
            assertEquals(64, box.height());
            int x = box.left() + 5;
            int y = box.top() + 2;
            assertEquals(y, menu.children().get(0).bounds().top());
            assertEquals(18, menu.children().get(0).bounds().height());
            assertEquals(y + 21, menu.children().get(1).bounds().top());
            assertTrue(runtime.mouseScroll(x, y, 0, -200));
            runtime.layout();
            click(runtime, x, y + 19);
            assertTrue(dropdown.isOpen());
            click(runtime, x, y + 21);
            assertEquals(98, dropdown.selected());
            assertFalse(dropdown.isOpen());
        }
    }

    private static final class RecordingCanvas implements PaintCanvas {
        final List<String> labels = new ArrayList<>();

        @Override public void drawText(String text, int x, int y, int argb, boolean shadow) { labels.add(text); }
        @Override public void fillRect(int left, int top, int right, int bottom, int argb) { }
        @Override public void pushClip(int left, int top, int right, int bottom) { }
        @Override public void popClip() { }
    }

    @Test
    void customOptionContentLeavesLabelsOnTheTriggerAndClicksOnTheRow() {
        var dropdown = Ui.dropdown(List.of("A", "B"), value -> "Pick " + value).style(s -> s.width(120));
        var left = new AtomicReference<UiNode>();
        var right = new AtomicReference<Button>();
        dropdown.optionContent(value -> {
            var name = Ui.text("Row " + value);
            var action = Ui.button("More").onClick(() -> fail("Nested button handled the click"));
            if (value.equals("B")) {
                left.set(name);
                right.set(action);
            }
            return Ui.row(name, Ui.spacer(), action).style(s -> s.fillWidth());
        });
        var canvas = new RecordingCanvas();
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.column(dropdown),
                () -> text -> new Size(text.length() * 5, 10), 200, 140)) {
            assertTrue(runtime.focus(dropdown.button()));
            assertTrue(runtime.keyDown(UiKey.ENTER, 0));
            UiNode menu = runtime.focused();
            assertThrows(IllegalStateException.class, () -> dropdown.optionContent(value -> Ui.text(value)));
            dropdown.label(1, "Second");
            runtime.render(canvas, -1, -1);
            assertEquals("Pick A", canvas.labels.get(0));
            assertTrue(canvas.labels.contains("Row B"));
            assertFalse(canvas.labels.contains("Second"));
            UiRect target = right.get().visibleBounds();
            assertFalse(target.isEmpty());
            assertTrue(left.get().visibleBounds().right() < target.left());
            assertEquals(menu.contentBounds().right(), target.right());
            assertFalse(runtime.focus(right.get()));
            runtime.keyDown(UiKey.TAB, 0);
            assertSame(menu, runtime.focused());
            int x = target.left() + 1;
            int y = target.top() + 1;
            assertTrue(runtime.mouseDown(x, y, 0));
            assertSame(menu, runtime.focused());
            assertTrue(runtime.mouseUp(x, y, 0));
            assertEquals("B", dropdown.selected());
            assertFalse(dropdown.isOpen());
            canvas.labels.clear();
            runtime.render(canvas, -1, -1);
            assertEquals("Second", canvas.labels.get(0));
        }
    }

    @Test
    void customOptionsSizeMenuToWidestContentWithoutTakingDisabledStyles() {
        var dropdown = Ui.dropdown("A", "B").style(s -> s.width(40))
            .optionContent(value -> Ui.row(
                Ui.text(value).style(s -> s.grow(1).minWidth(0)),
                Ui.text(value.equals("A") ? "Work" : "Personal").addClass("category")
            ).style(s -> s.grow(1).minWidth(0).gap(8)));
        dropdown.styleSheet(GcssStyleSheet.parse(".category:disabled { display: none; }"));
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.column(dropdown),
                () -> text -> new Size(text.length() * 5, 10), 200, 140)) {
            assertTrue(runtime.focus(dropdown.button()));
            assertTrue(runtime.keyDown(UiKey.ENTER, 0));
            UiNode menu = runtime.focused();
            assertEquals(5 + 8 + 40, menu.bounds().width());
            for (UiNode option : menu.children()) {
                UiNode category = option.children().get(0).children().get(1);
                assertEquals(menu.bounds().right(), category.visibleBounds().right());
            }
        }
    }

    @Test
    void virtualOptionContentBuildsOnlyMountedWindowsAndCanChangeBetweenOpens() {
        List<Integer> built = new ArrayList<>();
        var dropdown = Ui.dropdown(IntStream.range(0, 1000).boxed().toList(), Object::toString)
            .virtualize(16).overscan(0).style(s -> s.width(100));
        dropdown.optionContent(i -> {
            built.add(i);
            return Ui.text("Row " + i);
        });
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.column(dropdown),
                () -> text -> new Size(text.length() * 5, 10), 240, 220)) {
            assertTrue(built.isEmpty());
            assertTrue(runtime.focus(dropdown.button()));
            assertTrue(runtime.keyDown(UiKey.ENTER, 0));
            assertEquals(IntStream.range(0, 8).boxed().toList(), built);
            built.clear();
            assertTrue(runtime.keyDown(UiKey.END, 0));
            runtime.layout();
            assertEquals(IntStream.range(992, 1000).boxed().toList(), built);
            assertTrue(runtime.keyDown(UiKey.ENTER, 0));
            assertEquals(999, dropdown.selected());
            assertSame(dropdown.button(), runtime.focused());

            dropdown.optionContent(i -> Ui.text("New " + i));
            assertTrue(runtime.keyDown(UiKey.ENTER, 0));
            var canvas = new RecordingCanvas();
            runtime.render(canvas, -1, -1);
            assertEquals("999", canvas.labels.get(0));
            assertTrue(canvas.labels.contains("New 999"));
        }
    }

    @Test
    void ordinaryDropdownDefersUnselectedLabelsAndCachesByIndexAcrossOpens() {
        List<String> formatted = new ArrayList<>();
        var dropdown = Ui.dropdown(List.of("A", "B", "B"), value -> {
            formatted.add(value);
            return value;
        });
        try (UiRuntime runtime = new UiRuntime(scope -> dropdown, () -> text -> new Size(8, 10), 120, 100)) {
            assertEquals(List.of("A"), formatted);
            assertTrue(runtime.focus(dropdown.button()));
            assertTrue(runtime.keyDown(UiKey.ENTER, 0));
            assertTrue(runtime.keyDown(UiKey.END, 0));
            assertTrue(runtime.keyDown(UiKey.ENTER, 0));
            assertTrue(runtime.keyDown(UiKey.ENTER, 0));
            assertEquals(List.of("A", "B", "B"), formatted);
        }
    }

    @Test
    void menuInsetReservesSpaceAndKeepsBorderClicksOutOfOptions() {
        Dropdown<String> dropdown = Ui.dropdown("First", "Second").style(s -> s.width(40));
        dropdown.theme(UiTheme.builder().metrics(m -> m.dropdownMenuInset(2)).build());
        dropdown.styleSheet(GcssStyleSheet.parse("dropdown::part(option) { padding: 4px 12px; }"));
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
            assertEquals(20, menu.bounds().height());
            runtime.keyDown(UiKey.DOWN, 0);
            state.get().set(nativeText);
            runtime.layout();
            assertSame(slot, dropdown.button().children().get(1));
            assertSame(menu, runtime.focused());
            assertEquals(100, menu.bounds().width());
            assertEquals(30, menu.bounds().height());
            assertEquals(20, menu.children().get(0).bounds().height());
            assertEquals(10, menu.children().get(1).bounds().height());
            assertNotSame(menu.children().get(0).children().get(0), dropdown.button().children().get(0));
            size.set(new Size(130, 26));
            runtime.invalidateTextMetrics();
            runtime.layout();
            assertEquals(130, menu.bounds().width());
            assertEquals(36, menu.bounds().height());
            runtime.keyDown(UiKey.ENTER, 0);
            assertEquals(2, dropdown.selected());
            assertSame(rich, ((TextNode) dropdown.button().children().get(0)).richText());
        }
    }

    @Test
    void scopedPartsStyleTheDetachedMenuAndResizeItWhileOpen() {
        var dropdown = Ui.dropdown("One", "Second").style(s -> s.width(32));
        UiNode root = Ui.column(dropdown).styleSheet(GcssStyleSheet.parse("""
            column { --ink: #aabbcc; }
            dropdown::part(trigger) { padding: 2px; }
            dropdown::part(arrow) { width: 11px; color: #345678; }
            dropdown[open]::part(menu) { border: 2px solid #112233; padding: 1px; gap: 3px; }
            dropdown::part(option) { color: var(--ink); padding: 3px 9px; }
            .large dropdown::part(option) { padding: 5px 12px; }
            """));
        try (UiRuntime runtime = new UiRuntime(scope -> root, () -> text -> new Size(text.length() * 5, 10), 200, 140)) {
            assertEquals(14, dropdown.button().bounds().height());
            assertEquals(11, dropdown.button().indicatorBounds().width());
            assertEquals(0xff345678, dropdown.button().children().get(1).style().textColor());
            assertTrue(runtime.focus(dropdown.button()));
            assertTrue(runtime.keyDown(UiKey.ENTER, 0));
            UiNode menu = runtime.focused();
            assertEquals(54, menu.bounds().width());
            assertEquals(41, menu.bounds().height());
            assertEquals(0xffaabbcc, menu.children().get(0).style().textColor());
            assertEquals(menu.bounds().left() + 3, menu.children().get(0).bounds().left());
            root.addClass("large");
            runtime.layout();
            assertEquals(60, menu.bounds().width());
            assertEquals(49, menu.bounds().height());
            root.styleSheet(GcssStyleSheet.parse("dropdown::part(menu) { width: 30px; height: 44px; }"));
            runtime.layout();
            assertEquals(30, menu.bounds().width());
            assertEquals(44, menu.bounds().height());
            root.styleSheet(null);
            runtime.layout();
            assertEquals(32, menu.bounds().width());
            assertEquals(20, menu.bounds().height());
            assertTrue(dropdown.button().indicatorBounds().isEmpty());
            click(runtime, menu.bounds().left() + 1, menu.bounds().bottom() - 1);
            assertEquals("Second", dropdown.selected());
            assertFalse(dropdown.isOpen());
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
            selected.get().set(null);
            selected.get().set(-1);
            selected.get().set(options.size());
            assertEquals(5, dropdown.selectedIndex());
            assertTrue(runtime.keyDown(UiKey.END, 0));
            assertTrue(runtime.keyDown(UiKey.UP, 0));
            assertEquals(5, dropdown.selectedIndex());
            assertTrue(changes.isEmpty());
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
