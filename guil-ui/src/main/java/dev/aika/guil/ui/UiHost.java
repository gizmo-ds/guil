package dev.aika.guil.ui;

/** Host services required by the portable UI runtime. */
public interface UiHost {
    TextMeasurer textMeasurer();

    /** Default theme for built-in controls. Override to supply custom colors or control painters. */
    default UiTheme theme() {
        return UiTheme.DEFAULT;
    }
}
