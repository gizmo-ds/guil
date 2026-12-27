package dev.aika.guil.ui;

import java.util.Objects;

/**
 * A semantic key and the host data for one press or release. Character input is separate.
 *
 * @param key mapped key, or {@link UiKey#UNKNOWN} for an unmapped host key
 * @param keyCode host-specific key code, or {@link #NO_CODE} if unavailable
 * @param scanCode host-specific physical scan code, or {@link #NO_CODE} if unavailable
 * @param modifiers {@link KeyModifiers} bitmask at the time of the event
 * @param repeat true only when the host identifies a repeated press
 */
public record UiKeyEvent(UiKey key, int keyCode, int scanCode, int modifiers, boolean repeat) {
    public static final int NO_CODE = -1;

    public UiKeyEvent {
        Objects.requireNonNull(key, "key must not be null");
    }

    /** A semantic event from a host without native key data. */
    public UiKeyEvent(UiKey key, int modifiers) {
        this(key, NO_CODE, NO_CODE, modifiers, false);
    }
}
