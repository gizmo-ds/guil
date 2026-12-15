package dev.aika.guil.ui;

import dev.aika.guil.Size;
import dev.aika.guil.AvailableSpace;
import dev.aika.guil.MeasureInput;
import org.junit.jupiter.api.Test;

import java.util.OptionalDouble;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HostTextNodeTest {
    @Test
    void reactiveLabelsKeepFocusSiblingNodesAndPageState() {
        var state = new AtomicReference<State<TextContent>>();
        var host = new CountingText();
        var rich = RichText.of(TextSpan.colored("On", 0xff00ff00));
        Button button = Ui.button("Button");
        Checkbox box = Ui.checkbox("Check").checked(true);
        Collapsible section = Ui.collapsible("Title", Ui.column(button, box)).expanded(true);
        Tabs tabs = Ui.tabs(new Tabs.Tab("Tab", section, ctx -> { }), new Tabs.Tab("Other", Ui.spacer()));
        UiNode header = tabs.children().get(0).children().get(0);
        UiNode icon = header.children().get(0);
        UiNode arrow = section.children().get(0).children().get(0);
        UiNode indicator = box.children().get(0);
        try (UiRuntime runtime = new UiRuntime(scope -> {
            State<TextContent> title = scope.state(host);
            state.set(title);
            button.labelContent(title, t -> t);
            box.labelContent(title, t -> t);
            section.labelContent(title, t -> t);
            return tabs.labelContent(0, title, t -> t).label(1, title, t -> "Other");
        }, () -> text -> new Size(text.length() * 5, 10), 240, 200)) {
            assertTrue(runtime.focus(button, true));
            UiNode oldLabel = button.children().get(0);
            assertSame(host, ((HostTextNode) oldLabel).text());
            state.get().set(new CountingText());
            assertSame(oldLabel, button.children().get(0));
            state.get().set(rich);
            runtime.layout();
            assertNull(oldLabel.parent());
            assertSame(rich, ((TextNode) header.children().get(1)).richText());
            assertSame(rich, ((TextNode) section.children().get(0).children().get(1)).richText());
            assertSame(rich, ((TextNode) box.children().get(1)).richText());
            assertSame(icon, header.children().get(0));
            assertSame(arrow, section.children().get(0).children().get(0));
            assertSame(indicator, box.children().get(0));
            assertTrue(box.checked() && section.expanded() && runtime.focusVisible());
            assertSame(button, runtime.focused());
            TextNode text = (TextNode) button.children().get(0);
            button.label(state.get(), t -> "Bound");
            state.get().set(host);
            assertSame(text, button.children().get(0));
            assertEquals("Bound", text.text());
        }
    }

    @Test
    void sharedLabelsUseIndependentNodesAndRefreshNativeMetrics() {
        AtomicInteger width = new AtomicInteger(32);
        AtomicInteger paints = new AtomicInteger();
        TextContent title = new HostText() {
            @Override public Size measure(float maxWidth, boolean wrap) {
                assertFalse(wrap);
                return new Size(width.get(), 14);
            }
            @Override public void paint(PaintContext context, UiRect bounds, boolean wrap, TextHorizontalAlign align) {
                assertEquals(width.get(), bounds.width());
                paints.incrementAndGet();
            }
        };
        RichText rich = RichText.of(TextSpan.colored("Keep", 0xff00ffff));
        Checkbox box = Ui.checkbox(rich);
        Collapsible section = Ui.collapsible(title, box).expanded(true);
        Tabs tabs = Ui.tabs(new Tabs.Tab(title, section, ctx -> { }), new Tabs.Tab(rich, Ui.text("Page")));
        try (UiRuntime runtime = new UiRuntime(scope -> tabs, () -> text -> new Size(text.length() * 6, 10), 240, 140)) {
            runtime.render(new EmptyCanvas());
            assertSame(rich, ((TextNode) box.children().get(1)).richText());
            assertEquals(2, paints.get());
            width.set(56);
            runtime.invalidateTextMetrics();
            runtime.render(new EmptyCanvas());
            assertEquals(4, paints.get());
        }
    }

    @Test
    void wrappedHostTextHeightExcludesPaddingAndBorderFromTheLineWidth() {
        HostText content = new HostText() {
            @Override public Size measure(float width, boolean wrap) {
                return width < 30 ? new Size(15, 20) : new Size(30, 10);
            }
            @Override public void paint(PaintContext context, UiRect bounds, boolean wrap, TextHorizontalAlign align) { }
        };
        var node = Ui.hostText(content).wrap(true).style(s -> s.padding(0, 4).border(1));
        try (var runtime = new UiRuntime(scope -> Ui.column(node).style(s -> s.fill()),
                () -> text -> new Size(5, 10), 39, 80)) {
            runtime.layout();
            assertEquals(22, node.bounds().height());
            runtime.resize(40, 80);
            runtime.layout();
            assertEquals(12, node.bounds().height());
        }
    }

    @Test
    void hostTextReceivesWrappingAlignmentAndBounds() {
        AtomicReference<Float> maxWidth = new AtomicReference<>();
        AtomicReference<Boolean> measuredWrap = new AtomicReference<>();
        AtomicReference<UiRect> paintedBounds = new AtomicReference<>();
        AtomicReference<Boolean> paintedWrap = new AtomicReference<>();
        AtomicReference<TextHorizontalAlign> paintedAlign = new AtomicReference<>();
        HostText content = new HostText() {
            @Override public Size measure(float width, boolean wrap) {
                maxWidth.set(width);
                measuredWrap.set(wrap);
                return new Size(8, 8);
            }
            @Override public void paint(PaintContext context, UiRect bounds, boolean wrap, TextHorizontalAlign align) {
                paintedBounds.set(bounds);
                paintedWrap.set(wrap);
                paintedAlign.set(align);
            }
        };
        HostTextNode node = Ui.hostText(content).wrap(true).align(TextHorizontalAlign.CENTER)
            .style(style -> style.width(24).height(12).padding(2, 3, 4, 5).border(1));

        try (UiRuntime runtime = new UiRuntime(scope -> node, () -> text -> new Size(text.length(), 8), 40, 20)) {
            runtime.render(new EmptyCanvas(), -1, -1);
            assertTrue(measuredWrap.get());
            assertTrue(Float.isFinite(maxWidth.get()) && maxWidth.get() > 0);
            assertTrue(paintedWrap.get());
            assertEquals(TextHorizontalAlign.CENTER, paintedAlign.get());
            UiRect bounds = node.bounds();
            assertEquals(new UiRect(bounds.left() + 6, bounds.top() + 3,
                bounds.right() - 4, bounds.bottom() - 5), paintedBounds.get());
        }
    }

    @Test
    void textShadowFlowsToPaintAndRespectsStyleOverride() {
        AtomicReference<PaintContext> paintedContext = new AtomicReference<>();
        HostText content = new HostText() {
            @Override public Size measure(float maxWidth, boolean wrap) { return new Size(8, 8); }
            @Override public void paint(PaintContext context, UiRect bounds, boolean wrap, TextHorizontalAlign align) {
                paintedContext.set(context);
            }
        };
        UiTheme theme = UiTheme.builder().textShadow(true).build();
        HostTextNode node = Ui.hostText(content).style(style -> style.width(8).height(8));

        try (UiRuntime runtime = new UiRuntime(scope -> node, new TestHost(theme), 20, 20)) {
            runtime.render(new EmptyCanvas(), -1, -1);
            assertTrue(paintedContext.get().textShadow());
            assertSame(theme, paintedContext.get().theme());
            assertEquals(1234L, paintedContext.get().nanoTime());
        }

        HostTextNode noShadow = Ui.hostText(content).style(style -> style.width(8).height(8).textShadow(false));
        try (UiRuntime runtime = new UiRuntime(scope -> noShadow, new TestHost(theme), 20, 20)) {
            runtime.render(new EmptyCanvas(), -1, -1);
            assertFalse(paintedContext.get().textShadow());
        }
    }

    @Test
    void unconstrainedHostMeasurementUsesPositiveInfinity() {
        AtomicReference<Float> maxWidth = new AtomicReference<>();
        AtomicReference<Boolean> measuredWrap = new AtomicReference<>();
        HostText content = new HostText() {
            @Override public Size measure(float width, boolean wrap) {
                maxWidth.set(width);
                measuredWrap.set(wrap);
                return new Size(8, 8);
            }
            @Override public void paint(PaintContext context, UiRect bounds, boolean wrap, TextHorizontalAlign align) { }
        };
        HostTextNode node = Ui.hostText(content);

        node.layout.measure().measure(new MeasureInput(OptionalDouble.empty(), OptionalDouble.empty(),
            AvailableSpace.maxContent(), AvailableSpace.maxContent()));

        assertEquals(Float.POSITIVE_INFINITY, maxWidth.get());
        assertFalse(measuredWrap.get());
    }

    @Test
    void singleLineIgnoresWidthAndChangesInvalidateMeasurements() {
        HostTextNode node = Ui.hostText(new CountingText());
        assertEquals(new Size(1, 8), measure(node, AvailableSpace.available(20)));
        assertEquals(new Size(1, 8), measure(node, AvailableSpace.available(40)));
        assertEquals(new Size(1, 8), measure(node, AvailableSpace.maxContent()));

        node.wrap(true);
        assertEquals(new Size(2, 8), measure(node, AvailableSpace.maxContent()));
        node.scale(2);
        assertEquals(new Size(6, 16), measure(node, AvailableSpace.maxContent()));
        node.text(new CountingText());
        assertEquals(new Size(2, 16), measure(node, AvailableSpace.maxContent()));
    }

    @Test
    void wrappingRetainsUnboundedAndOnlyTheLatestFiniteMeasurement() {
        HostTextNode node = Ui.hostText(new CountingText()).wrap(true);
        AvailableSpace narrow = AvailableSpace.available(20);
        AvailableSpace wide = AvailableSpace.available(40);
        AvailableSpace unlimited = AvailableSpace.maxContent();
        assertEquals(new Size(1, 8), measure(node, narrow));
        assertEquals(new Size(2, 8), measure(node, unlimited));
        assertEquals(new Size(1, 8), measure(node, narrow));
        assertEquals(new Size(2, 8), measure(node, unlimited));
        assertEquals(new Size(3, 8), measure(node, wide));
        assertEquals(new Size(2, 8), measure(node, unlimited));
        assertEquals(new Size(4, 8), measure(node, narrow));
    }

    @Test
    void failedMeasurementCanBeRetriedWithoutEvictingPreviousWidth() {
        CountingText text = new CountingText();
        HostTextNode node = Ui.hostText(text).wrap(true);
        AvailableSpace narrow = AvailableSpace.available(20);
        AvailableSpace wide = AvailableSpace.available(40);
        assertEquals(new Size(1, 8), measure(node, narrow));
        text.failNext = true;
        assertThrows(IllegalStateException.class, () -> measure(node, wide));
        assertEquals(new Size(1, 8), measure(node, narrow));
        assertEquals(new Size(2, 8), measure(node, wide));
        assertEquals(new Size(2, 8), measure(node, wide));
    }

    private static Size measure(HostTextNode node, AvailableSpace width) {
        return node.layout.measure().measure(new MeasureInput(OptionalDouble.empty(), OptionalDouble.empty(),
            width, AvailableSpace.maxContent()));
    }

    private static final class CountingText implements HostText {
        private int measurements;
        private boolean failNext;

        @Override public Size measure(float maxWidth, boolean wrap) {
            if (failNext) {
                failNext = false;
                throw new IllegalStateException("Measurement failed");
            }
            return new Size(++measurements, 8);
        }
        @Override public void paint(PaintContext context, UiRect bounds, boolean wrap, TextHorizontalAlign align) { }
    }

    @Test
    void remountInvalidatesHostMeasurement() {
        AtomicInteger measurements = new AtomicInteger();
        HostText content = new HostText() {
            @Override public Size measure(float maxWidth, boolean wrap) {
                measurements.incrementAndGet();
                return new Size(8, 8);
            }
            @Override public void paint(PaintContext context, UiRect bounds, boolean wrap, TextHorizontalAlign align) { }
        };
        HostTextNode node = Ui.hostText(content).style(style -> style.width(8).height(8));
        UiNode root = Ui.column(node);

        try (UiRuntime runtime = new UiRuntime(scope -> root, () -> text -> new Size(text.length(), 8), 20, 20)) {
            runtime.render(new EmptyCanvas(), -1, -1);
            int beforeRemount = measurements.get();
            root.clearChildren();
            root.replaceChildren(node);
            runtime.render(new EmptyCanvas(), -1, -1);
            assertTrue(measurements.get() > beforeRemount);
        }
    }

    @Test
    void runtimeInvalidationRefreshesNativeTextMetrics() {
        AtomicInteger width = new AtomicInteger(8);
        HostText content = new HostText() {
            @Override public Size measure(float maxWidth, boolean wrap) { return new Size(width.get(), 8); }
            @Override public void paint(PaintContext context, UiRect bounds, boolean wrap, TextHorizontalAlign align) { }
        };
        HostTextNode node = Ui.hostText(content);
        try (UiRuntime runtime = new UiRuntime(scope -> node, new TestHost(UiTheme.DEFAULT), 40, 20)) {
            assertEquals(8, node.bounds().width());
            width.set(16);
            runtime.render(new EmptyCanvas());
            assertEquals(8, node.bounds().width());
            runtime.invalidateTextMetrics();
            runtime.render(new EmptyCanvas());
            assertEquals(16, node.bounds().width());
        }
    }

    @Test
    void hostTextFactoriesRetainHostLabelAndStringLabelReplacesItInPlace() {
        HostText content = new HostText() {
            @Override public Size measure(float maxWidth, boolean wrap) { return new Size(8, 8); }
            @Override public void paint(PaintContext context, UiRect bounds, boolean wrap, TextHorizontalAlign align) { }
        };

        Button button = Ui.button(content);
        UiNode buttonHostLabel = button.children().get(0);
        assertEquals(1, button.children().size());
        assertSame(content, ((HostTextNode) buttonHostLabel).text());
        assertThrows(IllegalStateException.class, () -> button.add(Ui.text("not allowed")));
        button.label("go");
        assertEquals(1, button.children().size());
        assertEquals("go", ((TextNode) button.children().get(0)).text());
        assertNull(buttonHostLabel.parent());

        Checkbox checkbox = Ui.checkbox(content);
        UiNode box = checkbox.children().get(0);
        UiNode checkboxHostLabel = checkbox.children().get(1);
        assertEquals(2, checkbox.children().size());
        assertSame(content, ((HostTextNode) checkboxHostLabel).text());
        assertThrows(IllegalStateException.class, () -> checkbox.add(Ui.text("not allowed")));
        checkbox.label("agree");
        assertEquals(2, checkbox.children().size());
        assertSame(box, checkbox.children().get(0));
        assertEquals("agree", ((TextNode) checkbox.children().get(1)).text());
        assertNull(checkboxHostLabel.parent());

        assertThrows(NullPointerException.class, () -> Ui.button((HostText) null));
        assertThrows(NullPointerException.class, () -> Ui.checkbox((HostText) null));
    }

    @Test
    void stringLabelReplacesMountedHostLabel() {
        HostText content = new HostText() {
            @Override public Size measure(float maxWidth, boolean wrap) { return new Size(8, 8); }
            @Override public void paint(PaintContext context, UiRect bounds, boolean wrap, TextHorizontalAlign align) { }
        };
        Button button = Ui.button(content);
        try (UiRuntime runtime = new UiRuntime(scope -> button, () -> text -> new Size(text.length(), 8), 40, 20)) {
            runtime.render(new EmptyCanvas(), -1, -1);
            button.label("go");
            runtime.render(new EmptyCanvas(), -1, -1);
            assertEquals(1, button.children().size());
            assertEquals("go", ((TextNode) button.children().get(0)).text());
        }

        Checkbox checkbox = Ui.checkbox(content);
        try (UiRuntime runtime = new UiRuntime(scope -> checkbox, () -> text -> new Size(text.length(), 8), 40, 20)) {
            runtime.render(new EmptyCanvas(), -1, -1);
            checkbox.label("agree");
            runtime.render(new EmptyCanvas(), -1, -1);
            assertEquals(2, checkbox.children().size());
            assertEquals("agree", ((TextNode) checkbox.children().get(1)).text());
        }
    }

    @Test
    void canvasCanBeUnwrappedToItsBackendType() {
        BackendCanvas canvas = new BackendCanvas();
        assertSame(canvas, canvas.unwrap(BackendCanvas.class));
        assertSame(canvas, canvas.unwrap(PaintCanvas.class));
        assertNull(canvas.unwrap(String.class));
    }

    private static final class TestHost implements UiHost {
        private final UiTheme theme;
        private TestHost(UiTheme theme) { this.theme = theme; }
        @Override public TextMeasurer textMeasurer() { return text -> new Size(text.length(), 8); }
        @Override public long nanoTime() { return 1234L; }
        @Override public UiTheme theme() { return theme; }
    }

    private static class EmptyCanvas implements PaintCanvas {
        @Override public void fillRect(int left, int top, int right, int bottom, int argb) { }
        @Override public void drawText(String text, int x, int y, int argb, boolean shadow) { }
        @Override public void pushClip(int left, int top, int right, int bottom) { }
        @Override public void popClip() { }
    }

    private static final class BackendCanvas extends EmptyCanvas { }
}
