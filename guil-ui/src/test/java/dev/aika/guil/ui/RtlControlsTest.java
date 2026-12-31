package dev.aika.guil.ui;

import dev.aika.guil.Direction;
import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RtlControlsTest {
    private static final UiHost HOST = () -> text -> new Size(text.length() * 6, 10);
    private static final int ACCENT = 0xff3377cc;

    private static final class Canvas implements PaintCanvas {
        final List<UiRect> accents = new ArrayList<>();
        final List<String> labels = new ArrayList<>();

        @Override public void fillRect(int l, int t, int r, int b, int color) {
            if (color == ACCENT) accents.add(new UiRect(l, t, r, b));
        }
        @Override public void drawText(String text, int x, int y, int color, boolean shadow) { labels.add(text); }
        @Override public void pushClip(int l, int t, int r, int b) { }
        @Override public void popClip() { }
    }

    private static void click(UiRuntime runtime, UiRect bounds) {
        assertFalse(bounds.isEmpty());
        double x = bounds.left() + bounds.width() / 2.0;
        double y = bounds.top() + bounds.height() / 2.0;
        assertTrue(runtime.mouseDown(x, y, 0));
        assertTrue(runtime.mouseUp(x, y, 0));
    }

    @Test
    void rangeControlsPaintFromTheRightAndRespectLocalDirectionOverrides() {
        Slider slider = Ui.slider(0, 100).value(25);
        ProgressBar bar = Ui.progressBar(0, 100).value(25).style(s -> s.padding(0, 4));
        UiNode root = Ui.column(slider, bar).style(s -> s.width(108).direction(Direction.RTL));
        root.theme(UiTheme.builder().accentColor(ACCENT).build());
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 10, 5, 108, 50)) {
            Canvas canvas = new Canvas();
            runtime.render(canvas);
            assertEquals(new UiRect(85, 6, 93, 22), slider.thumbBounds());
            assertEquals(CursorShape.RESIZE_EW, runtime.cursorAt(89, 10));
            assertEquals(List.of(new UiRect(89, 12, 118, 16), new UiRect(89, 23, 114, 31)), canvas.accents);

            slider.style(s -> s.direction(Direction.LTR));
            bar.style(s -> s.direction(Direction.LTR));
            canvas.accents.clear();
            runtime.render(canvas);
            assertEquals(new UiRect(35, 6, 43, 22), slider.thumbBounds());
            assertEquals(List.of(new UiRect(10, 12, 39, 16), new UiRect(14, 23, 39, 31)), canvas.accents);
        }
    }

    @Test
    void sliderPointerAndHorizontalKeysMoveVisuallyWhileOtherKeysKeepTheirMeaning() {
        Slider slider = Ui.slider(0, 100).step(5).style(s -> s.width(108).direction(Direction.RTL));
        try (UiRuntime runtime = new UiRuntime(scope -> slider, HOST, 20, 0, 108, 50)) {
            assertEquals(128, slider.thumbBounds().right());
            assertTrue(runtime.mouseDown(99, 5, 0));
            assertEquals(25, slider.value());
            assertTrue(runtime.mouseDrag(49, 5, 0, -50, 0));
            assertEquals(75, slider.value());
            assertTrue(runtime.mouseUp(49, 5, 0));
            assertTrue(runtime.keyDown(UiKey.LEFT, 0));
            assertEquals(80, slider.value());
            assertTrue(runtime.keyDown(UiKey.RIGHT, 0));
            assertEquals(75, slider.value());
            assertTrue(runtime.keyDown(UiKey.UP, 0));
            assertEquals(80, slider.value());
            assertTrue(runtime.keyDown(UiKey.DOWN, 0));
            assertEquals(75, slider.value());
            assertTrue(runtime.keyDown(UiKey.END, 0));
            assertEquals(20, slider.thumbBounds().left());
            assertTrue(runtime.keyDown(UiKey.HOME, 0));
            assertEquals(128, slider.thumbBounds().right());
        }
    }

    @Test
    void compositeRowsMirrorOnceAndKeepTheirActions() {
        Checkbox box = Ui.checkbox("Check").style(s -> s.gap(4));
        NumberField number = Ui.numberField(0, 10).value(5).style(s -> s.gap(2));
        Button button = Ui.button(Ui.text("A"), Ui.text("B")).onClick(() -> box.checked(false));
        UiNode root = Ui.column(box, number, button).style(s -> s.width(200).direction(Direction.RTL));
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 200, 100)) {
            assertTrue(box.indicatorBounds().left() > box.children().get(1).bounds().right());
            click(runtime, box.indicatorBounds());
            assertTrue(box.checked());
            assertTrue(button.children().get(0).bounds().left() >= button.children().get(1).bounds().right());
            click(runtime, button.children().get(0).bounds());
            assertFalse(box.checked());
            assertTrue(number.incrementButton().bounds().right() < number.decrementButton().bounds().left());
            assertTrue(number.decrementButton().bounds().right() < number.textField().bounds().left());
            click(runtime, number.incrementButton().bounds());
            assertEquals(6, number.value());
            click(runtime, number.decrementButton().bounds());
            assertEquals(5, number.value());
        }
    }

    @Test
    void indicatorsFollowDirectionChangesAndDropdownAlignsItsWiderMenuToTheTrigger() {
        Dropdown<String> dropdown = Ui.dropdown("A", "A much wider item");
        CycleButton<String> cycle = Ui.cycleButton("B", "C");
        dropdown.button().style(s -> s.padding(4, 8));
        UiTheme theme = UiTheme.builder().metrics(m -> m.dropdownArrowWidth(-1).cycleIndicatorWidth(-1)
            .dropdownArrowLayout(IndicatorLayout.END)).build();
        UiNode root = Ui.column(dropdown, cycle).style(s -> s.width(240).padding(0, 70).direction(Direction.RTL)).theme(theme);
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 10, 0, 240, 140)) {
            Canvas canvas = new Canvas();
            runtime.render(canvas);
            assertEquals(List.of("A", "▾ ", "B", "↻ "), canvas.labels);
            assertEquals(dropdown.button().bounds().left() + 8, dropdown.button().indicatorBounds().left());
            assertEquals(cycle.button().children().get(0).bounds().left(), cycle.button().indicatorBounds().right());
            click(runtime, cycle.button().indicatorBounds());
            assertEquals(1, cycle.selectedIndex());
            click(runtime, dropdown.button().indicatorBounds());
            runtime.layout();
            UiNode menu = runtime.focused();
            assertTrue(menu.isRtl());
            assertTrue(menu.bounds().width() > dropdown.button().bounds().width());
            assertEquals(dropdown.button().bounds().right(), menu.bounds().right());
            click(runtime, menu.children().get(1).bounds());
            assertEquals(1, dropdown.selectedIndex());
            root.style(s -> s.direction(Direction.LTR));
            canvas.labels.clear();
            runtime.render(canvas);
            assertEquals(List.of("A much wider item", " ▾", "C", " ↻"), canvas.labels);
            assertEquals(dropdown.button().bounds().right() - 8, dropdown.button().indicatorBounds().right());
        }
    }

    @Test
    void collapsedArrowFollowsInheritedDirectionWhileExpandedArrowPointsDown() {
        Collapsible section = Ui.collapsible("More", Ui.text("Body"));
        UiNode root = Ui.column(section).style(s -> s.direction(Direction.RTL));
        UiNode header = section.children().get(0);
        section.styleSheet(GcssStyleSheet.parse("collapsible::part(indicator) { color: #333; }"));
        TextNode indicator = (TextNode) header.children().get(0).children().get(0);
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 180, 80)) {
            assertEquals("◂", indicator.text());
            assertEquals(header.children().get(1).bounds().right(), indicator.bounds().left());
            click(runtime, indicator.bounds());
            assertEquals("▾", indicator.text());
            click(runtime, header.bounds());
            assertEquals("◂", indicator.text());
            root.style(s -> s.direction(Direction.LTR));
            runtime.layout();
            assertEquals("▸", indicator.text());
            assertEquals(header.children().get(1).bounds().left(), indicator.bounds().right());
        }
    }

    @Test
    void tabOverflowButtonsStayPhysicalAndKeysFollowTheHeaderOrder() {
        Tabs tabs = Ui.tabs(new Tabs.Tab("One", Ui.text("1"), ctx -> { }), new Tabs.Tab("Two", Ui.text("2")),
            new Tabs.Tab("Three", Ui.text("3")), new Tabs.Tab("Four", Ui.text("4")))
            .style(s -> s.direction(Direction.RTL).width(120));
        tabs.theme(UiTheme.builder().metrics(m -> m.tabPadding(6, 10).tabGap(2).tabIconGap(4)).build());
        try (UiRuntime runtime = new UiRuntime(scope -> tabs, HOST, 120, 80)) {
            List<UiNode> headers = tabs.children().get(0).children();
            UiNode first = headers.get(0), last = headers.get(3);
            assertEquals(first.bounds(), first.visibleBounds());
            assertTrue(last.visibleBounds().isEmpty());
            assertTrue(first.children().get(0).bounds().left() > first.children().get(1).bounds().right());
            assertEquals(CursorShape.POINTER, runtime.cursorAt(5, 5));
            assertEquals(CursorShape.DEFAULT, runtime.cursorAt(115, 5));
            int initial = first.bounds().right();
            click(runtime, new UiRect(0, 0, 10, 10));
            runtime.layout();
            assertTrue(first.bounds().right() > initial);
            assertEquals(0, tabs.selectedIndex());
            assertTrue(runtime.keyDown(UiKey.HOME, 0));
            runtime.layout();
            assertEquals(initial, first.bounds().right());
            assertTrue(runtime.keyDown(UiKey.LEFT, 0));
            assertEquals(1, tabs.selectedIndex());
            assertTrue(runtime.keyDown(UiKey.END, 0));
            runtime.layout();
            assertEquals(last.bounds(), last.visibleBounds());
            assertEquals(CursorShape.DEFAULT, runtime.cursorAt(5, 5));
            assertEquals(CursorShape.POINTER, runtime.cursorAt(115, 5));
            assertTrue(runtime.keyDown(UiKey.LEFT, 0));
            assertEquals(0, tabs.selectedIndex());
            assertTrue(runtime.keyDown(UiKey.RIGHT, 0));
            assertEquals(3, tabs.selectedIndex());
        }
    }

    @Test
    void oversizedTabRevealsItsLeadingEdgeWhenDirectionChanges() {
        Tabs tabs = Ui.tabs(new Tabs.Tab("A very wide label", Ui.text("1"))).style(s -> s.width(80));
        try (UiRuntime runtime = new UiRuntime(scope -> tabs, HOST, 80, 50)) {
            UiNode header = tabs.children().get(0).children().get(0);
            assertEquals(header.bounds().left(), header.visibleBounds().left());
            tabs.style(s -> s.direction(Direction.RTL));
            runtime.layout();
            assertTrue(header.bounds().width() > header.visibleBounds().width());
            assertEquals(header.bounds().right(), header.visibleBounds().right());
        }
    }
}
