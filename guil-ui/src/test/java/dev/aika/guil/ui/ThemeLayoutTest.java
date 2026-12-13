package dev.aika.guil.ui;

import dev.aika.guil.Size;
import dev.aika.guil.ui.animation.Easing;
import dev.aika.guil.ui.animation.Motion;
import dev.aika.guil.ui.animation.Presence;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ThemeLayoutTest {
    private static UiTheme themeWithGap(int gap) {
        return UiTheme.builder().tabGap(gap).build();
    }

    private static UiRuntime mount(UiNode root, UiTheme theme) {
        UiHost host = new UiHost() {
            @Override public TextMeasurer textMeasurer() { return text -> new Size(text.length() * 6f, 10f); }
            @Override public UiTheme theme() { return theme; }
        };
        return new UiRuntime(scope -> root, host, 400, 240);
    }

    private static Tabs tabs(UiNode content) {
        return Ui.tabs(new Tabs.Tab("One", Ui.text("First")), new Tabs.Tab("Two", content));
    }

    private static int gap(Tabs tabs) {
        var headers = tabs.children().get(0).children();
        return headers.get(1).bounds().left() - headers.get(0).bounds().right();
    }

    @Test
    void tabGapDefaultsToTwoAndCopiesNonNegativeValues() {
        assertEquals(2, UiTheme.builder().build().tabGap());
        assertEquals(0, themeWithGap(0).tabGap());
        assertEquals(9, themeWithGap(9).toBuilder().build().tabGap());
        assertThrows(IllegalArgumentException.class, () -> themeWithGap(-1));
    }

    @Test
    void changingAndClearingThemesPreservesSelectedEditor() {
        TextField editor = Ui.textField();
        Tabs tabs = tabs(editor);
        UiNode parent = Ui.column(tabs);
        try (UiRuntime runtime = mount(parent, UiTheme.DEFAULT)) {
            tabs.selectedIndex(1);
            editor.text("draft");
            runtime.layout();
            assertEquals(2, gap(tabs));
            runtime.theme(themeWithGap(8));
            runtime.layout();
            assertEquals(8, gap(tabs));
            parent.theme(themeWithGap(0));
            runtime.layout();
            assertEquals(0, gap(tabs));
            runtime.theme(themeWithGap(12));
            runtime.layout();
            assertEquals(0, gap(tabs));
            parent.theme(null);
            runtime.layout();
            assertEquals(12, gap(tabs));
            runtime.theme(UiTheme.DEFAULT);
            runtime.layout();
            assertEquals(2, gap(tabs));
            assertSame(tabs, parent.children().get(0));
            assertEquals(1, tabs.selectedIndex());
            assertSame(editor, tabs.children().get(1).children().get(1).children().get(0));
            assertEquals("draft", editor.text());
        }
    }

    @Test
    void overlayInheritsAnchorThemeUntilMoved() {
        UiNode anchor = Ui.text("Anchor").theme(themeWithGap(9));
        Tabs tabs = tabs(Ui.text("Second"));
        try (UiRuntime runtime = mount(anchor, themeWithGap(4))) {
            UiOverlay overlay = runtime.showOverlay(tabs, 0, 0);
            runtime.layout();
            assertEquals(4, gap(tabs));
            overlay.anchorTo(anchor);
            runtime.layout();
            assertEquals(9, gap(tabs));
            anchor.theme(themeWithGap(14));
            runtime.layout();
            assertEquals(14, gap(tabs));
            overlay.moveTo(20, 30);
            runtime.layout();
            assertEquals(4, gap(tabs));
        }
    }

    @Test
    void exitingModalRemeasuresWhenItsAnchorLayerCloses() {
        UiNode anchor = Ui.text("Anchor").theme(themeWithGap(9));
        Tabs tabs = tabs(Ui.text("Second"));
        Presence presence = Presence.builder().exit(Motion.tween(Duration.ofSeconds(1), Easing.LINEAR),
            visual -> visual.opacity(0)).build();
        try (UiRuntime runtime = mount(Ui.column(), themeWithGap(4))) {
            UiOverlay owner = runtime.showOverlay(anchor, 0, 0);
            AnimatedOverlay modal = runtime.animatedModal(() -> tabs, 0, 0, presence).anchorTo(anchor);
            modal.setOpen(true);
            runtime.layout();
            assertEquals(9, gap(tabs));
            owner.close();
            runtime.layout();
            assertSame(runtime, tabs.runtime);
            assertEquals(4, gap(tabs));
        }
    }

    @Test
    void firstLayoutUsesCurrentHostThemeOnEveryMount() {
        Tabs tabs = tabs(Ui.text("Second"));
        try (UiRuntime runtime = mount(tabs, themeWithGap(11))) {
            assertEquals(11, gap(tabs));
        }
        try (UiRuntime runtime = mount(tabs, UiTheme.DEFAULT)) {
            assertEquals(2, gap(tabs));
        }
    }
}
