package dev.aika.guil.ui;

/** Bitmask modifiers supplied with semantic key events. */
public final class KeyModifiers {
    public static final int SHIFT = 1;
    public static final int CONTROL = 1 << 1;
    public static final int ALT = 1 << 2;
    public static final int META = 1 << 3;

    private KeyModifiers() { }

    public static boolean has(int modifiers, int modifier) {
        return (modifiers & modifier) != 0;
    }
}
