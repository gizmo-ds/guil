package dev.aika.guil.ui;

/** Which side of a logical text boundary supplies the caret's visual position. */
public enum TextAffinity {
    /** Attached to the preceding character in logical order. */
    UPSTREAM,
    /** Attached to the following character in logical order. */
    DOWNSTREAM
}
