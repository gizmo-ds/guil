package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RevealTest {
    private static UiRuntime mount(UiNode root) {
        return new UiRuntime(scope -> root, () -> text -> new Size(8, 10), 100, 60);
    }

    private static UiNode block(int width, int height) {
        return Ui.spacer(1).style(s -> s.size(width, height).flexShrink(0));
    }

    @Test
    void revealUsesUpdatedLayoutAndInnerBorderWithoutTakingFocus() {
        UiNode lead = block(40, 10);
        Button target = Ui.button("go").style(s -> s.size(40, 20).flexShrink(0));
        ScrollView view = Ui.scroll(lead, target, block(40, 80)).style(s -> s.size(100, 60).border(3));
        try (UiRuntime runtime = mount(view)) {
            assertTrue(view.scrollIntoView(target));
            assertEquals(0f, view.scrollY());
            lead.style(s -> s.size(40, 90));
            assertTrue(view.scrollIntoView(target));
            assertEquals(56f, view.scrollY());
            assertEquals(57, target.bounds().bottom());
            assertEquals(target.bounds(), target.visibleBounds());
            assertSame(target, runtime.hitTest(15, 45));
            assertTrue(view.scrollIntoView(target));
            assertEquals(56f, view.scrollY());
            assertNull(runtime.focused());
        }
    }

    @Test
    void horizontalRevealAlignsOversizedTargetAtStartAndCanReturnToFirstChild() {
        UiNode first = block(120, 30);
        UiNode wide = block(180, 30);
        ScrollView view = Ui.scrollHorizontal(first, wide).style(s -> s.size(100, 60).border(2));
        try (UiRuntime runtime = mount(view)) {
            for (int i = 0; i < 2; i++) {
                assertTrue(view.scrollIntoView(wide));
                assertEquals(120f, view.scrollX());
                assertEquals(2, wide.bounds().left());
            }
            assertTrue(view.scrollIntoView(first));
            assertEquals(0f, view.scrollX());
            assertEquals(2, first.bounds().left());
        }
    }

    @Test
    void nestedRevealStopsAtReceiverWhileFocusRevealsAllAncestors() {
        Button target = Ui.button("go").style(s -> s.size(40, 20).flexShrink(0));
        ScrollView inner = Ui.scroll(block(40, 80), target).style(s -> s.size(80, 40).flexShrink(0));
        UiNode sibling = block(40, 90);
        ScrollView outer = Ui.scroll(sibling, inner, block(40, 80)).style(s -> s.size(100, 60));
        try (UiRuntime runtime = mount(outer)) {
            assertFalse(inner.scrollIntoView(sibling));
            assertFalse(inner.scrollIntoView(inner));
            assertTrue(inner.scrollIntoView(target));
            assertEquals(60f, inner.scrollY());
            assertEquals(0f, outer.scrollY());
            assertTrue(target.visibleBounds().isEmpty());

            inner.scrollTo(0, 0);
            assertTrue(outer.scrollIntoView(target));
            assertEquals(60f, inner.scrollY());
            assertEquals(70f, outer.scrollY());
            assertEquals(target.bounds(), target.visibleBounds());
            assertNull(runtime.focused());

            inner.scrollTo(0, 0);
            outer.scrollTo(0, 0);
            assertTrue(runtime.focusAndReveal(target));
            assertEquals(60f, inner.scrollY());
            assertEquals(70f, outer.scrollY());
            assertEquals(target.bounds(), target.visibleBounds());
            assertSame(target, runtime.focused());
            assertFalse(runtime.focusVisible());
        }
    }

    @Test
    void focusAndRevealAppliesIndicatorPreferenceOnlyOnSuccess() {
        Button target = Ui.button("go").style(s -> s.size(40, 20).flexShrink(0));
        ScrollView view = Ui.scroll(block(40, 80), target).style(s -> s.size(80, 40));
        try (UiRuntime runtime = mount(view)) {
            assertTrue(target.visibleBounds().isEmpty());
            assertTrue(runtime.focusAndReveal(target, true));
            assertEquals(target.bounds(), target.visibleBounds());
            assertSame(target, runtime.focused());
            assertTrue(runtime.focusVisible());

            assertFalse(runtime.focusAndReveal(Ui.button("unmounted"), false));
            assertSame(target, runtime.focused());
            assertTrue(runtime.focusVisible());

            assertTrue(runtime.focusAndReveal(target, false));
            assertFalse(runtime.focusVisible());
            assertTrue(runtime.focusAndReveal(target, true));
            assertTrue(runtime.focusVisible());
            assertTrue(runtime.focusAndReveal(target));
            assertFalse(runtime.focusVisible());
        }
    }

    @Test
    void partiallyClippedViewUsesTheRemainingViewport() {
        Button target = Ui.button("go").style(s -> s.size(40, 20).flexShrink(0));
        ScrollView view = Ui.scroll(block(40, 50), target, block(40, 80))
            .style(s -> s.size(100, 90));
        try (UiRuntime runtime = mount(view)) {
            assertTrue(runtime.focusAndReveal(target));
            assertEquals(10f, view.scrollY());
            assertEquals(target.bounds(), target.visibleBounds());
            assertEquals(60, target.visibleBounds().bottom());
        }
    }

    @Test
    void localRevealStopsAtAnOffscreenReceiver() {
        Button target = Ui.button("go").style(s -> s.size(40, 20).flexShrink(0));
        ScrollView view = Ui.scroll(block(40, 80), target).style(s -> s.size(80, 40).flexShrink(0));
        try (UiRuntime runtime = mount(Ui.column(block(40, 100), view))) {
            assertTrue(view.scrollIntoView(target));
            assertEquals(60f, view.scrollY());
            assertTrue(target.visibleBounds().isEmpty());
            assertFalse(runtime.focusAndReveal(target));
        }
    }

    @Test
    void virtualRowBuilderCannotReenterGeometryResolution() {
        UiNode target = block(40, 20);
        ScrollView view = Ui.scroll(block(40, 80), target).style(s -> s.size(80, 30));
        int[] calls = {0};
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.column(view,
            Ui.virtualList(scope.state(List.of(1)), 10, i -> i, i -> {
                assertEquals(1, ++calls[0]);
                assertFalse(view.scrollIntoView(target));
                return Ui.text("row");
            }, (i, row) -> {}).style(s -> s.size(80, 20))), () -> text -> new Size(8, 10), 100, 60)) {
            assertEquals(1, calls[0]);
            assertTrue(view.scrollIntoView(target));
        }
    }

    @Test
    void nestedViewRespectsFixedClipsBetweenScrollingAncestors() {
        Button target = Ui.button("go").style(s -> s.size(40, 20).flexShrink(0));
        ScrollView inner = Ui.scroll(block(40, 80), target, block(40, 80))
            .style(s -> s.size(80, 60).flexShrink(0));
        UiNode mask = Ui.column(inner).style(s -> s.size(80, 30).clip().flexShrink(0));
        ScrollView outer = Ui.scroll(block(40, 90), mask).style(s -> s.size(100, 60));
        try (UiRuntime runtime = mount(outer)) {
            assertTrue(runtime.focusAndReveal(target));
            assertEquals(70f, inner.scrollY());
            assertEquals(60f, outer.scrollY());
            assertEquals(target.bounds(), target.visibleBounds());
        }
    }

    @Test
    void transformedContentScrollsInLocalUnits() {
        Button target = Ui.button("go").style(s -> s.size(40, 20).flexShrink(0));
        target.transformOrigin(0, 0).visual(v -> v.translateY(6).scale(1.5));
        ScrollView view = Ui.scroll(block(40, 80), target, block(40, 80)).style(s -> s.size(100, 60));
        view.transformOrigin(0, 0).visual(v -> v.scale(0.5));
        try (UiRuntime runtime = mount(view)) {
            runtime.render(new PaintCanvas() {
                @Override public boolean supportsTransforms() { return true; }
                @Override public void pushTransform(double x, double y, double scale, double alpha) {}
                @Override public void fillRect(int l, int t, int r, int b, int argb) {}
                @Override public void drawText(String text, int x, int y, int argb, boolean shadow) {}
                @Override public void pushClip(int l, int t, int r, int b) {}
                @Override public void popClip() {}
            });
            assertTrue(runtime.focusAndReveal(target));
            assertEquals(56f, view.scrollY());
            assertEquals(new UiRect(0, 15, 30, 30), target.visibleBounds());
        }
    }

    @Test
    void rejectedTargetsPreserveScrollFocusAndSelectedTab() {
        Button current = Ui.button("here");
        UiNode plain = block(30, 20);
        Button disabled = Ui.button("disabled").disabled(true);
        Button hidden = Ui.button("hidden").visible(false);
        Button inactive = Ui.button("inactive");
        Tabs tabs = Ui.tabs(new Tabs.Tab("A", Ui.button("active")), new Tabs.Tab("B", inactive));
        ScrollView view = Ui.scroll(current, block(40, 100), plain, disabled, hidden, tabs)
            .style(s -> s.size(100, 60));
        try (UiRuntime runtime = mount(view)) {
            assertTrue(runtime.focus(current));
            Button detached = Ui.button("detached");
            assertFalse(view.scrollIntoView(detached));
            assertFalse(view.scrollIntoView(inactive));
            for (UiNode node : new UiNode[] {plain, disabled, hidden, inactive, detached}) {
                assertFalse(runtime.focusAndReveal(node));
                assertSame(current, runtime.focused());
                assertEquals(0f, view.scrollY());
            }
            assertEquals(0, tabs.selectedIndex());
            disabled.disabled(false);
            Button dialog = Ui.button("dialog");
            try (UiOverlay modal = runtime.showModal(dialog, 10, 10)) {
                assertTrue(runtime.focus(dialog));
                assertFalse(runtime.focusAndReveal(disabled));
                assertSame(dialog, runtime.focused());
                assertEquals(0f, view.scrollY());
            }
        }
    }
}
