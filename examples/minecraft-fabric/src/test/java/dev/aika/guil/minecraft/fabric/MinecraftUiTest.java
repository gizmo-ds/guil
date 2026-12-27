package dev.aika.guil.minecraft.fabric;

import dev.aika.guil.Size;
import dev.aika.guil.ui.CustomInputHandler;
import dev.aika.guil.ui.KeyModifiers;
import dev.aika.guil.ui.TextField;
import dev.aika.guil.ui.Ui;
import dev.aika.guil.ui.UiHost;
import dev.aika.guil.ui.UiKey;
import dev.aika.guil.ui.UiKeyEvent;
import dev.aika.guil.ui.UiNode;
import dev.aika.guil.ui.UiRuntime;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static dev.aika.guil.minecraft.fabric.MinecraftUi.dispatchKey;
import static dev.aika.guil.ui.UiKey.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.lwjgl.glfw.GLFW.*;

class MinecraftUiTest {
    private static final UiHost HOST = () -> text -> new Size(text.length(), 8);

    @Test
    void mapsUndoAndRedoKeysAndForwardsEachEventOnce() {
        record Event(int action, UiKey key, int modifiers) { }
        List<Event> events = new ArrayList<>();
        UiNode target = Ui.custom().focusable(true).style(style -> style.size(20, 10))
            .onInput(new CustomInputHandler() {
                @Override public boolean onKeyDown(UiNode node, UiKeyEvent event) {
                    events.add(new Event(GLFW_PRESS, event.key(), event.modifiers()));
                    return true;
                }

                @Override public boolean onKeyUp(UiNode node, UiKeyEvent event) {
                    events.add(new Event(GLFW_RELEASE, event.key(), event.modifiers()));
                    return true;
                }
            });
        try (UiRuntime runtime = new UiRuntime(scope -> target, HOST, 100, 50)) {
            assertTrue(runtime.focus(target));
            assertTrue(dispatchKey(runtime, GLFW_PRESS, GLFW_KEY_Z, 44, GLFW_MOD_CONTROL));
            assertTrue(dispatchKey(runtime, GLFW_RELEASE, GLFW_KEY_Z, 44, GLFW_MOD_SUPER | GLFW_MOD_SHIFT));
            assertTrue(dispatchKey(runtime, GLFW_PRESS, GLFW_KEY_Y, 21, GLFW_MOD_SUPER));
            assertTrue(dispatchKey(runtime, GLFW_RELEASE, GLFW_KEY_Y, 21, GLFW_MOD_ALT | GLFW_MOD_CAPS_LOCK));
            assertTrue(dispatchKey(runtime, GLFW_RELEASE, GLFW_KEY_Q, 16, 0));
            assertEquals(List.of(
                new Event(GLFW_PRESS, Z, KeyModifiers.CONTROL),
                new Event(GLFW_RELEASE, Z, KeyModifiers.META | KeyModifiers.SHIFT),
                new Event(GLFW_PRESS, Y, KeyModifiers.META),
                new Event(GLFW_RELEASE, Y, KeyModifiers.ALT),
                new Event(GLFW_RELEASE, Q, 0)
            ), events);
        }
    }

