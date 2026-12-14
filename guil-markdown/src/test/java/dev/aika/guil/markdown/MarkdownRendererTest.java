package dev.aika.guil.markdown;

import dev.aika.guil.Size;
import dev.aika.guil.ui.*;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MarkdownRendererTest implements PaintCanvas {
    private final List<TextSpan> painted = new ArrayList<>();
    private final List<Integer> fills = new ArrayList<>();
    private final UiHost host = () -> text -> new Size(text.codePointCount(0, text.length()) * 5, 9);

    @Test
    void defaultThemePaintsOnPlainCanvasAndResolvesNestedStyles() {
        var doc = Markdown.parse("# Guide\n**a *b*** ~~c~~ [d](page:d) `e`\n> note\n---\n![recipe](recipe:test)");
        var first = Markdown.render(doc);
        var second = Markdown.render(doc);
        assertNotSame(first.children().get(0), second.children().get(0));
        try (var runtime = new UiRuntime(scope -> Ui.scroll(first), host, 180, 200)) {
            runtime.render(this);
            assertTrue(span("Guide").bold());
            assertTrue(span("b").bold() && span("b").italic());
            assertTrue(span("c").strikethrough());
            assertTrue(span("d").underline());
            assertEquals(MarkdownTheme.DEFAULT.linkColor(), span("d").color());
            assertEquals(MarkdownTheme.DEFAULT.codeColor(), span("e").color());
            assertTrue(fills.contains(MarkdownTheme.DEFAULT.quoteBarColor()));
            assertTrue(fills.contains(UiTheme.DEFAULT.controlBorder()));
            assertEquals("recipe", span("recipe").text());
        }
    }

    @Test
    void listReflowsAtNarrowWidthAndCodeScrollsIndependently() {
        var page = Markdown.render("3. abcdefghijklmnop\n4. next\n```\n  long_code_01234567890123456789\n\n  end\n```");
        var view = Ui.scroll(page).style(s -> s.fill());
        var list = page.children().get(0);
        var code = (ScrollView) page.children().get(1);
        try (var runtime = new UiRuntime(scope -> view, host, 220, 160)) {
            runtime.render(this);
            int oldHeight = list.bounds().height();
            assertEquals(0, code.maxScrollX());
            assertEquals("  end", span("  end").text());
            assertTrue(fills.contains(MarkdownTheme.DEFAULT.codeBackground()));
            runtime.resize(60, 50);
            runtime.render(this);
            assertTrue(list.bounds().height() > oldHeight, () -> view.bounds() + " page " + page.bounds()
                + " list " + list.bounds() + " code " + code.bounds());
            assertTrue(view.maxScrollY() > 0);
            assertTrue(code.maxScrollX() > 0);
            assertTrue(page.bounds().width() <= 60);
            assertEquals("3.", span("3.").text());
            assertEquals("4.", span("4.").text());
        }
    }

    @Test
    void customThemeAndResourceRenderingAlsoApplyInsideQuotes() {
        var renderer = new MarkdownRenderer(new MarkdownTheme(2, 2, 1, 2, 3, 4, 5)) {
            @Override protected UiNode renderBlock(MarkdownBlock block) {
                if (block instanceof MarkdownBlock.Image image) return Ui.text(image.target());
                return super.renderBlock(block);
            }
        };
        var nodes = renderer.render("> # title\n> ![alt](recipe:mod:test)").children().get(0).children();
        var title = (TextNode) nodes.get(0);
        assertEquals(2, title.scale());
        assertEquals(1, title.richText().spans().get(0).color());
        assertEquals("recipe:mod:test", ((TextNode) nodes.get(1)).text());
    }

    private TextSpan span(String text) {
        return painted.stream().filter(s -> s.text().equals(text)).findFirst()
            .orElseThrow(() -> new AssertionError("Missing " + text + " in " + painted));
    }

    @Override public void fillRect(int l, int t, int r, int b, int color) { fills.add(color); }
    @Override public void drawText(String text, int x, int y, int color, boolean shadow) { painted.add(TextSpan.of(text)); }
    @Override public void drawSpan(TextSpan span, int x, int y, int color, boolean shadow) { painted.add(span); }
    @Override public void pushClip(int l, int t, int r, int b) { }
    @Override public void popClip() { }
}
