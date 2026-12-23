package dev.aika.guil.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Immutable sequence of styled {@link TextSpan} segments. */
public final class RichText implements TextContent {
    public static final RichText EMPTY = new RichText(List.of());

    private final List<TextSpan> spans;
    private final String plainText;

    private RichText(List<TextSpan> spans) {
        this.spans = List.copyOf(spans);
        if (this.spans.isEmpty()) plainText = "";
        else if (this.spans.size() == 1) plainText = this.spans.get(0).text();
        else {
            StringBuilder sb = new StringBuilder();
            for (TextSpan span : this.spans) sb.append(span.text());
            plainText = sb.toString();
        }
    }

    static RichText single(TextSpan span) {
        return new RichText(List.of(span));
    }

    public static RichText plain(String text) {
        Objects.requireNonNull(text, "text must not be null");
        if (text.isEmpty()) return EMPTY;
        return single(TextSpan.of(text));
    }

    public static RichText of(TextSpan... spans) {
        Objects.requireNonNull(spans, "spans must not be null");
        for (TextSpan span : spans) {
            Objects.requireNonNull(span, "span must not be null");
        }
        return spans.length == 0 ? EMPTY : new RichText(List.of(spans));
    }

    public static RichText of(List<TextSpan> spans) {
        Objects.requireNonNull(spans, "spans must not be null");
        for (TextSpan span : spans) {
            Objects.requireNonNull(span, "span must not be null");
        }
        return spans.isEmpty() ? EMPTY : new RichText(spans);
    }

    public static Builder builder() { return new Builder(); }

    public List<TextSpan> spans() { return spans; }
    public String plainText() { return plainText; }
    public boolean isEmpty() { return plainText.isEmpty(); }

    boolean isPlain(String value) {
        if (value.isEmpty()) return spans.isEmpty();
        return spans.size() == 1 && spans.get(0).isPlain() && plainText.equals(value);
    }

    @Override
    public boolean equals(Object obj) {
        return this == obj || (obj instanceof RichText other && spans.equals(other.spans));
    }

    @Override
    public int hashCode() {
        return spans.hashCode();
    }

    @Override
    public String toString() {
        return plainText;
    }

    public static final class Builder {
        private final List<TextSpan> spans = new ArrayList<>();

        public Builder append(String text) {
            spans.add(TextSpan.of(text));
            return this;
        }

        public Builder append(String text, int argb) {
            spans.add(TextSpan.colored(text, argb));
            return this;
        }

        public Builder append(TextSpan span) {
            spans.add(Objects.requireNonNull(span, "span must not be null"));
            return this;
        }

        public RichText build() {
            return spans.isEmpty() ? EMPTY : new RichText(spans);
        }
    }
}
