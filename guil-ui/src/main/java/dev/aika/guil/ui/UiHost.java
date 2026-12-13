package dev.aika.guil.ui;

/** Host services required by the portable UI runtime. */
@FunctionalInterface
public interface UiHost {
    enum Feedback {
        BUTTON_CLICK,
        CHECKBOX_TOGGLE,
        SLIDER_STEP,
        TAB_SELECT
    }

    TextMeasurer textMeasurer();

    /** Receives semantic interaction feedback events from built-in controls. */
    default void onFeedback(Feedback feedback, UiNode node) { }

    /** Host clipboard text, or {@code null} when unsupported (the runtime then uses its local clipboard). */
    default String clipboardText() { return null; }

    /** Replaces host clipboard text. */
    default void clipboardText(String value) { }

    /** Monotonic time source used for UI animation such as caret blinking. */
    default long nanoTime() { return System.nanoTime(); }

    /** Default theme for built-in controls. Override to supply custom colors or control painters. */
    default UiTheme theme() {
        return UiTheme.DEFAULT;
    }
}
