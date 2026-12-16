package dev.aika.guil.markdown;

import dev.aika.guil.ui.ScrollView;
import dev.aika.guil.ui.UiNode;
import dev.aika.guil.ui.UiScope;

/** Entry points for the GUIL Markdown subset. */
public final class Markdown {
    private Markdown() { }

    public static MarkdownDocument parse(String source) {
        return BlockParser.parse(source.lines().toList());
    }

    public static UiNode render(String source) { return render(parse(source)); }

    /** Creates a fresh, detached column for this document. */
    public static UiNode render(MarkdownDocument document) {
        return MarkdownRenderer.DEFAULT.render(document);
    }

    /** Parses the source once and mounts top-level blocks on demand. */
    public static ScrollView renderVirtual(UiScope scope, String source) {
        return renderVirtual(scope, parse(source));
    }

    /** Creates a vertical viewport for a parsed document. Give the viewport a bounded height. */
    public static ScrollView renderVirtual(UiScope scope, MarkdownDocument document) {
        return MarkdownRenderer.DEFAULT.renderVirtual(scope, document);
    }
}
