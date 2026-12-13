package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class PopupTest {
    private static final UiHost HOST = () -> text -> new Size(text.length() * 6, 8);
    private static final Element MENU = scope -> Ui.column().style(style -> style.size(40, 20));

    private static final class TransformCanvas implements PaintCanvas {
        @Override public boolean supportsTransforms() { return true; }
        @Override public void fillRect(int left, int top, int right, int bottom, int argb) { }
        @Override public void drawText(String text, int x, int y, int argb, boolean shadow) { }
        @Override public void pushClip(int left, int top, int right, int bottom) { }
        @Override public void popClip() { }
    }

    @Test
    void transformedLayoutCoordinatesRoundTripAndPlacePopupInHostSpace() {
        UiNode child = Ui.column().style(style -> style.size(50, 30));
        child.visual(v -> v.translateX(4).translateY(3));
        UiNode root = Ui.column(child).style(style -> style.size(100, 80));
        root.transformOrigin(0, 0).visual(v -> v.scale(2));
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 100, 50, 300, 200)) {
            runtime.render(new TransformCanvas());
            assertEquals(129, child.hostX(110.5));
            assertEquals(67, child.hostY(55.5));
            assertEquals(110.5, child.localX(129));
            assertEquals(55.5, child.localY(67));
            UiOverlay popup = child.showPopup(child.hostX(110.5), child.hostY(55.5), MENU);
            runtime.layout();
            assertEquals(new UiRect(129, 67, 169, 87), popup.root().bounds());
        }
    }

    @Test
    void clampsOnlyPopupsAndRepositionsAfterResize() {
        UiNode root = Ui.column();
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 100, 50, 300, 200)) {
            UiOverlay popup = root.showPopup(399, 249, MENU);
            runtime.layout();
            assertEquals(new UiRect(360, 230, 400, 250), popup.root().bounds());
            runtime.setViewport(100, 50, 200, 100);
            runtime.layout();
            assertEquals(new UiRect(260, 130, 300, 150), popup.root().bounds());
            popup.close();
            UiOverlay left = root.showPopup(80, 30, MENU);
            UiOverlay modal = runtime.showModal(Ui.column().style(s -> s.size(40, 20)), -10, -5);
            runtime.layout();
            assertEquals(new UiRect(100, 50, 140, 70), left.root().bounds());
            assertEquals(new UiRect(90, 45, 130, 65), modal.root().bounds());
        }
    }

    @Test
    void dismissalConsumesClickRestoresFocusAndDisposesOnce() {
        AtomicInteger clicks = new AtomicInteger();
        AtomicInteger disposed = new AtomicInteger();
        Button source = Ui.button("source").onClick(clicks::incrementAndGet).style(s -> s.size(100, 40));
        Element content = scope -> {
            scope.onDispose(disposed::incrementAndGet);
            return MENU.mount(scope);
        };
        try (UiRuntime runtime = new UiRuntime(scope -> source, HOST, 300, 200)) {
            assertTrue(runtime.focus(source));
            UiOverlay popup = source.showPopup(150, 100, content);
            assertTrue(runtime.capturesKeyboard());
            assertTrue(runtime.mouseDown(10, 10, 1));
            assertFalse(popup.isClosed());
            assertTrue(runtime.mouseDown(10, 10, 0));
            runtime.mouseUp(10, 10, 0);
            assertTrue(popup.isClosed());
            popup.close();
            assertEquals(0, clicks.get());
            assertEquals(1, disposed.get());
            assertSame(source, runtime.focused());
            source.showPopup(150, 100, content);
            assertTrue(runtime.keyDown(UiKey.ESCAPE, 0));
            assertEquals(2, disposed.get());
            assertSame(source, runtime.focused());
            assertFalse(runtime.capturesKeyboard());
        }
    }

    @Test
    void failedMountReleasesScopeAndModalAndPreservesCause() {
        Button source = Ui.button("source");
        assertThrows(IllegalStateException.class, () -> source.showPopup(0, 0, MENU));
        AtomicInteger disposed = new AtomicInteger();
        RuntimeException failure = new RuntimeException("mount failed");
        try (UiRuntime runtime = new UiRuntime(scope -> source, HOST, 300, 200)) {
            assertTrue(runtime.focus(source));
            assertSame(failure, assertThrows(RuntimeException.class, () -> source.showPopup(0, 0, scope -> {
                scope.onDispose(disposed::incrementAndGet);
                throw failure;
            })));
            assertEquals(1, disposed.get());
            assertFalse(runtime.capturesKeyboard());
            assertSame(source, runtime.focused());
        }
    }
}
