package dev.aika.guil.ui;

import java.util.Objects;

/** A logical UTF-16 offset and its visual attachment at a bidirectional boundary. */
public record TextCaret(int index, TextAffinity affinity) {
    public TextCaret {
        if (index < 0) throw new IllegalArgumentException("index must be non-negative");
        Objects.requireNonNull(affinity, "affinity");
    }

    /** Uses the following character when no attachment was specified. */
    public TextCaret(int index) { this(index, TextAffinity.DOWNSTREAM); }
}
