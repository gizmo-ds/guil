package dev.aika.guil.ui;

import dev.aika.guil.Direction;
import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DirectionTest {
    private static final class Host implements UiHost {
        Direction direction = Direction.RTL;
        public Direction defaultDirection() { return direction; }
        public TextMeasurer textMeasurer() { return t -> Size.ZERO; }
    }

    @Test
    void hostDirectionChangesReflowMountedTreesWithoutEditingStyles() {
        Host host = new Host();
        TextField field = Ui.textField().text("abc").style(s -> s.size(50, 20));
        UiNode root = Ui.row(field).style(s -> s.size(120, 80));
        UiNode item = Ui.row().style(s -> s.size(10, 10));
        UiNode menu = Ui.row(item).style(s -> s.size(30, 10));
        try (UiRuntime runtime = new UiRuntime(scope -> root, host, 120, 80)) {
            assertTrue(runtime.focus(field));
            assertTrue(runtime.keyDown(UiKey.RIGHT, KeyModifiers.SHIFT));
            int cursor = field.cursor();
            runtime.showOverlay(menu, 0, 0).anchorTo(field);
            runtime.layout();
            assertEquals(120, field.bounds().right());
            assertEquals(120, item.bounds().right());
            assertEquals(Direction.INHERIT, root.style().layoutStyle().direction());
            host.direction = Direction.LTR;
            assertTrue(item.isRtl());
            runtime.invalidateDirection();
            runtime.layout();
            assertFalse(item.isRtl());
            assertEquals(0, field.bounds().left());
            assertEquals(0, item.bounds().left());
            assertSame(field, runtime.focused());
            assertEquals("abc", field.text());
            assertEquals(cursor, field.cursor());
            assertTrue(runtime.charTyped('X'));
            assertEquals("Xbc", field.text());
        }
        assertEquals(Direction.INHERIT, root.layout.style().direction());
    }

    @Test
    void explicitRootOverridesHostUntilInheritanceIsRestored() {
        Host host = new Host();
        UiNode root = Ui.row().style(s -> s.direction(Direction.LTR));
        try (UiRuntime runtime = new UiRuntime(scope -> root, host, 100, 80)) {
            assertFalse(root.isRtl());
            root.style(s -> s.direction(Direction.RTL));
            host.direction = Direction.LTR;
            runtime.invalidateDirection();
            runtime.layout();
            assertTrue(root.isRtl());
            root.style(s -> s.direction(Direction.INHERIT));
            runtime.layout();
            assertFalse(root.isRtl());
            host.direction = Direction.INHERIT;
            assertThrows(IllegalArgumentException.class, runtime::invalidateDirection);
            assertFalse(root.isRtl());
        }
    }

    @Test
    void inheritedDirectionTracksStyleAndReparenting() {
        UiNode child = Ui.row();
        UiNode parent = Ui.column(child).style(s -> s.direction(Direction.RTL));
        assertTrue(child.isRtl());
        child.style(s -> s.direction(Direction.LTR));
        assertFalse(child.isRtl());
        child.style(s -> s.direction(Direction.INHERIT));
        assertTrue(child.isRtl());
        parent.remove(child);
        assertEquals(Direction.LTR, child.direction());
    }

    @Test
    void rtlOverlayMarginCannotShiftPhysicalPlacementOffscreen() {
        UiNode anchor = Ui.row().style(s -> s.size(10, 10).direction(Direction.RTL));
        UiNode root = Ui.row(anchor).style(s -> s.size(120, 80));
        UiNode content = Ui.row().style(s -> s.size(30, 10).margin(4).direction(Direction.RTL));
        try (UiRuntime runtime = new UiRuntime(scope -> root, () -> t -> Size.ZERO, 5, 8, 120, 80)) {
            UiOverlay layer = runtime.showOverlay(content, 20, 0).anchorTo(anchor);
            runtime.layout();
            assertEquals(5, content.bounds().left());
            layer.moveTo(0, 0);
            runtime.layout();
            assertEquals(5, content.bounds().left());
            assertEquals(content.bounds(), content.visibleBounds());
        }
    }

    @Test
    void overlayLayoutAndPlacementFollowOwnerWithoutChangingAuthoredStyle() {
        UiNode anchor = Ui.row().style(s -> s.size(50, 10));
        UiNode root = Ui.row(anchor).style(s -> s.size(120, 80).direction(Direction.RTL));
        UiNode item = Ui.row().style(s -> s.size(10, 10));
        UiNode content = Ui.row(item).style(s -> s.size(30, 10));
        try (UiRuntime runtime = new UiRuntime(scope -> root, () -> t -> Size.ZERO, 5, 8, 120, 80)) {
            UiOverlay layer = runtime.showOverlay(content, 0, 0).anchorTo(anchor);
            runtime.layout();
            assertEquals(anchor.bounds().right(), content.bounds().right());
            assertEquals(content.bounds().right(), item.bounds().right());
            assertTrue(item.isRtl());
            anchor.style(s -> s.direction(Direction.LTR));
            runtime.layout();
            assertEquals(anchor.bounds().left(), content.bounds().left());
            assertEquals(content.bounds().left(), item.bounds().left());
            assertFalse(item.isRtl());
            layer.moveTo(10, 10);
            runtime.layout();
            assertEquals(15, content.bounds().left());
            assertEquals(content.bounds().right(), item.bounds().right());
            assertEquals(Direction.INHERIT, content.style().layoutStyle().direction());
            layer.close();
            assertFalse(item.isRtl());
            assertEquals(Direction.INHERIT, content.layout.style().direction());
        }
    }
}
