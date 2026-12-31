package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ConsumerGcssTest {
    private static final UiHost HOST = () -> text -> new Size(5 * text.length(), 10);

    @Test
    void computedStyleDistinguishesTransparentMissingAndInheritedValues() {
        UiNode child = Ui.row();
        UiNode root = Ui.column(child).styleSheet(GcssStyleSheet.parse("""
            :root { color: #123456; }
            .clear { background-color: transparent; }
            """));
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 100, 80)) {
            ComputedStyle missing = child.computedStyle();
            assertNull(missing.values().backgroundColor());
            assertFalse(missing.specified("background-color"));
            assertEquals(ComputedStyle.Source.INITIAL, missing.source("background-color"));
            assertEquals(0xff123456, missing.values().textColor());
            assertEquals(ComputedStyle.Source.INHERITED, missing.source("color"));
            assertFalse(missing.specified("color"));

            child.addClass("clear");
            ComputedStyle clear = child.computedStyle();
            assertEquals(0, clear.values().backgroundColor());
            assertTrue(clear.specified("background-color"));
            assertEquals(ComputedStyle.Origin.STYLESHEET, clear.origin("background-color"));
            assertNull(missing.values().backgroundColor());
        }
    }

    @Test
    void typedExtensionsRetainTheirProvenanceAcrossOverrides() {
        var depth = GcssProperty.builder("depth", Integer::parseInt).initial(0).inherited(true)
            .affects(GcssProperty.Impact.LAYOUT).build();
        GcssParser parser = new GcssParser().register(depth).strict(true);
        UiNode child = Ui.row();
        UiNode root = Ui.column(child).styleSheet(parser.parse(":root { depth: 3; }"));
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 100, 80)) {
            assertEquals(3, child.computedStyle().get(depth));
            assertEquals(ComputedStyle.Source.INHERITED, child.computedStyle().source("depth"));
            child.style(parser.parseDeclarations("depth: 5"));
            ComputedStyle inline = child.computedStyle();
            assertEquals(5, inline.get(depth));
            assertEquals(ComputedStyle.Origin.INLINE, inline.origin("depth"));
            child.style(s -> s.property("depth", 7));
            ComputedStyle java = child.computedStyle();
            assertEquals(7, java.get(depth));
            assertEquals(ComputedStyle.Origin.JAVA, java.origin("depth"));
            assertTrue(java.layoutDiffers(inline));
        }
    }

    @Test
    void inlineExtensionAloneCanRemeasureDescendantsAndRestoreInitialSize() {
        var size = GcssProperty.builder("badge-size", Integer::parseInt).initial(8).inherited(true)
            .affects(GcssProperty.Impact.LAYOUT).build();
        var parser = new GcssParser().register(size);
        var badge = Ui.custom();
        badge.measure(input -> new Size(10, badge.computedStyle().get(size)));
        var root = Ui.column(badge).style(s -> s.fill());
        try (var runtime = new UiRuntime(scope -> root, HOST, 80, 60)) {
            runtime.layout();
            assertEquals(8, badge.bounds().height());
            root.style(parser.parseDeclarations("badge-size: var(--size, 12)"));
            runtime.layout();
            var inherited = badge.computedStyle();
            assertEquals(ComputedStyle.Source.INHERITED, inherited.source("badge-size"));
            assertEquals(12, badge.bounds().height());
            root.variables(v -> v.set("--size", "20"));
            runtime.layout();
            assertTrue(inherited.layoutDiffers(badge.computedStyle()));
            assertEquals(20, badge.bounds().height());
            root.style("");
            runtime.layout();
            assertEquals(8, badge.bounds().height());
        }
    }

    @Test
    void switchingCombinedSheetsReevaluatesVariablesWithoutResettingControlState() {
        GcssStyleSheet base = GcssStyleSheet.parse("""
            :root { --ink: #112233; }
            .range { color: var(--ink); background-color: #445566; }
            """);
        GcssStyleSheet alternate = GcssStyleSheet.parse("""
            :root { --ink: #abcdef; }
            .range { background-color: #778899; }
            """);
        Slider slider = Ui.slider(0, 100);
        slider.addClass("range");
        UiNode root = Ui.column(slider);
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 100, 80)) {
            runtime.styleSheet(GcssStyleSheet.combine(base, alternate));
            assertEquals(0xffabcdef, slider.style().textColor());
            assertEquals(0xff778899, slider.style().backgroundColor());
            slider.value(37);
            assertTrue(runtime.focus(slider, true));
            UiTheme theme = UiTheme.builder().accentColor(0xff123456).build();
            runtime.applyTheme(theme, GcssStyleSheet.combine(alternate, base));
            assertSame(theme, runtime.theme());
            assertSame(slider, runtime.focused());
            assertTrue(runtime.focusVisible());
            assertEquals(37, slider.value());
            assertEquals(0xff112233, slider.style().textColor());
            assertEquals(0xff445566, slider.style().backgroundColor());
        }
    }

    @Test
    void repeatedPartsTrackHoverIndependentlyOfTheCapturedPart() {
        Button owner = Ui.button("items").style(s -> s.size(100, 20));
        StylePart first = owner.createPart("item").hitTest((x, y) -> x < 50);
        StylePart second = owner.createPart("item").hitTest((x, y) -> x >= 50);
        owner.styleSheet(GcssStyleSheet.parse("""
            :root::part(item):hover { background-color: #112233; }
            :root::part(item):active { background-color: #445566; }
            """));
        try (UiRuntime runtime = new UiRuntime(scope -> owner, HOST, 100, 20)) {
            runtime.mouseMove(10, 10);
            assertEquals(0xff112233, first.style().backgroundColor());
            assertNull(second.style().backgroundColor());
            assertTrue(runtime.mouseDown(10, 10, 0));
            runtime.mouseMove(70, 10);
            assertFalse(first.hovered());
            assertTrue(first.active());
            assertEquals(0xff445566, first.style().backgroundColor());
            assertFalse(second.active());
            assertEquals(0xff112233, second.style().backgroundColor());
            runtime.mouseUp(70, 10, 0);
            assertNull(first.style().backgroundColor());
        }
    }

    @Test
    void sliderThumbUsesItsOwnBoundsAndRemainsActiveDuringDrag() {
        Slider slider = Ui.slider(0, 100).value(50).style(s -> s.size(100, 20));
        slider.styleSheet(GcssStyleSheet.parse("""
            :root::part(thumb) { width: 10px; }
            :root::part(thumb):hover { background-color: #112233; }
            :root::part(thumb):active { background-color: #445566; }
            """));
        try (UiRuntime runtime = new UiRuntime(scope -> slider, HOST, 100, 20)) {
            StylePart thumb = slider.partHandle("thumb");
            runtime.mouseMove(5, 10);
            assertNull(thumb.style().backgroundColor());
            runtime.mouseMove(50, 10);
            assertEquals(0xff112233, thumb.style().backgroundColor());
            assertTrue(runtime.mouseDown(50, 10, 0));
            runtime.mouseDrag(80, 30, 0, 30, 20);
            assertEquals(0xff445566, thumb.style().backgroundColor());
            runtime.mouseUp(80, 30, 0);
            assertFalse(thumb.active());
        }
    }

    @Test
    void scrollbarThumbStatesAreIsolatedByAxis() {
        UiNode content = Ui.row().style(s -> s.size(300, 240).flexShrink(0));
        ScrollView view = Ui.scrollBoth(content).style(s -> s.size(100, 80));
        view.styleSheet(GcssStyleSheet.parse("""
            scrollbar[orientation=vertical]::part(track) { width: 10px; }
            scrollbar[orientation=horizontal]::part(track) { height: 10px; }
            scrollbar::part(thumb):hover { background-color: #112233; }
            scrollbar::part(thumb):active { background-color: #445566; }
            """));
        try (UiRuntime runtime = new UiRuntime(scope -> view, HOST, 100, 80)) {
            StylePart vertical = view.scrollbarThumb(true);
            StylePart horizontal = view.scrollbarThumb(false);
            runtime.mouseMove(95, 5);
            assertEquals(0xff112233, vertical.style().backgroundColor());
            assertNull(horizontal.style().backgroundColor());
            assertTrue(runtime.mouseDown(95, 5, 0));
            assertEquals(0xff445566, vertical.style().backgroundColor());
            assertFalse(horizontal.active());
            runtime.mouseUp(95, 5, 0);
            runtime.mouseMove(5, 75);
            assertNull(vertical.style().backgroundColor());
            assertEquals(0xff112233, horizontal.style().backgroundColor());
            assertTrue(runtime.mouseDown(5, 75, 0));
            assertEquals(0xff445566, horizontal.style().backgroundColor());
            assertFalse(vertical.active());
            runtime.mouseUp(5, 75, 0);
            assertFalse(horizontal.active());

            assertTrue(runtime.mouseDown(95, 5, 0));
            assertTrue(runtime.mouseDown(5, 75, 0));
            assertFalse(vertical.active());
            assertTrue(horizontal.active());
            assertTrue(runtime.mouseDrag(40, 75, 0, 35, 0));
            assertTrue(view.scrollX() > 0);
            assertEquals(0, view.scrollY());
            runtime.cancelPointerCapture();
            assertFalse(horizontal.active());
            assertFalse(horizontal.hovered());
        }
    }

    @Test
    void realPartHoverMatchesThePartRatherThanItsOwner() {
        UiNode owner = Ui.row();
        UiNode label = Ui.row().style(s -> s.size(40, 20)).partOf(owner, "label");
        owner.add(label).styleSheet(GcssStyleSheet.parse("""
            :root::part(label):hover { color: #123456; }
            """));
        try (UiRuntime runtime = new UiRuntime(scope -> owner, HOST, 100, 20)) {
            runtime.mouseMove(10, 10);
            assertEquals(0xff123456, label.style().textColor());
            runtime.mouseMove(70, 10);
            assertNull(label.style().textColor());
        }
    }

    @Test
    void reattachedChildrenMatchTheCurrentScopeWithoutRestylingSiblings() {
        UiNode first = Ui.row();
        UiNode second = Ui.row();
        UiNode root = Ui.column(first, second).styleSheet(GcssStyleSheet.parse("""
            :root > row:not(.muted) { color: #123456; }
            :root > row.muted { background-color: #abcdef; }
            """));
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 100, 80)) {
            assertEquals(0xff123456, first.style().textColor());
            var sibling = second.computedStyle();
            root.remove(first);
            first.addClass("muted");
            root.add(first);
            assertSame(sibling, second.computedStyle());
            assertNull(first.style().textColor());
            assertEquals(0xffabcdef, first.style().backgroundColor());
        }
    }
}
