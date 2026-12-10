package dev.aika.guil.ui.animation;

/**
 * Interactive states a component can be in.
 *
 * <p>State is opt-in: a component tracks whichever of these apply to it and
 * the runtime resolves per-state targets (typically {@link Visual}s composed
 * with {@link Visual#overlay(Visual)}) and per-property motions (see
 * {@link Transition}) from them. {@link #DISABLED} conventionally takes
 * precedence over the others when a component is both disabled and, say,
 * hovered.
 */
public enum UiState {
    /** The pointer is over the component. */
    HOVERED,
    /** The component is being activated (for example, the pointer is down on it). */
    PRESSED,
    /** The component holds keyboard/interaction focus. */
    FOCUSED,
    /** The component does not accept interaction. */
    DISABLED
}
