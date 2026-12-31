package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TabIconTest {
    private static final UiHost HOST = () -> text -> new Size(8, 10);
    private static final int INK = 0xFF123456;
    private static final UiTheme THEME = UiTheme.builder().metrics(m -> m.tabPadding(6, 10).tabGap(2)
        .tabContentGap(6).tabIconSize(12).tabIconGap(4).tabArrowWidth(16)).build();

    @Test
    void onlyDecoratedHeadersReserveIconSpaceAndFollowLocalThemeChanges() {
        List<PaintContext> icons = new ArrayList<>();
        UiNode page = Ui.text("Page");
        Tabs tabs = Ui.tabs(new Tabs.Tab("A", page), new Tabs.Tab("B", Ui.text("Other"), icons::add));
        try (UiRuntime runtime = new UiRuntime(scope -> tabs, HOST, 180, 90)) {
            runtime.theme(THEME);
            Canvas canvas = new Canvas();
            runtime.render(canvas);
            var headers = tabs.children().get(0).children();
            assertEquals(28, headers.get(0).bounds().width());
            assertEquals(new UiRect(30, 0, 74, 24), headers.get(1).bounds());
            assertEquals(new UiRect(40, 6, 52, 18), icons.get(0).bounds());
            assertEquals(56, canvas.labelX);
            assertEquals(30, page.bounds().top());

            tabs.theme(UiTheme.builder().metrics(m -> m.tabPadding(3, 5).tabGap(7).tabContentGap(9)
                .tabIconSize(16).tabIconGap(2)).build().toBuilder().build());
            icons.clear();
            runtime.render(canvas);
            assertEquals(18, headers.get(0).bounds().width());
            assertEquals(new UiRect(25, 0, 61, 22), headers.get(1).bounds());
            assertEquals(new UiRect(30, 3, 46, 19), icons.get(0).bounds());
            assertEquals(48, canvas.labelX);
            assertEquals(31, page.bounds().top());
        }
    }

    @Test
    void relabelingKeepsTheOriginalIconAndPageAfterTheCallerReusesItsTabArray() {
        List<PaintContext> icons = new ArrayList<>();
        UiNode page = Ui.text("Page");
        Tabs.Tab[] pages = {new Tabs.Tab("One", Ui.text("First")), new Tabs.Tab("Two", page, icons::add)};
        Tabs tabs = Ui.tabs(pages).theme(THEME);
        pages[1] = new Tabs.Tab("Other", Ui.text("Replacement"));
        tabs.label(1, "New").selectedIndex(1);
        try (UiRuntime runtime = new UiRuntime(scope -> tabs, HOST, 180, 90)) {
            runtime.render(new Canvas());
            assertEquals(1, icons.size());
            assertFalse(page.bounds().isEmpty());
            assertEquals(1, tabs.selectedIndex());
            assertEquals("New", ((TextNode) tabs.children().get(0).children().get(1).children().get(1)).text());
        }
    }

    @Test
    void tabPartsOverrideMetricsAndIndicatorMovesWithoutPaintingOtherTabs() {
        List<PaintContext> icons = new ArrayList<>();
        UiNode page = Ui.text("Page");
        Tabs tabs = Ui.tabs(new Tabs.Tab("A", page), new Tabs.Tab("B", Ui.text("Other"), icons::add));
        tabs.theme(THEME).styleSheet(GcssStyleSheet.parse("""
            tabs::part(list) { gap: 5px; }
            tabs::part(tab) { padding: 2px 3px; gap: 1px; }
            tabs::part(icon) { width: 15px; height: 10px; color: #fedcba; }
            tabs::part(content) { padding-top: 7px; }
            tabs::part(indicator) { height: 3px; background-color: #123456; }
            """));
        try (UiRuntime runtime = new UiRuntime(scope -> tabs, HOST, 180, 90)) {
            Canvas canvas = new Canvas();
            runtime.render(canvas);
            assertEquals(21, page.bounds().top());
            assertEquals(new UiRect(22, 2, 37, 12), icons.get(0).bounds());
            assertEquals(0xfffedcba, icons.get(0).textColor());
            assertEquals(List.of(new UiRect(0, 11, 14, 14)), canvas.ink);
            tabs.selectedIndex(1);
            canvas.ink.clear();
            runtime.render(canvas);
            assertEquals(List.of(new UiRect(19, 11, 49, 14)), canvas.ink);
        }
    }

    @Test
    void iconInheritsItsOwnHeaderState() {
        List<PaintContext> icons = new ArrayList<>();
        Tabs tabs = Ui.tabs(new Tabs.Tab("A", Ui.text("First"), icons::add),
            new Tabs.Tab("B", Ui.text("Second"), icons::add));
        try (UiRuntime runtime = new UiRuntime(scope -> tabs, HOST, 140, 80)) {
            runtime.theme(THEME);
            assertTrue(runtime.mouseDown(48, 5, 0));
            runtime.render(new Canvas(), 48, 5);
            assertEquals(2, icons.size());
            assertSame(tabs, icons.get(1).node());
            assertTrue(icons.get(0).focused());
            assertFalse(icons.get(0).hovered());
            assertFalse(icons.get(1).focused());
            assertTrue(icons.get(1).hovered());
            assertTrue(icons.get(1).pressed());
            assertTrue(runtime.mouseUp(48, 5, 0));
            assertEquals(1, tabs.selectedIndex());
            tabs.disabled(true);
            icons.clear();
            runtime.render(new Canvas());
            assertEquals(2, icons.size());
            assertTrue(icons.stream().allMatch(PaintContext::disabled));
        }
    }

    @Test
    void iconOverdrawIsClippedToItsSlotAndTheArrowViewport() {
        List<PaintContext> icons = new ArrayList<>();
        Tabs tabs = Ui.tabs(new Tabs.Tab("A", Ui.text("First")), new Tabs.Tab("B", Ui.text("Second"), ctx -> {
            icons.add(ctx);
            ctx.canvas().fillRect(-100, -100, 300, 300, INK);
        }), new Tabs.Tab("C", Ui.text("Third")));
        try (UiRuntime runtime = new UiRuntime(scope -> tabs, HOST, 76, 80)) {
            runtime.theme(THEME);
            Canvas canvas = new Canvas();
            runtime.render(canvas);
            assertEquals(new UiRect(56, 6, 68, 18), icons.get(0).bounds());
            assertEquals(new UiRect(56, 6, 60, 18), icons.get(0).visibleBounds());
            assertEquals(List.of(icons.get(0).visibleBounds()), canvas.ink);
            runtime.resize(160, 80);
            canvas.ink.clear();
            runtime.render(canvas);
            assertEquals(List.of(new UiRect(40, 6, 52, 18)), canvas.ink);
        }
    }

    private static final class Canvas implements PaintCanvas {
        final List<UiRect> ink = new ArrayList<>();
        final List<UiRect> clips = new ArrayList<>();
        int labelX;

        @Override public void drawText(String text, int x, int y, int argb, boolean shadow) {
            if (text.equals("B")) labelX = x;
        }

        @Override public void fillRect(int left, int top, int right, int bottom, int argb) {
            if (argb != INK) return;
            UiRect rect = new UiRect(left, top, right, bottom);
            for (UiRect clip : clips) rect = rect.intersect(clip);
            ink.add(rect);
        }

        @Override public void pushClip(int left, int top, int right, int bottom) {
            clips.add(new UiRect(left, top, right, bottom));
        }

        @Override public void popClip() { clips.remove(clips.size() - 1); }
    }
}
