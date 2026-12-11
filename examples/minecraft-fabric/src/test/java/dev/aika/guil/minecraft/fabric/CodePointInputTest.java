package dev.aika.guil.minecraft.fabric;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CodePointInputTest {
    @Test
    void passesBmpCharactersThrough() {
        CodePointInput input = new CodePointInput();
        assertEquals('a', input.feed('a'));
        assertEquals('\n', input.feed('\n'));
        assertEquals(0x00E9, input.feed('\u00E9'));
    }

    @Test
    void combinesConsecutiveSurrogatesIntoOneCodePoint() {
        CodePointInput input = new CodePointInput();
        assertEquals(-1, input.feed((char) 0xD83D));
        assertEquals(0x1F600, input.feed((char) 0xDE00));
    }

    @Test
    void dropsUnpairedLowSurrogate() {
        CodePointInput input = new CodePointInput();
        assertEquals(-1, input.feed((char) 0xDE00));
        assertEquals('b', input.feed('b'));
    }

    @Test
    void clearsStaleHighSurrogateBeforeRegularCharacter() {
        CodePointInput input = new CodePointInput();
        assertEquals(-1, input.feed((char) 0xD83D));
        assertEquals('c', input.feed('c'));
    }

    @Test
    void laterHighSurrogateReplacesPendingOne() {
        CodePointInput input = new CodePointInput();
        assertEquals(-1, input.feed((char) 0xD83D));
        assertEquals(-1, input.feed((char) 0xD83C));
        assertEquals(0x1F3AE, input.feed((char) 0xDFAE));
    }
}
