package dev.aika.guil.examples.java2d;

import dev.aika.guil.examples.shared.DemoScenes;
import dev.aika.guil.ui.Button;
import dev.aika.guil.ui.Checkbox;
import dev.aika.guil.ui.ColorField;
import dev.aika.guil.ui.ColorPicker;
import dev.aika.guil.ui.CursorShape;
import dev.aika.guil.ui.CustomInputHandler;
import dev.aika.guil.ui.CustomNode;
import dev.aika.guil.ui.KeyModifiers;
import dev.aika.guil.ui.Slider;
import dev.aika.guil.ui.Switch;
import dev.aika.guil.ui.TextField;
import dev.aika.guil.ui.TextNode;
import dev.aika.guil.ui.Tree;
import dev.aika.guil.ui.Ui;
import dev.aika.guil.ui.UiKey;
import dev.aika.guil.ui.UiKeyEvent;
import dev.aika.guil.ui.UiNode;
import org.junit.jupiter.api.Test;

import javax.swing.SwingUtilities;
import java.awt.Color;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class DemoPanelTest {
    @Test
    void historyShortcutsAreAppliedOnlyOnPress() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var field = Ui.textField();
            var panel = new DemoPanel(scope -> field);
            try {
                assertTrue(panel.runtime.focus(field));
                var listener = panel.getKeyListeners()[0];
                var press = new KeyEvent(panel, KeyEvent.KEY_PRESSED, 0, 0, KeyEvent.VK_A, 'a');
                listener.keyPressed(press);
                assertFalse(press.isConsumed());
                assertEquals("", field.text());
                var typed = new KeyEvent(panel, KeyEvent.KEY_TYPED, 0, 0, KeyEvent.VK_UNDEFINED, 'a');
                listener.keyTyped(typed);
                assertTrue(typed.isConsumed());
                listener.keyTyped(new KeyEvent(panel, KeyEvent.KEY_TYPED, 0, 0, KeyEvent.VK_UNDEFINED, 'b'));
                assertEquals("ab", field.text());
                listener.keyPressed(new KeyEvent(panel, KeyEvent.KEY_PRESSED, 0, KeyEvent.CTRL_DOWN_MASK,
                    KeyEvent.VK_Z, 'z'));
                assertEquals("a", field.text());
                listener.keyReleased(new KeyEvent(panel, KeyEvent.KEY_RELEASED, 0, KeyEvent.CTRL_DOWN_MASK,
                    KeyEvent.VK_Z, 'z'));
                assertEquals("a", field.text());
                listener.keyPressed(new KeyEvent(panel, KeyEvent.KEY_PRESSED, 0, KeyEvent.META_DOWN_MASK,
                    KeyEvent.VK_Y, 'y'));
                assertEquals("ab", field.text());
            } finally {
                panel.close();
            }
        });
    }

    @Test
    void keyEventsPreserveHostDataAndConsumeOnlyHandledPressesAndReleases() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            class Handler implements CustomInputHandler {
                UiKeyEvent down, up;

                @Override public boolean onKeyDown(UiNode node, UiKeyEvent event) {
                    down = event;
                    return event.key() != UiKey.UNKNOWN;
                }

                @Override public boolean onKeyUp(UiNode node, UiKeyEvent event) {
                    up = event;
                    return event.key() == UiKey.UNKNOWN;
                }
            }
            var handler = new Handler();
            var target = Ui.custom().focusable(true).onInput(handler).style(s -> s.fill());
            var panel = new DemoPanel(scope -> target);
            try {
                assertTrue(panel.runtime.focus(target));
                var listener = panel.getKeyListeners()[0];
                record Key(int code, int location, UiKey expected) { }
                for (var key : new Key[] {
                    new Key(KeyEvent.VK_B, KeyEvent.KEY_LOCATION_STANDARD, UiKey.B),
                    new Key(KeyEvent.VK_7, KeyEvent.KEY_LOCATION_STANDARD, UiKey.DIGIT_7),
                    new Key(KeyEvent.VK_F13, KeyEvent.KEY_LOCATION_STANDARD, UiKey.F13),
                    new Key(KeyEvent.VK_BACK_QUOTE, KeyEvent.KEY_LOCATION_STANDARD, UiKey.GRAVE_ACCENT),
                    new Key(KeyEvent.VK_PAGE_DOWN, KeyEvent.KEY_LOCATION_STANDARD, UiKey.PAGE_DOWN),
                    new Key(KeyEvent.VK_SHIFT, KeyEvent.KEY_LOCATION_RIGHT, UiKey.RIGHT_SHIFT),
                    new Key(KeyEvent.VK_NUMPAD7, KeyEvent.KEY_LOCATION_NUMPAD, UiKey.KP_7),
                    new Key(KeyEvent.VK_ENTER, KeyEvent.KEY_LOCATION_NUMPAD, UiKey.KP_ENTER),
                    new Key(KeyEvent.VK_HELP, KeyEvent.KEY_LOCATION_UNKNOWN, UiKey.UNKNOWN)
                }) {
                    var press = new KeyEvent(panel, KeyEvent.KEY_PRESSED, 0, KeyEvent.SHIFT_DOWN_MASK | KeyEvent.CTRL_DOWN_MASK,
                        key.code(), KeyEvent.CHAR_UNDEFINED, key.location());
                    listener.keyPressed(press);
                    assertEquals(new UiKeyEvent(key.expected(), key.code(), UiKeyEvent.NO_CODE,
                        KeyModifiers.SHIFT | KeyModifiers.CONTROL, false), handler.down);
                    assertEquals(key.expected() != UiKey.UNKNOWN, press.isConsumed());

                    var release = new KeyEvent(panel, KeyEvent.KEY_RELEASED, 0, KeyEvent.ALT_DOWN_MASK | KeyEvent.META_DOWN_MASK,
                        key.code(), KeyEvent.CHAR_UNDEFINED, key.location());
                    listener.keyReleased(release);
                    assertEquals(new UiKeyEvent(key.expected(), key.code(), UiKeyEvent.NO_CODE,
                        KeyModifiers.ALT | KeyModifiers.META, false), handler.up);
                    assertEquals(key.expected() == UiKey.UNKNOWN, release.isConsumed());
                }
            } finally {
                panel.close();
            }
        });
    }

    @Test
    void groupsShareOneSeparatorAndCarryFocusAcrossIt() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var field = Ui.textField();
            var end = Ui.button("Restore");
            var top = Ui.button("Increment");
            var bottom = Ui.button("Reset");
            var panel = new DemoPanel(scope -> Ui.column(
                Ui.row(Ui.text("Message").addClass("addon"), field, end).addClass("group", "round-end"),
                Ui.column(top, bottom).addClass("group", "vertical", "round-start")
            ));
            try {
                panel.setSize(320, 160);
                paint(panel, 1);
                assertEquals(field.bounds().right(), end.bounds().left());
                assertEquals(field.bounds().height(), end.bounds().height());
                assertEquals(top.bounds().bottom(), bottom.bounds().top());
                assertTrue(panel.runtime.focus(field));
                var image = paint(panel, 1);
                int x = end.bounds().left(), y = end.bounds().top() + 5;
                assertEquals(0xffffd166, image.getRGB(x, y));
                assertEquals(0xff242b35, image.getRGB(x - 1, y));
                assertTrue(panel.runtime.focus(top));
                image = paint(panel, 1);
                assertEquals(0xff526072, image.getRGB(x, y));
                int seam = bottom.bounds().top();
                assertEquals(0xffffd166, image.getRGB(bottom.bounds().left() + 5, seam));
                assertNotEquals(0xffffd166, image.getRGB(bottom.bounds().left() + 5, seam - 1));
                assertNotEquals(0xff526072, image.getRGB(end.bounds().right() - 1, end.bounds().top()));
                assertNotEquals(0xffffd166, image.getRGB(top.bounds().left(), top.bounds().top()));
            } finally {
                panel.close();
            }
        });
    }

    @Test
    void clearGlyphAndPointerDisappearTogetherInTheLiveDemo() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var panel = new DemoPanel();
            try {
                panel.setSize(800, 500);
                var before = paint(panel, 1);
                var runtime = panel.runtime;
                var field = find(runtime.root(), TextField.class);
                var box = field.bounds();
                int middle = (box.top() + box.bottom()) / 2;
                int x = box.right() - 1;
                while (x >= box.left() && runtime.cursorAt(x, middle) != CursorShape.POINTER) x--;
                assertTrue(x >= box.left(), "Expected a clickable clear button");
                int right = x + 1;
                while (x >= box.left() && runtime.cursorAt(x, middle) == CursorShape.POINTER) x--;
                int center = (x + right) / 2;
                runtime.mouseDown(center, middle, 0);
                runtime.mouseUp(center, middle, 0);
                var after = paint(panel, 1);
                assertEquals("", field.text());
                assertEquals(CursorShape.TEXT, runtime.cursorAt(center, middle));
                int changed = 0;
                for (int y = box.top() + 1; y < box.bottom() - 1; y++) {
                    for (int i = x + 1; i < right; i++) {
                        if (before.getRGB(i, y) != after.getRGB(i, y)) changed++;
                    }
                }
                assertTrue(changed > 0, "Expected visible clear strokes to disappear");
            } finally {
                panel.close();
            }
        });
    }

    @Test
    void liveDemoSwitchesGcssVariablesForNativeAndPortableDrawing() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var now = new AtomicLong();
            DemoPanel panel = new DemoPanel(now::get);
            try {
                panel.setSize(800, 500);
                var dark = paint(panel, 1);
                UiNode root = panel.runtime.root();
                var preview = find(root, CustomNode.class).bounds();
                int x = (preview.left() + preview.right()) / 2;
                int y = (preview.top() + preview.bottom()) / 2;
                assertNotEquals(dark.getRGB(1, 1), dark.getRGB(x, y));
                var toggle = find(root, Switch.class);
                var track = toggle.trackBounds();
                int left = track.left() + track.height() / 2;
                int right = track.right() - track.height() / 2;
                int middle = (left + right) / 2;
                int center = (track.top() + track.bottom()) / 2;
                assertSun(dark, left, center);
                assertTrackText(dark, middle, right, center);
                assertTrue(panel.runtime.focus(toggle));
                assertTrue(panel.runtime.keyDown(UiKey.SPACE));
                var turningOn = paint(panel, 1);
                assertSun(turningOn, left, center);
                assertEquals(turningOn.getRGB(x, y), turningOn.getRGB(right, center));
                now.addAndGet(80_000_000L);
                var halfwayOn = paint(panel, 1);
                assertSun(halfwayOn, middle, center);
                now.addAndGet(80_000_000L);
                var light = paint(panel, 1);
                assertFalse(toggle.isAnimating());
                assertSun(light, right, center);
                assertTrackText(light, left, middle, center);
                int offBackground = dark.getRGB(track.right() - 4, center);
                int onBackground = light.getRGB(track.left() + 3, center);
                assertEquals(light.getRGB(x, y), onBackground);
                assertNotEquals(offBackground, onBackground);
                assertNotEquals(dark.getRGB(1, 1), light.getRGB(1, 1));
                assertNotEquals(dark.getRGB(x, y), light.getRGB(x, y));
                assertEquals(find(root, CustomNode.class).style().textColor().intValue(), light.getRGB(x, y));
                assertEquals(preview, find(root, CustomNode.class).bounds());
                assertTrue(panel.runtime.keyDown(UiKey.SPACE));
                var turningOff = paint(panel, 1);
                assertSun(turningOff, right, center);
                assertEquals(offBackground, turningOff.getRGB(left, center));
                now.addAndGet(80_000_000L);
                var halfwayOff = paint(panel, 1);
                assertSun(halfwayOff, middle, center);
                now.addAndGet(80_000_000L);
                var restored = paint(panel, 1);
                assertFalse(toggle.isAnimating());
                assertEquals(dark.getRGB(left, center), restored.getRGB(left, center));
                assertEquals(dark.getRGB(right, center), restored.getRGB(right, center));
                assertEquals(dark.getRGB(1, 1), restored.getRGB(1, 1));
                assertEquals(dark.getRGB(x, y), restored.getRGB(x, y));
            } finally {
                panel.close();
            }
        });
    }

    private static void assertSun(BufferedImage image, int x, int y) {
        assertEquals(0xff172236, image.getRGB(x, y));
        assertEquals(Color.WHITE.getRGB(), image.getRGB(x + 4, y));
        assertEquals(0xff172236, image.getRGB(x + 6, y));
    }

    private static void assertTrackText(BufferedImage image, int left, int right, int center) {
        // Look for bright strokes inside the track without depending on a particular font rasterizer.
        int bright = 0;
        for (int y = center - 6; y < center + 6; y++) {
            for (int x = left; x < right; x++) {
                if (((image.getRGB(x, y) >> 16) & 255) > 200) bright++;
            }
        }
        assertTrue(bright > 4, "Expected white state text on the exposed track");
    }

    @Test
    void folderColorPopupUsesTheActiveThemeAndEscapeRestoresItsPreview() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var panel = new DemoPanel();
            try {
                panel.setSize(800, 500);
                var runtime = panel.runtime;
                var field = find(runtime.root(), ColorField.class);
                var keys = panel.getKeyListeners()[0];
                for (int surface : new int[] {0xff161d27, 0xffffffff}) {
                    if (surface == 0xffffffff) {
                        assertTrue(runtime.focus(find(runtime.root(), Switch.class)));
                        assertTrue(runtime.keyDown(UiKey.SPACE));
                    }
                    paint(panel, 1);
                    assertTrue(runtime.focus(field.button()));
                    keys.keyPressed(new KeyEvent(panel, KeyEvent.KEY_PRESSED, 0, 0, KeyEvent.VK_ENTER, '\n'));
                    assertTrue(field.isOpen());
                    UiNode popup = runtime.focused();
                    while (popup.parent() != null) popup = popup.parent();
                    ColorPicker picker = find(popup, ColorPicker.class);
                    var image = paint(panel, 1);
                    assertEquals(surface, image.getRGB(popup.bounds().left() + 3, popup.bounds().top() + 3));
                    assertTrue(picker.hexField().bounds().height() > 20);
                    var label = find(field, TextNode.class);
                    String original = label.text();
                    keys.keyPressed(new KeyEvent(panel, KeyEvent.KEY_PRESSED, 0, 0, KeyEvent.VK_LEFT, KeyEvent.CHAR_UNDEFINED));
                    assertNotEquals(original, label.text());
                    var esc = new KeyEvent(panel, KeyEvent.KEY_PRESSED, 0, 0, KeyEvent.VK_ESCAPE, (char) 27);
                    keys.keyPressed(esc);
                    assertTrue(esc.isConsumed());
                    assertFalse(field.isOpen());
                    assertSame(field.button(), runtime.focused());
                    assertEquals(original, label.text());
                }
            } finally {
                panel.close();
            }
        });
    }

    @Test
    void treeCheckboxFocusOutlineFollowsTheIndicator() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var panel = new DemoPanel();
            try {
                panel.setSize(800, 500);
                var before = paint(panel, 1);
                var tree = find(panel.runtime.root(), Tree.class);
                var box = find(tree, Checkbox.class);
                var indicator = box.indicatorBounds();
                int x = indicator.left() + indicator.width() / 2;
                int y = indicator.top() + indicator.height() / 2;
                assertTrue(panel.runtime.mouseDown(x, y, 0));
                assertTrue(panel.runtime.mouseUp(x, y, 0));
                var checked = paint(panel, 1);
                assertSame(box, panel.runtime.focused());
                assertEquals(indicator, box.bounds());
                int focus = box.style().focusOutlineColor();
                assertEquals(focus, checked.getRGB(x, indicator.top()));
                assertEquals(focus, checked.getRGB(x, indicator.bottom() - 1));
                assertNotEquals(before.getRGB(x, y), checked.getRGB(x, y));
                assertTrue(panel.runtime.keyDown(UiKey.SPACE));
                assertEquals(before.getRGB(x, y), paint(panel, 1).getRGB(x, y));
            } finally {
                panel.close();
            }
        });
    }

    @Test
    void treeKeyboardTogglesTheActiveRowAndTabsStraightToTheIndentSlider() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var panel = new DemoPanel();
            try {
                panel.setSize(800, 500);
                var before = paint(panel, 1);
                var runtime = panel.runtime;
                var tree = find(runtime.root(), Tree.class);
                var box = find(tree, Checkbox.class);
                var indicator = box.indicatorBounds();
                int x = indicator.left() + indicator.width() / 2;
                int y = indicator.top() + indicator.height() / 2;
                assertTrue(runtime.focus(tree, true));
                assertTrue(runtime.keyDown(UiKey.SPACE));
                assertNotEquals(before.getRGB(x, y), paint(panel, 1).getRGB(x, y));
                assertSame(tree, runtime.focused());
                assertTrue(runtime.keyDown(UiKey.DOWN));
                assertTrue(runtime.keyDown(UiKey.SPACE));
                assertTrue(box.checked());
                assertTrue(runtime.keyDown(UiKey.TAB));
                assertSame(find(runtime.root(), Slider.class), runtime.focused());
                assertTrue(runtime.keyDown(UiKey.TAB, KeyModifiers.SHIFT));
                assertSame(tree, runtime.focused());
                assertTrue(runtime.keyDown(UiKey.UP));
                assertTrue(runtime.keyDown(UiKey.SPACE));
                assertEquals(before.getRGB(x, y), paint(panel, 1).getRGB(x, y));
            } finally {
                panel.close();
            }
        });
    }

    @Test
    void translucentRingPreservesItsHoleAndBlendsOnceAtDoubleDensity() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var panel = new DemoPanel(scope -> Ui.custom(context -> {
                context.canvas().fillCircle(12, 12, 3, 0xff0000ff);
                context.canvas().fillRing(12, 12, 6, 10, 0x80ff0000);
            }).style(s -> s.fill().backgroundColor(0xffffffff)));
            try {
                panel.setSize(800, 500);
                var image = paint(panel, 2);
                assertEquals(0xff0000ff, image.getRGB(24, 24));
                assertEquals(0xffffffff, image.getRGB(33, 24));
                assertEquals(0xffff7f7f, image.getRGB(40, 24));
                assertEquals(0xffffffff, image.getRGB(46, 24));
            } finally {
                panel.close();
            }
        });
    }

    @Test
    void repaintUsesCurrentGlyphsEvenWhenTwoLabelsHaveTheSameHash() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            String[] label = {"Aa"};
            var panel = new DemoPanel(scope -> Ui.custom(context ->
                context.canvas().drawText(label[0], 4, 4, 0xff000000, false)).style(s -> s.fill().backgroundColor(0xffffffff)));
            try {
                panel.setSize(48, 24);
                var original = paint(panel, 1).getRGB(0, 0, 48, 24, null, 0, 48);
                var doubled = paint(panel, 2).getRGB(0, 0, 96, 48, null, 0, 96);
                label[0] = "BB";
                assertFalse(java.util.Arrays.equals(original, paint(panel, 1).getRGB(0, 0, 48, 24, null, 0, 48)));
                label[0] = "Aa";
                assertArrayEquals(doubled, paint(panel, 2).getRGB(0, 0, 96, 48, null, 0, 96));
            } finally {
                panel.close();
            }
        });
    }

    @Test
    void nestedSubtreesCompositeOnceAndKeepViewportClipAtDoubleDensity() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            // Red and half-transparent blue blend within the group before it composites onto white.
            var blue = Ui.column().style("width: 30px; height: 20px; background: blue; opacity: .5");
            var group = Ui.column(blue).style("width: 50px; height: 40px; background: red; opacity: .5; transform: translateX(20px)");
            var clip = Ui.column(group).style(s -> s.size(55, 40).clip());
            DemoPanel panel = new DemoPanel(scope -> Ui.column(clip).style(s -> s.fill().backgroundColor(0xffffffff)));
            try {
                panel.setSize(800, 500);
                var image = paint(panel, 2);
                assertEquals(Color.WHITE.getRGB(), image.getRGB(35, 10));
                var mixed = new Color(image.getRGB(50, 10));
                assertEquals(191, mixed.getRed(), 1);
                assertEquals(127, mixed.getGreen(), 1);
                assertEquals(191, mixed.getBlue(), 1);
                assertEquals(0xffff7f7f, image.getRGB(105, 10));
                assertEquals(Color.WHITE.getRGB(), image.getRGB(115, 10));
                blue.visible(false);
                assertEquals(0xffff7f7f, paint(panel, 2).getRGB(50, 10));
            } finally {
                panel.close();
            }
        });
    }

    @Test
    void webSceneReflowsWithItsViewportAndStillAcceptsKeyboardInput() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            DemoPanel panel = new DemoPanel(scope -> DemoScenes.counter(scope).addClass("web"));
            try {
                panel.setSize(800, 500);
                paint(panel, 1);
                var button = find(panel.runtime.root(), Button.class);
                var wide = button.bounds();
                panel.runtime.resize(320, 240);
                paint(panel, 1);
                assertEquals(wide.width(), button.bounds().width());
                assertEquals(160, (button.bounds().left() + button.bounds().right()) / 2.0, 0.5);
                assertTrue(panel.runtime.focus(button));
                assertTrue(panel.runtime.keyDown(UiKey.ENTER));
                assertEquals("Count: 1", find(panel.runtime.root(), TextNode.class).text());
            } finally {
                panel.close();
            }
        });
    }

    @Test
    void dropdownMenuRetainsSkinAcrossOverlayAndReleasesItWhenRemoved() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var choices = Ui.dropdown("First", "Second");
            DemoPanel panel = new DemoPanel(scope -> Ui.column(choices).style(s -> s.fill()));
            try {
                panel.setSize(800, 500);
                paint(panel, 1);
                assertFalse(choices.button().indicatorBounds().isEmpty());
                assertTrue(panel.runtime.focus(choices.button()));
                assertTrue(panel.runtime.keyDown(UiKey.ENTER));
                paint(panel, 1);
                var menu = panel.runtime.focused();
                assertTrue(choices.isOpen());
                assertNotNull(menu.style().backgroundColor());
                assertTrue(panel.runtime.keyDown(UiKey.DOWN));
                var rows = menu.children();
                assertNotEquals(rows.get(0).style().backgroundColor(), rows.get(1).style().backgroundColor());
                panel.runtime.styleSheet(null);
                assertNull(menu.style().backgroundColor());
                assertTrue(panel.runtime.keyDown(UiKey.ENTER));
                assertEquals("Second", choices.selected());
            } finally {
                panel.close();
            }
        });
    }

    private static <T extends UiNode> T find(UiNode root, Class<T> type) {
        if (type.isInstance(root)) return type.cast(root);
        for (var child : root.children()) {
            T result = find(child, type);
            if (result != null) return result;
        }
        return null;
    }

    private static BufferedImage paint(DemoPanel panel, int scale) {
        var image = new BufferedImage(panel.getWidth() * scale, panel.getHeight() * scale, BufferedImage.TYPE_INT_ARGB);
        var g = image.createGraphics();
        try {
            g.scale(scale, scale);
            panel.paint(g);
        } finally {
            g.dispose();
        }
        return image;
    }
}
