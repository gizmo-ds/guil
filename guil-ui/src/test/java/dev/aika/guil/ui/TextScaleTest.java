package dev.aika.guil.ui;

import dev.aika.guil.Align;
import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TextScaleTest {
    private static final TextMeasurer TEN_PER_CHAR = text -> new Size(text.length() * 10f, 8f);
    private static final TextMeasurer ONE_PER_CHAR = text -> new Size(text.length(), 8f);

    @Test
    void unitScaleKeepsLegacyPaintingAndNeedsNoTransforms() {
        TextNode node = Ui.multilineText("abc\nd").align(TextHorizontalAlign.CENTER)
            .style(style -> style.width(10).height(16));
        try (UiRuntime runtime = new UiRuntime(scope -> node, host(ONE_PER_CHAR), 10, 16)) {
            TransformCanvas canvas = new TransformCanvas();
            runtime.render(canvas);
            assertEquals(1.0f, node.scale());
            assertEquals(List.of("abc", "d"), canvas.texts);
            assertEquals(0, canvas.transformDepth);
            // A canvas that does not advertise transform support still paints unit-scale text.
            runtime.render(new EmptyCanvas());
        }
    }

    @Test
    void scaledTextDrivesRowSiblingPosition() {
        assertRowMetrics(0.5f, 15, 4);
        assertRowMetrics(2.0f, 60, 16);
    }

    private static void assertRowMetrics(float scale, int width, int height) {
        TextNode text = Ui.text("abc").scale(scale);
        UiNode sibling = Ui.text("x");
        UiNode root = Ui.row(text, sibling).style(style -> style.alignItems(Align.START));
        try (UiRuntime runtime = new UiRuntime(scope -> root, host(TEN_PER_CHAR), width + 40, height + 20)) {
            runtime.render(new TransformCanvas());
            assertEquals(width, text.bounds().width());
            assertEquals(height, text.bounds().height());
            assertEquals(width, sibling.bounds().left());
        }
    }

    @Test
    void scaleChangeInvalidatesMeasureAndRelayouts() {
        AtomicInteger measurements = new AtomicInteger();
        TextMeasurer measurer = text -> {
            measurements.incrementAndGet();
            return new Size(text.length() * 10f, 8f);
        };
        TextNode node = Ui.multilineText("abcd").style(style -> style.width(20));
        UiNode sibling = Ui.text("x");
        UiNode root = Ui.column(node, sibling);
        try (UiRuntime runtime = new UiRuntime(scope -> root, host(measurer), 20, 40)) {
            TransformCanvas canvas = new TransformCanvas();
            runtime.render(canvas);
            assertEquals(16, node.bounds().height());
            assertEquals(16, sibling.bounds().top());
            int before = measurements.get();

            node.scale(0.5f);
            runtime.render(canvas);
            assertEquals(4, node.bounds().height());
            assertEquals(4, sibling.bounds().top());
            assertTrue(measurements.get() > before, "scale changes must invalidate text metrics");

            node.scale(1.0f);
            runtime.render(canvas);
            assertEquals(16, node.bounds().height());
        }
    }

    @Test
    void scaledWrappingDividesAvailableWidthBeforeWrapping() {
        TextNode shrunk = Ui.multilineText("abcd").scale(0.5f).style(style -> style.width(20));
        try (UiRuntime runtime = new UiRuntime(scope -> shrunk, host(TEN_PER_CHAR), 20, 40)) {
            TransformCanvas canvas = new TransformCanvas();
            runtime.render(canvas);
            assertEquals(List.of("abcd"), canvas.texts);
            assertEquals(4, shrunk.bounds().height());
        }

        TextNode grown = Ui.multilineText("abcd").scale(2.0f).style(style -> style.width(20));
        try (UiRuntime runtime = new UiRuntime(scope -> grown, host(TEN_PER_CHAR), 20, 80)) {
            TransformCanvas canvas = new TransformCanvas();
            runtime.render(canvas);
            assertEquals(List.of("a", "b", "c", "d"), canvas.texts);
            assertEquals(64, grown.bounds().height());
        }
    }

    @Test
    void scaledTextPaintsFromContentOriginAndPreservesStyleInsets() {
        TextNode node = Ui.text("ab").scale(0.5f)
            .style(style -> style.padding(2, 3, 4, 5).border(1));
        try (UiRuntime runtime = new UiRuntime(scope -> node, host(TEN_PER_CHAR), 40, 40)) {
            TransformCanvas canvas = new TransformCanvas();
            runtime.render(canvas);
            assertEquals(new UiRect(0, 0, 20, 12), node.bounds());
            assertEquals(new UiRect(6, 3, 16, 7), node.contentBounds());
            assertEquals(List.of(), canvas.clips);
            assertEquals(0.5, canvas.glyphs.get(0)[2], 1e-9);
            assertEquals(6.0, canvas.glyphs.get(0)[0], 1e-9);
            assertEquals(3.0, canvas.glyphs.get(0)[1], 1e-9);
            assertEquals(0, canvas.transformDepth);
        }
    }

    @Test
    void scaledOverflowClipsInLayoutSpace() {
        TextNode node = Ui.text("abcdef").scale(0.5f).style(style -> style.width(4).height(8));
        try (UiRuntime runtime = new UiRuntime(scope -> node, host(TEN_PER_CHAR), 4, 8)) {
            TransformCanvas canvas = new TransformCanvas();
            runtime.render(canvas);
            assertEquals(List.of(new UiRect(0, 0, 4, 8)), canvas.clips);
            assertEquals(0, canvas.clipDepth);
        }
    }

    @Test
    void scaledTextComposesWithNodeVisualTransform() {
        UiNode node = Ui.text("ab").scale(0.5f).visual(visual -> visual.scale(1.5));
        try (UiRuntime runtime = new UiRuntime(scope -> node, host(TEN_PER_CHAR), 40, 40)) {
            TransformCanvas canvas = new TransformCanvas();
            runtime.render(canvas);
            assertEquals(0.75, canvas.glyphs.get(0)[2], 1e-9);
            assertEquals(-2.5, canvas.glyphs.get(0)[0], 1e-9);
            assertEquals(-1.0, canvas.glyphs.get(0)[1], 1e-9);
            assertEquals(new UiRect(-1, -1, 13, 5), canvas.clips.get(canvas.clips.size() - 1));
            assertEquals(0, canvas.transformDepth);
        }
    }

    @Test
    void scaledTextComposesWithTransformedAncestor() {
        TextNode text = Ui.text("ab").scale(0.5f);
        UiNode root = Ui.column(Ui.spacer(10), text)
            .style(style -> style.width(40).height(40).alignItems(Align.START))
            .visual(visual -> visual.scale(1.5));
        try (UiRuntime runtime = new UiRuntime(scope -> root, host(TEN_PER_CHAR), 40, 40)) {
            TransformCanvas canvas = new TransformCanvas();
            runtime.render(canvas);
            assertEquals(0.75, canvas.glyphs.get(0)[2], 1e-9);
            assertEquals(-10.0, canvas.glyphs.get(0)[0], 1e-9);
            assertEquals(5.0, canvas.glyphs.get(0)[1], 1e-9);
            assertEquals(new UiRect(-1, 5, 5, 11), canvas.clips.get(canvas.clips.size() - 1));
        }
    }

    @Test
    void scaledAlignmentUsesScaledContentWidth() {
        TextNode node = Ui.text("ab").align(TextHorizontalAlign.END).scale(0.5f)
            .style(style -> style.width(20));
        try (UiRuntime runtime = new UiRuntime(scope -> node, host(TEN_PER_CHAR), 20, 20)) {
            TransformCanvas canvas = new TransformCanvas();
            runtime.render(canvas);
            assertEquals(10.0, canvas.glyphs.get(0)[0], 1e-9);
            assertEquals(0.5, canvas.glyphs.get(0)[2], 1e-9);
        }
    }

    @Test
    void scaledRichTextKeepsSpanBoundaries() {
        TextNode node = Ui.richText(RichText.builder()
                .append(TextSpan.of("ab"))
                .append(TextSpan.of("cd").withBold(true))
                .build())
            .scale(0.5f);
        try (UiRuntime runtime = new UiRuntime(scope -> node, host(TEN_PER_CHAR), 40, 20)) {
            TransformCanvas canvas = new TransformCanvas();
            runtime.render(canvas);
            assertEquals(List.of("ab", "cd"), canvas.texts);
            assertEquals(0.0, canvas.glyphs.get(0)[0], 1e-9);
            assertEquals(10.0, canvas.glyphs.get(1)[0], 1e-9);
            assertEquals(0.5, canvas.glyphs.get(1)[2], 1e-9);
        }
    }

    @Test
    void reactiveTextRetainsTextScale() {
        AtomicReference<State<Integer>> state = new AtomicReference<>();
        AtomicReference<TextNode> node = new AtomicReference<>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            State<Integer> count = scope.state(1);
            state.set(count);
            TextNode text = Ui.text(count, value -> "a".repeat(value)).scale(2.0f);
            node.set(text);
            return text;
        }, host(TEN_PER_CHAR), 80, 40)) {
            TransformCanvas canvas = new TransformCanvas();
            runtime.render(canvas);
            assertEquals(2.0f, node.get().scale());
            assertEquals(20, node.get().bounds().width());

            state.get().set(2);
            runtime.render(canvas);
            assertEquals(2.0f, node.get().scale(), "reactive text changes must retain the text scale");
            assertEquals(40, node.get().bounds().width());
        }
    }

    @Test
    void scaleValidationRejectsNonPositiveAndNonFiniteValues() {
        TextNode text = Ui.text("x");
        HostTextNode hostText = Ui.hostText(fixedHostText(10, 8));
        float[] invalid = {0.0f, -0.5f, Float.NaN, Float.POSITIVE_INFINITY,
            Float.NEGATIVE_INFINITY, (float) Double.MAX_VALUE};
        for (float value : invalid) {
            assertThrows(IllegalArgumentException.class, () -> text.scale(value));
            assertThrows(IllegalArgumentException.class, () -> hostText.scale(value));
        }
        assertEquals(1.0f, text.scale());
        assertEquals(1.0f, hostText.scale());

        text.scale(0.75f);
        hostText.scale(2);
        assertEquals(0.75f, text.scale());
        assertEquals(2.0f, hostText.scale());
    }

    @Test
    void scaledTextRequiresTransformCapableCanvas() {
        TextNode text = Ui.text("ab").scale(2.0f);
        try (UiRuntime runtime = new UiRuntime(scope -> text, host(TEN_PER_CHAR), 40, 40)) {
            IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> runtime.render(new EmptyCanvas()));
            assertTrue(error.getMessage().contains("supportsTransforms"));
        }

        HostTextNode hostText = Ui.hostText(fixedHostText(10, 8)).scale(2.0f);
        try (UiRuntime runtime = new UiRuntime(scope -> hostText, host(TEN_PER_CHAR), 40, 40)) {
            assertThrows(IllegalStateException.class, () -> runtime.render(new EmptyCanvas()));
        }
    }

    @Test
    void scaledHostTextMeasuresAndPaintsInTextSpace() {
        AtomicReference<Float> measuredWidth = new AtomicReference<>();
        AtomicReference<UiRect> paintedBounds = new AtomicReference<>();
        AtomicReference<PaintContext> paintedContext = new AtomicReference<>();
        AtomicReference<TransformCanvas> unwrapped = new AtomicReference<>();
        HostText content = new HostText() {
            @Override public Size measure(float maxWidth, boolean wrap) {
                measuredWidth.set(maxWidth);
                return new Size(40, 8);
            }
            @Override public void paint(PaintContext context, UiRect bounds, boolean wrap, TextHorizontalAlign align) {
                paintedBounds.set(bounds);
                paintedContext.set(context);
                TransformCanvas canvas = context.canvas().unwrap(TransformCanvas.class);
                unwrapped.set(canvas);
                context.canvas().pushClip(bounds.left(), bounds.top(), bounds.right(), bounds.bottom());
                context.canvas().drawText("native", bounds.left(), bounds.top(), context.textColor());
                context.canvas().popClip();
            }
        };
        HostTextNode node = Ui.hostText(content).wrap(true).scale(0.5f)
            .style(style -> style.width(20));

        try (UiRuntime runtime = new UiRuntime(scope -> node, host(TEN_PER_CHAR), 20, 20)) {
            TransformCanvas canvas = new TransformCanvas();
            runtime.render(canvas);
            assertEquals(40f, measuredWidth.get().floatValue());
            assertEquals(new UiRect(0, 0, 20, 4), node.bounds());
            assertEquals(new UiRect(0, 0, 40, 8), paintedBounds.get());
            assertEquals(new UiRect(0, 0, 40, 8), paintedContext.get().bounds());
            assertEquals(new UiRect(0, 0, 40, 8), paintedContext.get().visibleBounds());
            assertSame(canvas, unwrapped.get());
            assertEquals(List.of(new UiRect(0, 0, 20, 4), new UiRect(0, 0, 20, 4)), canvas.clips);
            assertEquals(0.5, canvas.glyphs.get(0)[2], 1e-9);
            assertEquals(0.0, canvas.glyphs.get(0)[0], 1e-9);
            assertEquals(0, canvas.clipDepth);
        }
    }

    @Test
    void wrappedHostTextPaintsWithinTheMeasuredFractionalWidth() {
        AtomicReference<Float> measuredWidth = new AtomicReference<>();
        AtomicInteger paintedWidth = new AtomicInteger();
        HostText content = new HostText() {
            @Override public Size measure(float maxWidth, boolean wrap) {
                measuredWidth.set(maxWidth);
                return new Size(13, 8);
            }
            @Override public void paint(PaintContext context, UiRect bounds, boolean wrap, TextHorizontalAlign align) {
                paintedWidth.set(bounds.width());
            }
        };
        HostTextNode node = Ui.hostText(content).wrap(true).scale(1.5f).style(style -> style.width(20));
        try (UiRuntime runtime = new UiRuntime(scope -> node, host(TEN_PER_CHAR), 20, 20)) {
            runtime.render(new TransformCanvas());
            assertEquals(20f / 1.5f, measuredWidth.get().floatValue());
            assertEquals(13, paintedWidth.get());
        }
    }

    @Test
    void reactiveHostTextRetainsScale() {
        AtomicReference<State<String>> state = new AtomicReference<>();
        AtomicReference<HostTextNode> node = new AtomicReference<>();
        HostText one = fixedHostText(40, 8);
        HostText two = fixedHostText(40, 16);
        try (UiRuntime runtime = new UiRuntime(scope -> {
            State<String> value = scope.state("one");
            state.set(value);
            HostTextNode hostText = Ui.hostText(value, current -> current.equals("one") ? one : two)
                .wrap(true).scale(0.5f).style(style -> style.width(20));
            node.set(hostText);
            return hostText;
        }, host(TEN_PER_CHAR), 20, 40)) {
            TransformCanvas canvas = new TransformCanvas();
            runtime.render(canvas);
            assertEquals(0.5f, node.get().scale());
            assertEquals(4, node.get().bounds().height());

            state.get().set("two");
            runtime.invalidateTextMetrics();
            runtime.render(canvas);
            assertEquals(0.5f, node.get().scale(), "reactive host text must retain the text scale");
            assertEquals(8, node.get().bounds().height());
        }
    }

    private static HostText fixedHostText(float width, float height) {
        return new HostText() {
            @Override public Size measure(float maxWidth, boolean wrap) { return new Size(width, height); }
            @Override public void paint(PaintContext context, UiRect bounds, boolean wrap, TextHorizontalAlign align) { }
        };
    }

    private static UiHost host(TextMeasurer measurer) {
        return () -> measurer;
    }

    private static final class TransformCanvas implements PaintCanvas {
        final List<String> texts = new ArrayList<>();
        final List<double[]> glyphs = new ArrayList<>();
        final List<UiRect> clips = new ArrayList<>();
        private final Deque<double[]> transforms = new ArrayDeque<>();
        private double translateX;
        private double translateY;
        private double effectiveScale = 1.0;
        int clipDepth;
        int transformDepth;

        @Override public boolean supportsTransforms() { return true; }

        @Override public void pushTransform(double translateX, double translateY, double scale, double opacity) {
            transforms.push(new double[]{this.translateX, this.translateY, this.effectiveScale});
            this.translateX += this.effectiveScale * translateX;
            this.translateY += this.effectiveScale * translateY;
            this.effectiveScale *= scale;
            transformDepth++;
        }

        @Override public void popTransform() {
            double[] previous = transforms.pop();
            translateX = previous[0];
            translateY = previous[1];
            effectiveScale = previous[2];
            transformDepth--;
        }

        @Override public void drawText(String text, int x, int y, int argb, boolean shadow) {
            texts.add(text);
            glyphs.add(new double[]{translateX + effectiveScale * x, translateY + effectiveScale * y, effectiveScale});
        }

        @Override public void fillRect(int left, int top, int right, int bottom, int argb) { }

        @Override public void pushClip(int left, int top, int right, int bottom) {
            clips.add(new UiRect(left, top, right, bottom));
            clipDepth++;
        }

        @Override public void popClip() { clipDepth--; }
    }

    private static final class EmptyCanvas implements PaintCanvas {
        @Override public void fillRect(int left, int top, int right, int bottom, int argb) { }
        @Override public void drawText(String text, int x, int y, int argb, boolean shadow) { }
        @Override public void pushClip(int left, int top, int right, int bottom) { }
        @Override public void popClip() { }
    }
}
