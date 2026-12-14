package dev.aika.guil.markdown;

import java.util.List;
import java.util.Objects;

/** One block of a document. Quotes and list items contain their own blocks. */
public sealed interface MarkdownBlock {
    record Heading(int level, List<MarkdownInline> content) implements MarkdownBlock {
        public Heading {
            if (level < 1 || level > 6) throw new IllegalArgumentException("Heading level must be 1 to 6");
            content = List.copyOf(content);
        }
    }

    record Paragraph(List<MarkdownInline> content) implements MarkdownBlock {
        public Paragraph { content = List.copyOf(content); }
    }

    record Divider() implements MarkdownBlock { }

    record Quote(MarkdownDocument body) implements MarkdownBlock {
        public Quote { Objects.requireNonNull(body); }
    }

    /** A null start denotes a bullet list. */
    record ListBlock(Integer start, List<MarkdownDocument> items) implements MarkdownBlock {
        public ListBlock { items = List.copyOf(items); }
    }

    /** The info string follows the opening fence. Code uses LF line separators. */
    record CodeBlock(String info, String code) implements MarkdownBlock {
        public CodeBlock {
            Objects.requireNonNull(info);
            Objects.requireNonNull(code);
        }
    }

    record Image(String alt, String target) implements MarkdownBlock {
        public Image {
            Objects.requireNonNull(alt);
            Objects.requireNonNull(target);
        }
    }
}
