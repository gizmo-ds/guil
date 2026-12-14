package dev.aika.guil.consumer;

import dev.aika.guil.Size;
import dev.aika.guil.markdown.Markdown;
import dev.aika.guil.markdown.MarkdownRenderer;
import dev.aika.guil.markdown.MarkdownTheme;
import dev.aika.guil.ui.Ui;
import dev.aika.guil.ui.UiRuntime;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class MarkdownConsumerTest {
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
