package dev.aika.guil.ui;

import dev.aika.guil.ui.animation.Transition;
import dev.aika.guil.ui.animation.UiState;
import dev.aika.guil.ui.animation.Visual;
import dev.aika.guil.ui.animation.VisualMotion;

final class NodeVisuals {
    double originX = 0.5;
    double originY = 0.5;
    Visual base = Visual.EMPTY;
    Visual bound = Visual.EMPTY;
    Visual presence = Visual.EMPTY;
    Transition transition = Transition.NONE;
    private Visual[] states;
    private VisualMotion track;
    private Visual lastTarget;
    private Transition lastTransition;
    private Visual sampled = Visual.EMPTY;
    Visual displayed = Visual.EMPTY;

    void putState(UiState state, Visual visual) {
        if (states == null) states = new Visual[4];
        states[state.ordinal()] = visual;
    }

    void advance(long now) {
        if (track != null && track.active()) {
            track.advance(now);
            sampled = track.value();
        }
    }

    void resolve(UiNode node, UiTheme theme, boolean hovered, boolean pressed, boolean focused, long now) {
        Visual target = target(node, theme, hovered, pressed, focused);
        if (target.equals(lastTarget) && transition.equals(lastTransition)) return;
        if (track == null) track = new VisualMotion(target(node, theme, false, false, false));
        track.retarget(target, transition, now);
        sampled = track.value();
        lastTarget = target;
        lastTransition = transition;
    }

    boolean publish() {
        Visual next = (track == null ? base : sampled).combine(bound).combine(presence);
        boolean geometryChanged = displayed.x() != next.x() || displayed.y() != next.y()
            || displayed.zoom() != next.zoom();
        displayed = next;
        return geometryChanged;
    }

    void reset() {
        track = null;
        lastTarget = null;
        lastTransition = null;
        sampled = Visual.EMPTY;
        displayed = Visual.EMPTY;
    }

    private Visual target(UiNode node, UiTheme theme, boolean hovered, boolean pressed, boolean focused) {
        UiState state = !node.isEnabled() ? UiState.DISABLED : pressed ? UiState.PRESSED
            : hovered ? UiState.HOVERED : focused ? UiState.FOCUSED : null;
        Visual result = new Visual(null, null, null, null, node.backgroundColor(theme, state)).overlay(base);
        if (states == null) return result;
        if (state == UiState.DISABLED) return overlay(result, UiState.DISABLED);
        if (focused) result = overlay(result, UiState.FOCUSED);
        if (hovered) result = overlay(result, UiState.HOVERED);
        return pressed ? overlay(result, UiState.PRESSED) : result;
    }

    private Visual overlay(Visual visual, UiState state) {
        Visual patch = states[state.ordinal()];
        return patch == null ? visual : visual.overlay(patch);
    }
}
