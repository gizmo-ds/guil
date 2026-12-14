package dev.aika.guil.consumer;

import dev.aika.guil.Size;
import dev.aika.guil.markdown.Markdown;
import dev.aika.guil.markdown.MarkdownBlock;
import dev.aika.guil.markdown.MarkdownRenderer;
import dev.aika.guil.markdown.MarkdownTheme;
import dev.aika.guil.ui.TextNode;
import dev.aika.guil.ui.Ui;
import dev.aika.guil.ui.UiNode;
import dev.aika.guil.ui.UiRuntime;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MarkdownConsumerTest {
    @Test
    void hostCanReplaceNestedTasksAndKeepThemedBullets() {
        var theme = MarkdownTheme.builder().bulletMarker("+").taskMarkers("□", "■").build();
        var renderer = new MarkdownRenderer(theme) {
            @Override protected UiNode renderListMarker(MarkdownBlock.ListBlock list, int index) {
                if (Boolean.TRUE.equals(list.tasks().get(index))) return Ui.text("done");
                return super.renderListMarker(list, index);
            }
        };
        var outer = renderer.render("- parent\n  - [x] child\n  - [ ] next").children().get(0).children();
        var inner = outer.get(1).children().get(1).children();
        assertEquals("+", ((TextNode) outer.get(0)).text());
        assertEquals("done", ((TextNode) inner.get(0)).text());
        assertEquals("□", ((TextNode) inner.get(2)).text());
    }

    @Test
    void publishedModuleProvidesUiAndLayout() {
        var document = Markdown.parse("First\n\n[Next](page:next)");
        var theme = MarkdownTheme.builder().blockGap(30).build();
        var renderer = new MarkdownRenderer(theme.toBuilder().linkColor(0xFF55AAFF).build());
        var view = Ui.scroll(renderer.render(document)).style(s -> s.fill());
        try (var runtime = new UiRuntime(scope -> view, () -> text -> new Size(text.length() * 6, 9), 120, 40)) {
            runtime.layout();
            assertTrue(view.maxScrollY() > 0);
        }
    }
}
