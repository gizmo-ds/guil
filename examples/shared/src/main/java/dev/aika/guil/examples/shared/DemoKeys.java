package dev.aika.guil.examples.shared;

import dev.aika.guil.ui.UiKey;

import java.util.List;

import static dev.aika.guil.ui.UiKey.*;

/** Common key ranges in host order, independent of UiKey declaration order. */
public final class DemoKeys {
    public static final List<UiKey> LETTERS = List.of(
        A, B, C, D, E, F, G, H, I, J, K, L, M, N, O, P, Q, R, S, T, U, V, W, X, Y, Z);
    public static final List<UiKey> DIGITS = List.of(
        DIGIT_0, DIGIT_1, DIGIT_2, DIGIT_3, DIGIT_4, DIGIT_5, DIGIT_6, DIGIT_7, DIGIT_8, DIGIT_9);
    public static final List<UiKey> NUMPAD = List.of(
        KP_0, KP_1, KP_2, KP_3, KP_4, KP_5, KP_6, KP_7, KP_8, KP_9);
    public static final List<UiKey> FUNCTION_KEYS = List.of(
        F1, F2, F3, F4, F5, F6, F7, F8, F9, F10, F11, F12,
        F13, F14, F15, F16, F17, F18, F19, F20, F21, F22, F23, F24, F25);

    private DemoKeys() { }
}
