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
import static org.junit.jupiter.api.Assertions.assertTrue;

class HostTextNodeTest {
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
    void textShadowFlowsToPaintAndLegacyPaintContextDefaultsNewComponents() {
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

        PaintContext legacy = new PaintContext(new EmptyCanvas(), node, UiRect.EMPTY, UiRect.EMPTY,
            false, false, false, false, 0, 0, 0xFFFFFFFF, theme);
        assertTrue(legacy.textShadow());
        assertEquals(0L, legacy.nanoTime());
        assertSame(theme, legacy.theme());

        PaintContext defaults = new PaintContext(new EmptyCanvas(), node, UiRect.EMPTY, UiRect.EMPTY,
            false, false, false, false, 0, 0, 0xFFFFFFFF, UiTheme.DEFAULT);
        assertFalse(defaults.textShadow());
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
            root.setChildren(node);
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
        @Override public void drawText(String text, int x, int y, int argb) { }
        @Override public void pushClip(int left, int top, int right, int bottom) { }
        @Override public void popClip() { }
    }

    private static final class BackendCanvas extends EmptyCanvas { }
}
