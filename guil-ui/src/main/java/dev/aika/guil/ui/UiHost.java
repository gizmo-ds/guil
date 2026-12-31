package dev.aika.guil.ui;

import dev.aika.guil.Direction;

/** Host services required by the portable UI runtime. */
@FunctionalInterface
public interface UiHost {
    enum Feedback {
        BUTTON_CLICK,
        TOGGLE,
        SLIDER_STEP,
        TAB_SELECT
    }

    TextMeasurer textMeasurer();

    /** Default for an inheriting root. Return LTR or RTL and call {@link UiRuntime#invalidateDirection()} on change. */
    default Direction defaultDirection() { return Direction.LTR; }

    /** Default motion policy. Call {@link UiRuntime#invalidateMotionPreference()} when it changes. */
    default MotionPreference motionPreference() { return MotionPreference.FULL; }

    /** Return false to let Tab leave the UI at either end of the focus order. Modals always wrap. */
    default boolean wrapTabFocus() { return true; }

    /** Receives semantic interaction feedback events from built-in controls. */
    default void onFeedback(Feedback feedback, UiNode node) { }

    /** Host clipboard text, or {@code null} when unsupported (the runtime then uses its local clipboard). */
    default String clipboardText() { return null; }

    /** Replaces host clipboard text. */
    default void clipboardText(String value) { }

    /** Monotonic time source used for UI animation such as caret blinking. */
    default long nanoTime() { return System.nanoTime(); }

    /** Unstyled by default. Override to opt into host colors, geometry or custom control painters. */
    default UiTheme theme() {
        return UiTheme.DEFAULT;
    }
}