    @Test
    void forwardsNativeDataAndFallsBackOnlyAfterDispatch() {
        List<UiKeyEvent> presses = new ArrayList<>();
        List<UiKeyEvent> releases = new ArrayList<>();
        UiNode target = Ui.custom().focusable(true).style(style -> style.size(20, 10))
            .onInput(new CustomInputHandler() {
                @Override public boolean onKeyDown(UiNode node, UiKeyEvent event) {
                    presses.add(event);
                    return event.key() != Q;
                }

                @Override public boolean onKeyUp(UiNode node, UiKeyEvent event) {
                    releases.add(event);
                    return event.keyCode() == GLFW_KEY_UNKNOWN;
                }
            });
        try (UiRuntime runtime = new UiRuntime(scope -> target, HOST, 100, 50)) {
            assertTrue(runtime.focus(target));
            int unmapped = GLFW_KEY_LAST + 42;
            assertTrue(dispatchKey(runtime, GLFW_REPEAT, unmapped, 511,
                GLFW_MOD_SUPER | GLFW_MOD_SHIFT | GLFW_MOD_NUM_LOCK));
            assertFalse(dispatchKey(runtime, GLFW_RELEASE, unmapped, 511, GLFW_MOD_ALT));
            assertTrue(dispatchKey(runtime, GLFW_PRESS, GLFW_KEY_UNKNOWN, 123, 0));
            assertTrue(dispatchKey(runtime, GLFW_RELEASE, GLFW_KEY_UNKNOWN, 123, 0));
            assertFalse(dispatchKey(runtime, GLFW_PRESS, GLFW_KEY_Q, UiKeyEvent.NO_CODE, GLFW_MOD_CONTROL));
            assertFalse(dispatchKey(runtime, GLFW_RELEASE, GLFW_KEY_Q, UiKeyEvent.NO_CODE, 0));
            assertTrue(dispatchKey(runtime, GLFW_PRESS, GLFW_KEY_KP_ENTER, 96, 0));
            assertTrue(dispatchKey(runtime, GLFW_PRESS, GLFW_KEY_ESCAPE, 1, 0));
            assertThrows(IllegalArgumentException.class, () -> dispatchKey(runtime, -1, GLFW_KEY_Q, 16, 0));
            assertEquals(List.of(
                new UiKeyEvent(UNKNOWN, unmapped, 511, KeyModifiers.META | KeyModifiers.SHIFT, true),
                new UiKeyEvent(UNKNOWN, GLFW_KEY_UNKNOWN, 123, 0, false),
                new UiKeyEvent(Q, GLFW_KEY_Q, UiKeyEvent.NO_CODE, KeyModifiers.CONTROL, false),
                new UiKeyEvent(KP_ENTER, GLFW_KEY_KP_ENTER, 96, 0, false),
                new UiKeyEvent(ESCAPE, GLFW_KEY_ESCAPE, 1, 0, false)
            ), presses);
            assertEquals(List.of(
                new UiKeyEvent(UNKNOWN, unmapped, 511, KeyModifiers.ALT, false),
                new UiKeyEvent(UNKNOWN, GLFW_KEY_UNKNOWN, 123, 0, false),
                new UiKeyEvent(Q, GLFW_KEY_Q, UiKeyEvent.NO_CODE, 0, false)
            ), releases);
        }
    }

    @Test
    void mapsEveryStandardGlfwKeyAndLeavesGapsUnknown() {
        UiKey[] expected = new UiKey[GLFW_KEY_LAST + 1];
        Arrays.fill(expected, UNKNOWN);
        expected[GLFW_KEY_SPACE] = SPACE;
        expected[GLFW_KEY_APOSTROPHE] = APOSTROPHE;
        range(expected, GLFW_KEY_COMMA, COMMA, MINUS, PERIOD, SLASH);
        range(expected, GLFW_KEY_0, DIGIT_0, DIGIT_1, DIGIT_2, DIGIT_3, DIGIT_4,
            DIGIT_5, DIGIT_6, DIGIT_7, DIGIT_8, DIGIT_9);
        expected[GLFW_KEY_SEMICOLON] = SEMICOLON;
        expected[GLFW_KEY_EQUAL] = EQUAL;
        range(expected, GLFW_KEY_A, A, B, C, D, E, F, G, H, I, J, K, L, M,
            N, O, P, Q, R, S, T, U, V, W, X, Y, Z);
        range(expected, GLFW_KEY_LEFT_BRACKET, LEFT_BRACKET, BACKSLASH, RIGHT_BRACKET);
        expected[GLFW_KEY_GRAVE_ACCENT] = GRAVE_ACCENT;
        range(expected, GLFW_KEY_WORLD_1, WORLD_1, WORLD_2);
        range(expected, GLFW_KEY_ESCAPE, ESCAPE, ENTER, TAB, BACKSPACE, INSERT, DELETE,
            RIGHT, LEFT, DOWN, UP, PAGE_UP, PAGE_DOWN, HOME, END);
        range(expected, GLFW_KEY_CAPS_LOCK, CAPS_LOCK, SCROLL_LOCK, NUM_LOCK, PRINT_SCREEN, PAUSE);
        range(expected, GLFW_KEY_F1, F1, F2, F3, F4, F5, F6, F7, F8, F9, F10, F11, F12,
            F13, F14, F15, F16, F17, F18, F19, F20, F21, F22, F23, F24, F25);
        range(expected, GLFW_KEY_KP_0, KP_0, KP_1, KP_2, KP_3, KP_4, KP_5, KP_6, KP_7, KP_8, KP_9,
            KP_DECIMAL, KP_DIVIDE, KP_MULTIPLY, KP_SUBTRACT, KP_ADD, KP_ENTER, KP_EQUAL);
        range(expected, GLFW_KEY_LEFT_SHIFT, LEFT_SHIFT, LEFT_CONTROL, LEFT_ALT, LEFT_META,
            RIGHT_SHIFT, RIGHT_CONTROL, RIGHT_ALT, RIGHT_META, MENU);

        // Releases reach the focused control even for keys like Tab that the runtime handles on press.
        List<UiKeyEvent> releases = new ArrayList<>();
        UiNode target = Ui.custom().focusable(true).style(style -> style.size(20, 10))
            .onInput(new CustomInputHandler() {
                @Override public boolean onKeyUp(UiNode node, UiKeyEvent event) {
                    releases.add(event);
                    return true;
                }
            });
        try (UiRuntime runtime = new UiRuntime(scope -> target, HOST, 100, 50)) {
            assertTrue(runtime.focus(target));
            for (int code = 0; code < expected.length; code++) {
                assertTrue(dispatchKey(runtime, GLFW_RELEASE, code, code + 1, 0));
                assertEquals(new UiKeyEvent(expected[code], code, code + 1, 0, false), releases.get(code));
            }
            assertEquals(expected.length, releases.size());
        }
    }

