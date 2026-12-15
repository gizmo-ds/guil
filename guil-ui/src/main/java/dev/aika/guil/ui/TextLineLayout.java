package dev.aika.guil.ui;

/**
 * Host geometry for one unwrapped line in logical pixels. X coordinates increase
 * rightward from the physical left edge, even for RTL lines. Indices are logical
 * UTF-16 offsets within the line, including the boundary after its last character.
 */
public interface TextLineLayout {
    /** Advance width of the complete line. */
    float width();

    /** Physical position of the caret at a code point boundary. */
    float caretX(int index);

    /** Closest caret boundary, including for positions outside the line. */
    int indexAt(float x);
}
