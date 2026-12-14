package dev.aika.guil.consumer;

import dev.aika.guil.Size;
import dev.aika.guil.markdown.Markdown;
import dev.aika.guil.ui.Ui;
import dev.aika.guil.ui.UiRuntime;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class MarkdownConsumerTest {
    @Test
    void publishedModuleProvidesUiAndLayout() {
        var document = Markdown.parse("# Guide\n\n- First\n- Second");
        var view = Ui.scroll(Markdown.render(document)).style(s -> s.fill());
        try (var runtime = new UiRuntime(scope -> view, () -> text -> new Size(text.length() * 6, 9), 120, 20)) {
            runtime.layout();
            assertTrue(view.maxScrollY() > 0);
        }
    }
}
