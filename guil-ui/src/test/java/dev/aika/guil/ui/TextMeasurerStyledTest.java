package dev.aika.guil.ui;

import dev.aika.guil.AvailableSpace;
import dev.aika.guil.MeasureInput;
import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicReference;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalDouble;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TextMeasurerStyledTest {
    private static Size measure(TextNode node, AvailableSpace width) {
        return node.layout.measure().measure(new MeasureInput(OptionalDouble.empty(), OptionalDouble.empty(),
            width, AvailableSpace.maxContent()));
    }

    @Test
    void intrinsicProbesPreserveWrappedLinesAndRefreshAfterInvalidation() {
        RecordingHost host = new RecordingHost();
        TextNode node = Ui.multilineText("abcd").style(s -> s.size(2, 16));
        try (UiRuntime runtime = new UiRuntime(scope -> node, host, 20, 20)) {
            runtime.invalidateTextMetrics();
            assertEquals(new Size(2, 16), measure(node, AvailableSpace.available(2)));
            assertEquals(new Size(4, 8), measure(node, AvailableSpace.maxContent()));
            int calls = host.measurements.get();
            assertEquals(new Size(2, 16), measure(node, AvailableSpace.available(2)));
            assertEquals(new Size(4, 8), measure(node, AvailableSpace.minContent()));
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas);
            assertEquals(List.of("ab", "cd"), canvas.texts);
            assertEquals(calls, host.measurements.get());

            runtime.invalidateTextMetrics();
            measure(node, AvailableSpace.maxContent());
            assertTrue(host.measurements.get() > calls);
            node.richText(RichText.builder().append(TextSpan.of("abcd").withBold(true)).build());
            assertEquals(new Size(8, 8), measure(node, AvailableSpace.maxContent()));
            node.scale(2);
            assertEquals(new Size(16, 16), measure(node, AvailableSpace.maxContent()));
        }
    }

    @Test
    void failedWrapDoesNotAssociateTheNewWidthWithOldLines() {
        TextMeasurer measurer = new TextMeasurer() {
            boolean fail = true;
            @Override public Size measure(String text) { return new Size(text.length(), 8); }
            @Override public List<String> wrapLines(String text, float width) {
                if (width == 2 && fail) {
                    fail = false;
                    throw new IllegalStateException("wrap failed");
                }
                return TextMeasurer.super.wrapLines(text, width);
            }
        };
        TextNode node = Ui.multilineText("abcd").style(s -> s.size(4, 16));
        try (UiRuntime runtime = new UiRuntime(scope -> node, () -> measurer, 20, 20)) {
            assertEquals(new Size(4, 8), measure(node, AvailableSpace.available(4)));
            assertThrows(IllegalStateException.class, () -> measure(node, AvailableSpace.available(2)));
            assertEquals(new Size(2, 16), measure(node, AvailableSpace.available(2)));
        }
    }

    @Test
    void styledMeasurementDefaultsToFunctionalPlainMeasurement() {
        TextMeasurer measurer = text -> new Size(text.codePointCount(0, text.length()), 9);

        assertEquals(new Size(3, 9), measurer.measure(new TextSpan("abc", null, true, false, false, false)));
    }

    @Test
    void implementationsCanAccountForSpanStyle() {
        AtomicReference<TextSpan> measuredSpan = new AtomicReference<>();
        TextMeasurer measurer = new TextMeasurer() {
            @Override public Size measure(String text) { return new Size(text.length(), 10); }
            @Override public Size measure(TextSpan span) {
                measuredSpan.set(span);
                return new Size(span.text().length() * (span.bold() ? 2 : 1), 10);
            }
        };
        TextSpan bold = TextSpan.of("wide").withBold(true);

        assertEquals(new Size(8, 10), measurer.measure(bold));
        assertEquals(bold, measuredSpan.get());
    }

    @Test
    void textNodeCachesStyledWrappingAndClipsPaintBeyondItsBounds() {
        RecordingHost host = new RecordingHost();
        TextNode node = Ui.richText(RichText.builder().append(TextSpan.of("abcd").withBold(true)).build())
            .wrap(true).style(style -> style.width(4).height(8));
        try (UiRuntime runtime = new UiRuntime(scope -> node, host, 20, 20)) {
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas, -1, -1);
            int firstCount = host.measurements.get();
            assertEquals(List.of("ab", "cd"), canvas.texts);
            assertEquals(1, canvas.clips.size(), "two painted lines exceed the node's 8px height");
            assertEquals(0, canvas.clipDepth);

            canvas.clear();
            runtime.render(canvas, -1, -1);
            assertEquals(firstCount, host.measurements.get(), "unchanged render should reuse line measurements");
            assertEquals(1, canvas.clips.size());
            assertEquals(0, canvas.clipDepth);

            runtime.invalidateTextMetrics();
            runtime.render(canvas, -1, -1);
            assertTrue(host.measurements.get() > firstCount, "host metric invalidation must clear cached geometry");
            assertEquals(0, canvas.clipDepth);
        }
    }

    @Test
    void multilineHeightFollowsPaintedLineSpacingWithoutClippingTheLastLine() {
        TextMeasurer measurer = new TextMeasurer() {
            @Override public Size measure(String text) { return new Size(text.length() * 5, 8); }
            @Override public float lineHeight() { return 12; }
        };
        TextNode node = Ui.multilineText("a").style(s -> s.width(30));
        try (UiRuntime runtime = new UiRuntime(scope -> node, () -> measurer, 60, 40)) {
            runtime.layout();
            assertEquals(8, node.bounds().height());
            assertEquals(-1, node.spanIndexAt(1, 8));

            node.text("a\nb");
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas, -1, -1);
            assertEquals(24, node.bounds().height());
            assertTrue(canvas.clips.isEmpty());
            assertEquals(0, node.spanIndexAt(1, 23));
        }
    }

    @Test
    void singleLineOverflowIsClippedEvenWhenVisibleBoundsEqualNodeBounds() {
        RecordingHost host = new RecordingHost();
        TextNode node = Ui.text("long text").style(style -> style.width(4).height(8));
        try (UiRuntime runtime = new UiRuntime(scope -> node, host, 20, 20)) {
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas, -1, -1);
            assertEquals(1, canvas.clips.size());
            assertEquals(new UiRect(0, 0, 4, 8), node.bounds());
            assertEquals(0, canvas.clipDepth);
        }
    }

    @Test
    void plainWrappingKeepsHostWrapLinesOverride() {
        AtomicInteger calls = new AtomicInteger();
        TextMeasurer measurer = new TextMeasurer() {
            @Override public Size measure(String text) { return new Size(text.length(), 8); }
            @Override public List<String> wrapLines(String text, float maxWidth) {
                calls.incrementAndGet();
                return List.of("host-line");
            }
        };
        TextNode node = Ui.multilineText("input").style(style -> style.width(5).height(20));
        try (UiRuntime runtime = new UiRuntime(scope -> node, () -> measurer, 20, 20)) {
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas, -1, -1);
            assertEquals(List.of("host-line"), canvas.texts);
            assertTrue(calls.get() >= 1, "the host wrapLines override must participate in measurement or painting");
        }
    }

    @Test
    void singleStyledSpanUsesHostStyledWrapOverrideDuringLayoutAndPaint() {
        AtomicReference<TextSpan> wrappedSpan = new AtomicReference<>();
        AtomicReference<Float> wrappedWidth = new AtomicReference<>();
        AtomicInteger styledMeasurements = new AtomicInteger();
        TextMeasurer measurer = new TextMeasurer() {
            @Override public Size measure(String text) { return new Size(text.length(), 8); }
            @Override public Size measure(TextSpan span) {
                styledMeasurements.incrementAndGet();
                return new Size(span.text().length() * 2f, 8);
            }
            @Override public List<String> wrapLines(String text, float maxWidth) {
                return List.of("plain-host-path");
            }
            @Override public List<String> wrapLines(TextSpan span, float maxWidth) {
                wrappedSpan.set(span);
                wrappedWidth.set(maxWidth);
                return List.of("styled", "host");
            }
        };
        TextSpan source = TextSpan.of("original").withBold(true);
        TextNode node = Ui.richText(RichText.builder().append(source).build())
            .wrap(true).style(style -> style.width(4).height(20));

        try (UiRuntime runtime = new UiRuntime(scope -> node, () -> measurer, 20, 20)) {
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas, -1, -1);

            assertEquals(source, wrappedSpan.get());
            assertEquals(4f, wrappedWidth.get());
            assertEquals(List.of("styled", "host"), canvas.texts);
            assertTrue(styledMeasurements.get() > 0, "layout must measure the returned styled lines");
            assertEquals(4, node.bounds().width());
        }
    }

    @Test
    void styledDefaultWrappingExactlyMatchesPlainWhitespaceBreaks() {
        TextMeasurer measurer = new TextMeasurer() {
            @Override public Size measure(String text) {
                return new Size(text.codePointCount(0, text.length()), 8);
            }
            @Override public Size measure(TextSpan span) {
                return measure(span.text());
            }
        };
        List<String> samples = List.of(
            "one  two three",
            "  leading",
            "    ",
            "\t\talpha beta",
            "alpha \t beta",
            "a\n  b\t c"
        );
        float[] widths = { -1f, 0f, 1f, 2f, 3f, 5f, Float.POSITIVE_INFINITY };

        for (String sample : samples) {
            for (float width : widths) {
                assertEquals(measurer.wrapLines(sample, width),
                    measurer.wrapLines(TextSpan.of(sample).withBold(true), width),
                    "styled and plain output differ for " + sample + " at width " + width);
            }
        }
    }

    @Test
    void textHorizontalAlignmentOffsetsEachPaintedLine() {
        assertEquals(List.of(0, 0), paintedLineX(TextHorizontalAlign.START));
        assertEquals(List.of(3, 4), paintedLineX(TextHorizontalAlign.CENTER));
        assertEquals(List.of(7, 9), paintedLineX(TextHorizontalAlign.END));
    }

    private static List<Integer> paintedLineX(TextHorizontalAlign align) {
        TextNode node = Ui.multilineText("abc\nd").align(align).style(style -> style.width(10).height(16));
        List<Integer> xPositions = new ArrayList<>();
        PaintCanvas canvas = new PaintCanvas() {
            @Override public void fillRect(int left, int top, int right, int bottom, int argb) { }
            @Override public void drawText(String text, int x, int y, int argb, boolean shadow) { xPositions.add(x); }
            @Override public void pushClip(int left, int top, int right, int bottom) { }
            @Override public void popClip() { }
        };
        try (UiRuntime runtime = new UiRuntime(scope -> node,
            () -> text -> new Size(text.codePointCount(0, text.length()), 8), 10, 16)) {
            runtime.render(canvas, -1, -1);
        }
        return xPositions;
    }

    @Test
    void richWrappingPreservesSpacesAcrossPaintedLines() {
        TextNode node = Ui.richText(RichText.builder()
                .append(TextSpan.of("abc "))
                .append(TextSpan.of("def").withBold(true))
                .build())
            .wrap(true).style(style -> style.width(3).height(24));
        try (UiRuntime runtime = new UiRuntime(scope -> node, () -> text -> new Size(text.length(), 8), 20, 24)) {
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas, -1, -1);
            assertEquals("abc def", String.join("", canvas.texts));
        }
    }

    @Test
    void plainAndStyledLongTokenWrappingMeasureOnlyBoundedPrefixes() {
        AtomicLong plainUnits = new AtomicLong();
        TextMeasurer plainMeasurer = text -> {
            plainUnits.addAndGet(text.length());
            return new Size(text.codePointCount(0, text.length()), 8);
        };
        List<String> plainLines = plainMeasurer.wrapLines("a".repeat(4096), 4);
        assertEquals(1024, plainLines.size());
        assertTrue(plainUnits.get() < 150_000, "plain fit must not rescan the remaining suffix on every line");

        String supplementary = "😀".repeat(2048);
        List<String> unicodeLines = plainMeasurer.wrapLines(supplementary, 2);
        assertTrue(unicodeLines.stream().allMatch(TextMeasurerStyledTest::hasPairedSurrogates));

        CountingStyledHost host = new CountingStyledHost();
        TextNode node = Ui.richText(RichText.builder().append(TextSpan.of("a".repeat(4096)).withBold(true)).build())
            .wrap(true).style(style -> style.width(4).height(20_000));
        try (UiRuntime runtime = new UiRuntime(scope -> node, host, 4, 20_000)) {
            runtime.render(new RecordingCanvas(), -1, -1);
            assertTrue(host.measuredUnits.get() < 150_000,
                "styled fit must measure bounded prefixes instead of copying each remaining suffix");
        }
    }

    private static boolean hasPairedSurrogates(String text) {
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (Character.isHighSurrogate(ch)) {
                if (i + 1 >= text.length() || !Character.isLowSurrogate(text.charAt(++i))) return false;
            } else if (Character.isLowSurrogate(ch)) return false;
        }
        return true;
    }

    private static final class CountingStyledHost implements UiHost {
        final AtomicLong measuredUnits = new AtomicLong();
        @Override public TextMeasurer textMeasurer() {
            return new TextMeasurer() {
                @Override public Size measure(String text) {
                    measuredUnits.addAndGet(text.length());
                    return new Size(text.codePointCount(0, text.length()), 8);
                }
                @Override public Size measure(TextSpan span) {
                    measuredUnits.addAndGet(span.text().length());
                    return new Size(span.text().codePointCount(0, span.text().length()) * (span.bold() ? 2 : 1), 8);
                }
            };
        }
    }

    private static final class RecordingHost implements UiHost {
        final AtomicInteger measurements = new AtomicInteger();
        @Override public TextMeasurer textMeasurer() {
            return new TextMeasurer() {
                @Override public Size measure(String text) {
                    measurements.incrementAndGet();
                    return new Size(text.codePointCount(0, text.length()), 8);
                }
                @Override public Size measure(TextSpan span) {
                    measurements.incrementAndGet();
                    float width = span.text().codePointCount(0, span.text().length()) * (span.bold() ? 2 : 1);
                    return new Size(width, 8);
                }
            };
        }
    }

    private static final class RecordingCanvas implements PaintCanvas {
        final List<String> texts = new ArrayList<>();
        final List<UiRect> clips = new ArrayList<>();
        int clipDepth;
        @Override public void fillRect(int left, int top, int right, int bottom, int argb) { }
        @Override public void drawText(String text, int x, int y, int argb, boolean shadow) { texts.add(text); }
        @Override public void drawSpan(TextSpan span, int x, int y, int fallbackArgb, boolean shadow) { texts.add(span.text()); }
        @Override public void pushClip(int left, int top, int right, int bottom) {
            clips.add(new UiRect(left, top, right, bottom)); clipDepth++;
        }
        @Override public void popClip() { clipDepth--; }
        void clear() { texts.clear(); clips.clear(); }
    }
}
