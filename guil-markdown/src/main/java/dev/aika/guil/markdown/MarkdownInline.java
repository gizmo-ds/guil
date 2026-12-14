package dev.aika.guil.markdown;

import java.util.List;
import java.util.Objects;

/** Inline content within a paragraph or heading. Hard breaks are LF characters in text. */
public sealed interface MarkdownInline {
    record Text(String text) implements MarkdownInline {
        public Text { Objects.requireNonNull(text); }
    }

    record Code(String text) implements MarkdownInline {
        public Code { Objects.requireNonNull(text); }
    }

    enum Style { STRONG, EMPHASIS, STRIKETHROUGH }

    record Styled(Style style, List<MarkdownInline> content) implements MarkdownInline {
        public Styled {
            Objects.requireNonNull(style);
            content = List.copyOf(content);
        }
    }

    record Link(List<MarkdownInline> label, String target) implements MarkdownInline {
        public Link {
            label = List.copyOf(label);
            Objects.requireNonNull(target);
        }
    }

    /** A resource embedded in text. Its target is independent of any enclosing link. */
    record InlineImage(List<MarkdownInline> alt, String target) implements MarkdownInline {
        public InlineImage {
            alt = List.copyOf(alt);
            Objects.requireNonNull(target);
        }
    }
}
