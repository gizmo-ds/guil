package dev.aika.guil.minecraft.fabric;

/**
 * Turns vanilla's per-character input into code points.
 *
 * <p>Vanilla delivers a supplementary character as two consecutive {@code charTyped} events: a high
 * surrogate followed by a low surrogate. This helper buffers a pending high surrogate and combines
 * it with the following low surrogate. Unpaired surrogates are dropped, and any other character
 * clears the pending state so a stale surrogate can never corrupt later input.</p>
 */
final class CodePointInput {
    private char highSurrogate;
    private boolean pending;

    /**
     * Feeds one typed character.
     *
     * @return the completed code point, or {@code -1} when the character was buffered or discarded
     */
    int feed(char character) {
        if (Character.isHighSurrogate(character)) {
            highSurrogate = character;
            pending = true;
            return -1;
        }
        if (Character.isLowSurrogate(character)) {
            if (!pending) return -1;
            char high = highSurrogate;
            clear();
            return Character.toCodePoint(high, character);
        }
        clear();
        return character;
    }

    void clear() {
        pending = false;
        highSurrogate = 0;
    }
}
