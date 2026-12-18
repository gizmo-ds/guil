package dev.aika.guil.ui;

final class NodeVisuals {
    double originX = 0.5;
    double originY = 0.5;
    Visual base = Visual.EMPTY;
    Visual bound = Visual.EMPTY;
    Visual presence = Visual.EMPTY;
    Transition transition = Transition.NONE;
    private Visual[] states;
    private VisualMotion track;
    CssTimeline css;
    private Visual lastTarget;
    private Transition lastTransition;
    private Visual sampled = Visual.EMPTY;
    private Visual publishedBase, publishedCss, publishedBound, publishedPresence;
    Visual displayed = Visual.EMPTY;

    void putState(UiState state, Visual visual) {
        if (states == null) states = new Visual[4];
        states[state.ordinal()] = visual;
    }

    void advance(long now) {
        if (css != null) css.sample(now);
        if (track != null && track.active()) {
            track.advance(now);
            sampled = track.value();
        }
    }

    void resolve(UiNode node, UiTheme theme, boolean hovered, boolean pressed, boolean focused, long now) {
        if (css != null) css.sample(now);
        Visual target = target(node, theme, hovered, pressed, focused);
        if (target.equals(lastTarget) && transition.equals(lastTransition)) return;
        if (transition == Transition.NONE && base == Visual.EMPTY && states == null) {
            track = null;
            sampled = target;
        } else {
            if (track == null) track = new VisualMotion(lastTarget == null
                ? target(node, theme, false, false, false) : sampled);
            track.retarget(target, transition, now);
            sampled = track.value();
        }
        lastTarget = target;
        lastTransition = transition;
    }

    boolean publish() {
        Visual next = lastTarget == null ? base : sampled;
        Visual effect = css == null ? Visual.EMPTY : css.visual;
        if (next == publishedBase && effect == publishedCss && bound == publishedBound && presence == publishedPresence) {
            return false;
        }
        publishedBase = next;
        publishedCss = effect;
        publishedBound = bound;
        publishedPresence = presence;
        if (effect != Visual.EMPTY) next = next.combine(effect);
        if (bound != Visual.EMPTY) next = next.combine(bound);
        if (presence != Visual.EMPTY) next = next.combine(presence);
        boolean geometryChanged = displayed.x() != next.x() || displayed.y() != next.y()
            || displayed.zoom() != next.zoom();
        displayed = next;
        return geometryChanged;
    }

    void reset() {
        css = null;
        track = null;
        lastTarget = null;
        lastTransition = null;
        sampled = Visual.EMPTY;
        publishedBase = publishedCss = publishedBound = publishedPresence = null;
        displayed = Visual.EMPTY;
    }

    private Visual target(UiNode node, UiTheme theme, boolean hovered, boolean pressed, boolean focused) {
        UiState state = !node.isEnabled() ? UiState.DISABLED : pressed ? UiState.PRESSED
            : hovered ? UiState.HOVERED : focused ? UiState.FOCUSED : null;
        Integer background = node.backgroundColor(theme, state);
        if (base == Visual.EMPTY && states == null && lastTarget != null
                && java.util.Objects.equals(lastTarget.backgroundColor(), background)) return lastTarget;
        Visual result = background == null ? base : new Visual(null, null, null, null, background).overlay(base);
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
