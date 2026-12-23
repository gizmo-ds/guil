package dev.aika.guil.ui;

import dev.aika.guil.Direction;
import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import static dev.aika.guil.ui.CursorShape.*;
import static org.junit.jupiter.api.Assertions.*;

class TextNodeSpanHitTest {
    private static final UiHost HOST = () -> text -> new Size(text.codePointCount(0, text.length()) * 5, 10);

    @Test
    void inlineEmptyRunsKeepTheirIndicesAndSourceStylesAcrossWrappingAndReplacement() {
        TextSpan empty = TextSpan.of("").withItalic(true);
        TextSpan word = TextSpan.of("abcd").withUnderline(true);
        InlineContent source = InlineContent.builder().append(empty).open("link").append(word).close().build();
        TextNode node = Ui.inlineText(source).wrap(true).style(s -> s.width(10));
        try (var runtime = new UiRuntime(scope -> node, HOST, 40, 40)) {
            runtime.layout();
            assertEquals(1, node.runIndexAt(1, 5));
            assertEquals(1, node.runIndexAt(1, 15));
            assertEquals("abcd", node.text());
            assertEquals(RichText.of(empty, word), node.richText());

            node.inlineContent(InlineContent.builder().append(empty).build());
            runtime.layout();
            assertEquals(-1, node.runIndexAt(1, 5));
            assertEquals("", node.text());
            assertEquals(RichText.of(empty), node.richText());
            node.text("");
            assertNull(node.inlineContent());
            assertTrue(node.richText().spans().isEmpty());
        }
    }

    @Test
    void settingEqualPlainTextStillClearsRunStyleAndBoundaries() {
        TextNode node = Ui.richText(RichText.of(TextSpan.of("ab").withBold(true)));
        assertEquals(RichText.plain("ab"), node.text("ab").richText());
        node.richText(RichText.of(TextSpan.of("a"), TextSpan.of("b")));
        assertEquals(RichText.plain("ab"), node.text("ab").richText());
        node.richText(RichText.of(TextSpan.of("")));
        assertTrue(node.text("").richText().spans().isEmpty());
    }

    @Test
    void hitsUnwrappedSpansRespectsPaddingAlignmentAndGuardsInvalidQueries() {
        TextNode detached = Ui.richText(RichText.of(TextSpan.of("ab"), TextSpan.of("cd")));
        assertEquals(-1, detached.runIndexAt(1, 1));

        TextNode node = Ui.richText(RichText.of(TextSpan.of("ab"), TextSpan.of(""), TextSpan.of("cd")))
            .style(s -> s.size(48, 24).padding(4, 4));
        try (UiRuntime runtime = new UiRuntime(scope -> node, HOST, 60, 40)) {
            runtime.layout();
            // Content starts at (4, 4), width=40. "ab" is [4, 14), "cd" is [14, 24), y in [4, 14).
            assertEquals(-1, node.runIndexAt(3, 5));
            assertEquals(-1, node.runIndexAt(5, 3));
            assertEquals(0, node.runIndexAt(4, 4));
            assertEquals(0, node.runIndexAt(13.9, 13.9));
            assertEquals(2, node.runIndexAt(14, 4));
            assertEquals(2, node.runIndexAt(23.9, 13.9));
            assertEquals(-1, node.runIndexAt(24, 4));
            assertEquals(-1, node.runIndexAt(10, 14));
            assertEquals(-1, node.runIndexAt(Double.NaN, 5));

            node.align(TextHorizontalAlign.CENTER);
            // Offset = (40 - 20) / 2 = 10 -> "ab" is [14, 24), "cd" is [24, 34).
            assertEquals(-1, node.runIndexAt(13, 5));
            assertEquals(0, node.runIndexAt(14, 5));
            assertEquals(2, node.runIndexAt(24, 5));
            assertEquals(-1, node.runIndexAt(34, 5));

            node.align(TextHorizontalAlign.END);
            // Offset = 20 -> "ab" is [24, 34), "cd" is [34, 44).
            assertEquals(-1, node.runIndexAt(23, 5));
            assertEquals(0, node.runIndexAt(24, 5));
            assertEquals(2, node.runIndexAt(34, 5));
        }
    }

    @Test
    void mapsWrappedMultiLineSpansAndExplicitBreaksBackToOriginalSpanIndex() {
        // Width 40px (8 chars): line 0 = "Hi " (0, 15px) + "long" (1, 20px; trailing space dropped at wrap),
        // line 1 = "link" (1, 20px) + " ok" (2, 15px), line 2 = "" (empty), line 3 = "end" (2, 15px).
        TextNode node = Ui.richText(RichText.of(
            TextSpan.of("Hi "),
            TextSpan.colored("long link", 0xFF80CFFF),
            TextSpan.of(" ok\n\nend")
        )).wrap(true).style(s -> s.width(40));
        try (UiRuntime runtime = new UiRuntime(scope -> node, HOST, 60, 60)) {
            runtime.layout();
            // Line 0: y in [0, 10)
            assertEquals(0, node.runIndexAt(0, 5));
            assertEquals(0, node.runIndexAt(14, 5));
            assertEquals(1, node.runIndexAt(15, 5));
            assertEquals(1, node.runIndexAt(34, 5));
            assertEquals(-1, node.runIndexAt(35, 5));
            // Line 1: y in [10, 20)
            assertEquals(1, node.runIndexAt(0, 15));
            assertEquals(1, node.runIndexAt(19, 15));
            assertEquals(2, node.runIndexAt(20, 15));
            assertEquals(2, node.runIndexAt(34, 15));
            // Line 2 (empty): y in [20, 30)
            assertEquals(-1, node.runIndexAt(5, 25));
            // Line 3: y in [30, 40)
            assertEquals(2, node.runIndexAt(0, 35));
            assertEquals(2, node.runIndexAt(14, 35));
            assertEquals(-1, node.runIndexAt(15, 35));
            assertEquals(-1, node.runIndexAt(5, 40));
        }

        TextNode single = Ui.multilineText("ab\nc").style(s -> s.width(40));
        try (UiRuntime runtime = new UiRuntime(scope -> single, HOST, 60, 40)) {
            runtime.layout();
            assertEquals(0, single.runIndexAt(0, 5));
            assertEquals(-1, single.runIndexAt(10, 5));
            assertEquals(0, single.runIndexAt(4, 15));
            assertEquals(-1, single.runIndexAt(5, 15));
        }
    }