    private static void range(UiKey[] expected, int first, UiKey... keys) {
        System.arraycopy(keys, 0, expected, first, keys.length);
    }

    @Test
    void shortcutsChangeTextOnPressRatherThanJustBeingCaptured() {
        TextField field = Ui.textField();
        try (UiRuntime runtime = new UiRuntime(scope -> field, HOST, 100, 50)) {
            assertTrue(runtime.focus(field));
            runtime.charTyped('a');
            runtime.charTyped('b');
            assertTrue(dispatchKey(runtime, GLFW_PRESS, GLFW_KEY_Z, 44, GLFW_MOD_CONTROL));
            assertEquals("a", field.text());
            assertTrue(dispatchKey(runtime, GLFW_RELEASE, GLFW_KEY_Z, 44, GLFW_MOD_CONTROL));
            assertEquals("a", field.text());
            assertTrue(dispatchKey(runtime, GLFW_PRESS, GLFW_KEY_Y, 21, GLFW_MOD_CONTROL));
            assertEquals("ab", field.text());
            assertTrue(dispatchKey(runtime, GLFW_PRESS, GLFW_KEY_Z, 44, GLFW_MOD_SUPER));
            assertEquals("a", field.text());
            assertTrue(dispatchKey(runtime, GLFW_PRESS, GLFW_KEY_Z, 44, GLFW_MOD_SUPER | GLFW_MOD_SHIFT));
            assertEquals("ab", field.text());
        }
    }

    @Test
    void releasesRespectEditorCaptureWithoutEditingOrSwallowingUnhandledEscape() {
        TextField field = Ui.textField();
        UiRuntime runtime = new UiRuntime(scope -> field, HOST, 100, 50);
        try (runtime) {
            assertFalse(dispatchKey(runtime, GLFW_RELEASE, GLFW_KEY_Z, 44, 0));
            assertTrue(runtime.focus(field));
            assertTrue(runtime.charTyped('a'));
            assertTrue(dispatchKey(runtime, GLFW_RELEASE, GLFW_KEY_BACKSPACE, 14, 0));
            assertEquals("a", field.text());
            assertTrue(dispatchKey(runtime, GLFW_PRESS, GLFW_KEY_Q, 16, 0));
            assertTrue(dispatchKey(runtime, GLFW_RELEASE, GLFW_KEY_Q, 16, 0));
            assertTrue(dispatchKey(runtime, GLFW_PRESS, GLFW_KEY_UNKNOWN, 77, 0));
            assertTrue(dispatchKey(runtime, GLFW_RELEASE, GLFW_KEY_UNKNOWN, 77, 0));
            assertFalse(dispatchKey(runtime, GLFW_PRESS, GLFW_KEY_ESCAPE, 1, 0));
            assertFalse(dispatchKey(runtime, GLFW_RELEASE, GLFW_KEY_ESCAPE, 1, 0));
        }
        assertFalse(dispatchKey(runtime, GLFW_RELEASE, GLFW_KEY_Z, 44, 0));
        assertFalse(dispatchKey(null, GLFW_RELEASE, GLFW_KEY_Z, 44, 0));
    }

    @Test
    void modalCapturesUnmappedReleasesAndOnlyDismissesOnEscapePress() {
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.column(), HOST, 100, 50)) {
            runtime.showModal(Ui.button("modal"), 0, 0);
            assertTrue(dispatchKey(runtime, GLFW_RELEASE, GLFW_KEY_LAST + 1, 77, 0));
            assertTrue(dispatchKey(runtime, GLFW_RELEASE, GLFW_KEY_ESCAPE, 1, 0));
            assertTrue(runtime.capturesKeyboard());
            assertTrue(dispatchKey(runtime, GLFW_PRESS, GLFW_KEY_ESCAPE, 1, 0));
            assertFalse(runtime.capturesKeyboard());
        }
    }
}
