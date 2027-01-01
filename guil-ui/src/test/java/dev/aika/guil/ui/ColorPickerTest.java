package dev.aika.guil.ui;

import dev.aika.guil.Direction;
import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class ColorPickerTest {
    private static final UiHost HOST = () -> text -> new Size(text.length() * 6, 10);
    private static final int INITIAL = 0x80123456;
    private final List<Integer> changes = new ArrayList<>();
    private final ColorPicker picker = new ColorPicker().onChange(changes::add);
    private State<Integer> state;
    private State<Integer> other;

    private UiRuntime mount(int color) {
        return new UiRuntime(scope -> {
            state = scope.state(color);
            other = scope.state(0xffff0000);
            return Ui.column(picker.value(state));
        }, HOST, 208, 240);
    }

    @Test
    void liveHexEditingSurvivesEchoBlurAndInvalidDrafts() {
        try (UiRuntime runtime = mount(INITIAL)) {
            assertTrue(picker.alpha() && picker.showHex());
            assertEquals("#12345680", picker.hexField().text());
            assertEquals(INITIAL, picker.original());
            type(runtime, picker.hexField(), "#abc");
            assertFalse(picker.valid());
            assertTrue(runtime.focus(picker.area()));
            assertFalse(picker.valid());
            assertEquals(INITIAL, state.get());
            type(runtime, picker.hexField(), "#11zz22");
            assertFalse(picker.valid());
            assertTrue(changes.isEmpty());
            type(runtime, picker.hexField(), "#ab3456");
            assertEquals(0xffab3456, state.get());
            assertEquals("#ab3456", picker.hexField().text());
            assertTrue(runtime.charTyped('7'));
            assertFalse(picker.valid());
            assertTrue(runtime.charTyped('8'));
            assertTrue(picker.valid());
            assertEquals(0x78ab3456, state.get());
            assertEquals(120, picker.alphaSlider().value());
            assertEquals(List.of(0xffab3456, 0x78ab3456), changes);
            assertTrue(runtime.keyDown(UiKey.ENTER));
            assertEquals("#AB345678", picker.hexField().text());
            assertEquals(INITIAL, picker.original());
            state.set(0x04010203);
            assertEquals("#01020304", picker.hexField().text());
            assertEquals(0x04010203, picker.area().value());
            assertEquals(2, changes.size());
        }
    }

    @Test
    void defaultPickerHasOnlyTheHexTextField() {
        assertEquals(List.of(picker.hexField()), nodes(picker).filter(TextField.class::isInstance).toList());
    }

    @Test
    void batchedEchoPreservesHexDraftAndCursorUntilSubmit() {
        try (UiRuntime runtime = mount(INITIAL)) {
            TextField hex = picker.hexField();
            runtime.batch(() -> type(runtime, hex, "#abcdef"));
            assertSame(hex, runtime.focused());
            assertEquals("#abcdef", hex.text());
            assertEquals(7, hex.cursor());
            assertEquals(0xffabcdef, state.get());
            assertTrue(runtime.keyDown(UiKey.BACKSPACE));
            assertFalse(picker.valid());
            picker.showHex(false);
            assertTrue(picker.valid());
            picker.showHex(true);
            assertFalse(picker.valid());
            assertTrue(runtime.focus(hex));
            assertTrue(runtime.keyDown(UiKey.ENTER));
            assertTrue(picker.valid());
            assertEquals("#ABCDEFFF", hex.text());
            assertEquals(List.of(0xffabcdef), changes);
        }
    }

    @Test
    void hueAndSaturationSurviveGrayBlackAndAlphaChangesWithoutSpuriousNotifications() {
        try (UiRuntime runtime = mount(0xff000000)) {
            assertTrue(runtime.focus(picker.hueSlider()));
            assertTrue(runtime.keyDown(UiKey.END));
            assertTrue(runtime.focus(picker.area()));
            assertTrue(runtime.keyDown(UiKey.END));
            assertEquals(1, picker.area().saturation());
            assertEquals(360, picker.hueSlider().value());
            assertTrue(changes.isEmpty());
            assertTrue(runtime.keyDown(UiKey.UP, KeyModifiers.SHIFT));
            assertEquals(0xff1a0000, state.get());
            state.set(0xff808080);
            assertEquals(360, picker.area().hue());
            assertTrue(runtime.focus(picker.hueSlider()));
            assertTrue(runtime.keyDown(UiKey.LEFT));
            assertEquals(359, picker.area().hue());
            assertEquals(List.of(0xff1a0000), changes);
            assertTrue(runtime.focus(picker.area()));
            assertTrue(runtime.keyDown(UiKey.RIGHT, KeyModifiers.SHIFT));
            assertTrue(runtime.focus(picker.alphaSlider()));
            assertTrue(runtime.keyDown(UiKey.HOME));
            assertEquals(0, state.get() >>> 24);
            assertEquals(359, picker.area().hue());
            assertEquals(.1, picker.area().saturation());
            assertEquals(128 / 255.0, picker.area().brightness());
        }
    }

    @Test
    void hiddenAlphaIsNeverReplacedByPresetRestoreOrInput() {
        picker.alpha(false).presets(0xff102030).original(0x110000ff);
        try (UiRuntime runtime = mount(INITIAL)) {
            assertFalse(picker.alphaSlider().visible());
            assertEquals("#123456", picker.hexField().text());
            click(runtime, part("preset"));
            assertEquals(0x80102030, state.get());
            type(runtime, picker.hexField(), "#112233");
            assertEquals(0x80112233, state.get());
            assertTrue(runtime.charTyped('4'));
            assertTrue(runtime.charTyped('4'));
            assertFalse(picker.valid());
            assertEquals(0x80112233, state.get());
            assertTrue(runtime.focus(part("original")));
            assertTrue(runtime.keyDown(UiKey.ENTER));
            assertTrue(picker.valid());
            assertEquals(0x800000ff, state.get());
            assertEquals(0x800000ff, ((ColorSwatch) part("current")).value());
            picker.alpha(true);
            click(runtime, part("original"));
            assertEquals(0x110000ff, state.get());
            picker.presets(0x22334455);
            click(runtime, part("preset"));
            assertEquals(0x22334455, state.get());
            picker.presets();
            assertFalse(part("presets").visible());
            assertEquals(List.of(0x80102030, 0x80112233, 0x800000ff, 0x110000ff, 0x22334455), changes);
        }
    }

    @Test
    void synchronousNormalizationAndRebindingDoNotRecurseOrEmitStaleColors() {
        picker.presets(0x01020304);
        try (UiRuntime runtime = mount(INITIAL)) {
            picker.bind(state, color -> { if (color == 0x01020304) state.set(INITIAL); });
            click(runtime, part("preset"));
            assertEquals(INITIAL, picker.value());
            assertTrue(changes.isEmpty());
            picker.value(other);
            state.set(0xffabcdef);
            assertEquals(0xffff0000, picker.value());
            click(runtime, part("preset"));
            assertEquals(0x01020304, other.get());
            assertEquals(List.of(0x01020304), changes);
        }
    }

    @Test
    void minimalAndPresetOnlyLayoutsLeaveNoEmptySummaryGap() {
        picker.showPreview(false).showHex(false).alpha(false);
        try (UiRuntime runtime = mount(INITIAL)) {
            runtime.layout();
            assertFalse(part("current").visible());
            assertFalse(part("original").visible());
            assertFalse(part("summary").visible());
            assertEquals(picker.hueSlider().bounds().bottom(), picker.bounds().bottom());

            picker.showArea(false).showHue(false).presets(1, 2);
            runtime.layout();
            assertFalse(part("summary").visible());
            assertEquals(20, picker.bounds().height());
            assertEquals(picker.bounds().top(), part("preset").bounds().top());
        }
    }

    @Test
    void compactLayoutAndFunctionalTracksNeedNoTheme() {
        picker.presets(1, 2, 3, 4, 5, 6, 7, 8, 9);
        try (UiRuntime runtime = mount(INITIAL)) {
            Canvas canvas = new Canvas();
            runtime.render(canvas);
            assertEquals(196, picker.bounds().width());
            assertEquals(152, picker.bounds().height());
            assertEquals(72, picker.area().bounds().height());
            assertEquals(20, part("presets").bounds().height());
            assertTrue(picker.hexField().bounds().width() >= 60);
            assertEquals(6, canvas.gradients.stream().filter(g -> g.top == picker.hueSlider().trackBounds().top()).count());
            assertTrue(canvas.gradients.contains(new Gradient(picker.alphaSlider().trackBounds().top(), 0x00123456, 0xff123456)));
            for (Slider slider : List.of(picker.hueSlider(), picker.alphaSlider())) {
                UiRect thumb = slider.thumbBounds();
                assertTrue(canvas.fills.contains(new Fill(thumb.left(), thumb.top(), 0xff000000)));
                assertTrue(canvas.fills.contains(new Fill(thumb.left() + 1, thumb.top() + 1, 0xffffffff)));
            }
            picker.showHex(false).alpha(false).presets();
            runtime.layout();
            assertTrue(part("summary").visible());
            assertTrue(picker.bounds().height() <= 114);
            assertTrue(runtime.focus(picker.area()));
            assertTrue(runtime.keyDown(UiKey.TAB));
            assertSame(picker.hueSlider(), runtime.focused());
            assertTrue(runtime.keyDown(UiKey.TAB));
            assertSame(part("original"), runtime.focused());
        }
    }

    @Test
    void hostPaintsCheckerboardsForAlphaTrackAndTranslucentSwatch() {
        picker.original(0xff123456);
        try (UiRuntime runtime = mount(INITIAL)) {
            Canvas canvas = new Canvas();
            runtime.render(canvas);
            assertEquals(List.of(picker.alphaSlider().trackBounds(), part("current").contentBounds()), canvas.checkers);
            assertFalse(canvas.fills.stream().anyMatch(f -> f.color == 0xffeeeeee || f.color == 0xffaaaaaa));
        }
    }

    @Test
    void rtlGradientsFollowSliderDirectionAndPointerUpdatesAreLive() {
        picker.style(s -> s.direction(Direction.RTL));
        try (UiRuntime runtime = mount(0x80ff0000)) {
            Canvas canvas = new Canvas();
            runtime.render(canvas);
            UiRect hue = picker.hueSlider().trackBounds();
            UiRect alpha = picker.alphaSlider().trackBounds();
            assertTrue(canvas.gradients.contains(new Gradient(hue.top(), 0xffff0000, 0xffff00ff)));
            assertTrue(canvas.gradients.contains(new Gradient(alpha.top(), 0xffff0000, 0x00ff0000)));
            click(runtime, picker.hueSlider());
            assertEquals(0x8000ffff, state.get());
            assertTrue(runtime.mouseDown(alpha.left(), alpha.top(), 0));
            assertEquals(0xff00ffff, state.get());
            assertTrue(runtime.mouseDrag(alpha.right(), alpha.top(), 0, alpha.width(), 0));
            assertEquals(0x0000ffff, state.get());
            assertTrue(runtime.mouseUp(alpha.right(), alpha.top(), 0));
            assertEquals(List.of(0x8000ffff, 0xff00ffff, 0x0000ffff), changes);
        }
    }

    @Test
    void hexGrowsToFitHostFontAndThemePadding() {
        UiHost large = () -> text -> new Size(text.length() * 8, 19);
        picker.styleSheet(GcssStyleSheet.parse("input, button { padding: 4px 8px; } input { border: 1px solid black; }"));
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.column(picker), large, 208, 240)) {
            runtime.layout();
            assertTrue(picker.hexField().contentBounds().height() >= 19);
            assertEquals(29, picker.hexField().bounds().height());
            assertEquals(138, picker.bounds().height());
        }
    }

    @Test
    void partsOverrideDefaultsAndHexFitsDespiteGenericInputWidth() {
        picker.styleSheet(GcssStyleSheet.parse("input { min-width:180px; } color-picker::part(area) { height:60px; } "
            + "color-picker::part(hex) { background:#112233; height:22px; }"));
        try (UiRuntime runtime = mount(INITIAL)) {
            runtime.layout();
            assertEquals(60, picker.area().bounds().height());
            assertEquals(22, picker.hexField().bounds().height());
            assertEquals(0xff112233, picker.hexField().style().backgroundColor());
            assertTrue(picker.bounds().contains(picker.hexField().bounds()));
        }
    }

    private static Stream<UiNode> nodes(UiNode node) {
        return Stream.concat(Stream.of(node), node.children().stream().flatMap(ColorPickerTest::nodes));
    }

    private UiNode part(String name) {
        return nodes(picker).filter(node -> name.equals(node.partName)).findFirst().orElseThrow();
    }

    private static void type(UiRuntime runtime, TextField input, String text) {
        assertTrue(runtime.focus(input));
        assertTrue(runtime.keyDown(UiKey.A, KeyModifiers.CONTROL));
        text.codePoints().forEach(c -> assertTrue(runtime.charTyped(c)));
    }

    private static void click(UiRuntime runtime, UiNode node) {
        runtime.layout();
        UiRect b = node.visibleBounds();
        assertFalse(b.isEmpty());
        double x = b.left() + b.width() * .5, y = b.top() + b.height() * .5;
        assertTrue(runtime.mouseDown(x, y, 0));
        assertTrue(runtime.mouseUp(x, y, 0));
    }

    private record Gradient(int top, int start, int end) { }
    private record Fill(int x, int y, int color) { }

    private static final class Canvas implements PaintCanvas {
        final List<Gradient> gradients = new ArrayList<>();
        final List<Fill> fills = new ArrayList<>();
        final List<UiRect> checkers = new ArrayList<>();
        @Override public void fillCheckerboard(UiRect bounds, int size, int base, int tile) {
            assertEquals(4, size);
            assertEquals(0xffeeeeee, base);
            assertEquals(0xffaaaaaa, tile);
            checkers.add(bounds);
        }
        @Override public void fillRect(int l, int t, int r, int b, int color) { fills.add(new Fill(l, t, color)); }
        @Override public void fillGradientRect(int l, int t, int r, int b, int start, int end, boolean horizontal) {
            gradients.add(new Gradient(t, start, end));
        }
        @Override public void drawText(String text, int x, int y, int argb, boolean shadow) { }
        @Override public void pushClip(int l, int t, int r, int b) { }
        @Override public void popClip() { }
    }
}
