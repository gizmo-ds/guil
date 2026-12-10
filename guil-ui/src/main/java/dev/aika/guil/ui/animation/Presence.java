package dev.aika.guil.ui.animation;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * An immutable description of how a component enters and leaves the tree:
 * an optional enter step and an optional exit step.
 *
 * <p>Each step pairs the {@link Visual} the component starts from (enter) or
 * animates toward (exit) with the {@link Motion} used to get there; a
 * {@code null} motion means the step's visual applies instantly. Steps the
 * builder never configures stay absent: {@link #enter()} / {@link #exit()}
 * then return {@code null} and the component simply appears/disappears with
 * its natural visual.
 *
 * <p>Presence steps support geometry and opacity only. A background colour
 * is rejected because it would conflict with the background a component
 * paints for itself; animate that through a {@link Transition} on
 * {@link Transition.Property#BACKGROUND_COLOR} instead.
 */
public final class Presence {

    /**
     * One presence step: animate from/to {@code visual} under {@code motion}
     * (instantly when {@code motion} is {@code null}).
     */
    public record Step(Motion motion, Visual visual) {
        public Step {
            Objects.requireNonNull(visual, "visual");
            if (visual.backgroundColor() != null) {
                throw new IllegalArgumentException(
                    "presence visual must not specify a background color: " + visual);
            }
        }
    }

    private final Step enter;
    private final Step exit;

    private Presence(Step enter, Step exit) {
        this.enter = enter;
        this.exit = exit;
    }

    /** The enter step, or {@code null} when the component has none. */
    public Step enter() {
        return enter;
    }

    /** The exit step, or {@code null} when the component has none. */
    public Step exit() {
        return exit;
    }

    public static Builder builder() {
        return new Builder();
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Presence that)) {
            return false;
        }
        return Objects.equals(enter, that.enter) && Objects.equals(exit, that.exit);
    }

    @Override
    public int hashCode() {
        return Objects.hash(enter, exit);
    }

    @Override
    public String toString() {
        return "Presence[enter=" + enter + ", exit=" + exit + "]";
    }

    /** Mutable builder for {@link Presence}; calling {@code enter}/{@code exit} again replaces that step. */
    public static final class Builder {
        private Step enter;
        private Step exit;

        private Builder() {
        }

        /**
         * Sets the enter step: the component starts at the visual built by
         * {@code configure} (an empty visual when {@code configure} is
         * {@code null}) and animates to its natural visual under
         * {@code motion} ({@code null} motion: instantly).
         */
        public Builder enter(Motion motion, Consumer<Visual.Builder> configure) {
            this.enter = step(motion, configure);
            return this;
        }

        /**
         * Sets the exit step: the component animates to the visual built by
         * {@code configure} (an empty visual when {@code configure} is
         * {@code null}) under {@code motion} ({@code null} motion: instantly).
         */
        public Builder exit(Motion motion, Consumer<Visual.Builder> configure) {
            this.exit = step(motion, configure);
            return this;
        }

        public Presence build() {
            return new Presence(enter, exit);
        }

        private static Step step(Motion motion, Consumer<Visual.Builder> configure) {
            Visual.Builder builder = Visual.builder();
            if (configure != null) {
                configure.accept(builder);
            }
            // Step rejects a visual that specifies a background color.
            return new Step(motion, builder.build());
        }
    }
}
