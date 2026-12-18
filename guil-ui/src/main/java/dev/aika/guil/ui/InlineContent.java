package dev.aika.guil.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Immutable semantic text in logical order. Index -1 denotes the containing text node. */
public record InlineContent(List<Element> elements, List<Run> runs) {
    /** Parents precede their children. Elements are selector identities, never layout boxes. */
    public record Element(String type, int parentIndex) {
        public Element {
            if (type.isBlank()) throw new IllegalArgumentException("Empty inline type");
        }
    }

    /** The innermost enclosing element and the untransformed source span. */
    public record Run(TextSpan span, int elementIndex) {
        public Run { Objects.requireNonNull(span); }
    }

    public InlineContent {
        elements = List.copyOf(elements);
        runs = List.copyOf(runs);
        for (int i = 0; i < elements.size(); i++) checkIndex(elements.get(i).parentIndex(), i);
        for (Run run : runs) checkIndex(run.elementIndex(), elements.size());
    }

    private static void checkIndex(int index, int limit) {
        if (index < -1 || index >= limit) throw new IllegalArgumentException("Invalid inline element index: " + index);
    }

    public RichText richText() { return RichText.of(runs.stream().map(Run::span).toList()); }

    public static Builder builder() { return new Builder(); }

    public static final class Builder {
        private final List<Element> elements = new ArrayList<>();
        private final List<Run> runs = new ArrayList<>();
        private int current = -1;

        public Builder open(String type) {
            elements.add(new Element(type, current));
            current = elements.size() - 1;
            return this;
        }

        public Builder close() {
            if (current < 0) throw new IllegalStateException("No open inline element");
            current = elements.get(current).parentIndex();
            return this;
        }

        public Builder append(String text) { return append(TextSpan.of(text)); }

        public Builder append(TextSpan span) {
            runs.add(new Run(span, current));
            return this;
        }

        public InlineContent build() {
            if (current != -1) throw new IllegalStateException("Unclosed inline element");
            return new InlineContent(elements, runs);
        }
    }
}