    @Test
    void fractionalLineHeightKeepsTheLastLineHittableToItsPaintedBottom() {
        UiHost host = () -> text -> new Size(text.length() * 5, 10.25f);
        TextNode node = Ui.richText(RichText.of(TextSpan.of("a\n"), TextSpan.of("b")))
            .wrap(true).scale(4).style(s -> s.size(40, 90));
        try (UiRuntime runtime = new UiRuntime(scope -> node, host, 60, 100)) {
            runtime.layout();
            // Line origins are 0 and 40 after scaling. The last line extends another 41px.
            assertEquals(0, node.runIndexAt(1, 39));
            assertEquals(1, node.runIndexAt(1, 40));
            assertEquals(1, node.runIndexAt(1, 80));
            assertEquals(-1, node.runIndexAt(1, 81));
        }
    }

    @Test
    void rtlOverflowIntoPaddingIsOutsideTheHitArea() {
        TextNode node = Ui.text("abcd").style(s -> s.direction(Direction.RTL).size(24, 24).padding(4, 4));
        try (UiRuntime runtime = new UiRuntime(scope -> node, HOST, 24, 24)) {
            runtime.layout();
            assertEquals(-1, node.runIndexAt(3, 5));
            assertEquals(0, node.runIndexAt(4, 5));
        }
    }

    @Test
    void tracksRtlMixedRunsScaledTextAndDynamicDirectionChanges() {
        RichText mixed = RichText.of(
            TextSpan.of("אב"),
            TextSpan.of("ab"),
            TextSpan.of("-"),
            TextSpan.of("12"),
            TextSpan.of("جد")
        );
        // Scale 2x, width 150 -> textWidth 75, lineWidth 45 -> RTL START offset = 30 (screen x offset = 60).
        // In RTL local coords (before 2x):
        // "אב"(0): [65, 75), "ab"(1): [40, 50), "-"(2): [50, 55), "12"(3): [55, 65), "جد"(4): [30, 40).
        // Scaled screen coords (*2):
        // "جد"(4): [60, 80), "ab"(1): [80, 100), "-"(2): [100, 110), "12"(3): [110, 130), "אב"(0): [130, 150).
        TextNode node = Ui.richText(mixed).scale(2).style(s -> s.width(150).direction(Direction.RTL));
        try (UiRuntime runtime = new UiRuntime(scope -> node, HOST, 150, 40)) {
            runtime.layout();
            assertEquals(-1, node.runIndexAt(59, 10));
            assertEquals(4, node.runIndexAt(60, 10));
            assertEquals(1, node.runIndexAt(80, 10));
            assertEquals(2, node.runIndexAt(100, 10));
            assertEquals(3, node.runIndexAt(110, 10));
            assertEquals(0, node.runIndexAt(130, 10));
            assertEquals(0, node.runIndexAt(149, 19));
            assertEquals(-1, node.runIndexAt(130, 20));

            node.style(s -> s.direction(Direction.LTR));
            runtime.layout();
            // LTR scaled (*2): "אב"(0) [0,20), "ab"(1) [20,40), "-"(2) [40,50), "12"(3) [50,70), "جد"(4) [70,90).
            assertEquals(0, node.runIndexAt(0, 10));
            assertEquals(1, node.runIndexAt(20, 10));
            assertEquals(2, node.runIndexAt(40, 10));
            assertEquals(3, node.runIndexAt(50, 10));
            assertEquals(4, node.runIndexAt(70, 10));
            assertEquals(-1, node.runIndexAt(90, 10));
        }
    }

    @Test
    void combinesRunIndexAtWithCursorResolverForInlineLinks() {
        TextNode paragraph = Ui.richText(RichText.of(
            TextSpan.of("See "),
            TextSpan.colored("guide link", 0xFF80CFFF),
            TextSpan.of(" now")
        )).wrap(true).style(s -> s.width(45));
        paragraph.cursorResolver((x, y) -> paragraph.runIndexAt(x, y) == 1 ? POINTER : null);
        UiNode page = Ui.column(paragraph).style(s -> s.size(80, 40)).cursor(TEXT);

        try (UiRuntime runtime = new UiRuntime(scope -> page, HOST, 80, 40)) {
            // Line 0 (width 45 = 9 chars): "See " (0, 20px) + "guide" (1, 25px)
            // Line 1: " link" (1, 25px) + " now" (2, 20px)
            assertEquals(TEXT, runtime.cursorAt(5, 5));
            assertEquals(POINTER, runtime.cursorAt(25, 5));
            assertEquals(POINTER, runtime.cursorAt(44, 5));
            assertEquals(POINTER, runtime.cursorAt(5, 15));
            assertEquals(TEXT, runtime.cursorAt(25, 15));
            assertEquals(TEXT, runtime.cursorAt(42, 15));
            assertFalse(runtime.capturesPointerAt(25, 5));
        }
    }
}
