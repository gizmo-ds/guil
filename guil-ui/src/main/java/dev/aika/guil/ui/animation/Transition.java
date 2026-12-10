package dev.aika.guil.ui.animation;

import java.util.EnumMap;
import java.util.Objects;

/**
 * An immutable per-property choice of {@link Motion}: which motion animates
 * each {@link Property} when its target value changes.
 *
 * <p>A property with no motion assigned changes instantly (see
 * {@link #motion(Property)} returning {@code null}). {@link #NONE} assigns no
 * motion at all, so every property snaps. {@link #of(Property, Motion)} starts
 * a transition for a single property, {@link #and(Property, Motion)} returns a
 * copy with one property added or replaced, and {@link #all(Motion)} assigns
 * one motion to every property -- handy for enter/exit animations driven by a
 * {@link Presence} step. This type only selects motions; composing target
 * {@link Visual} values (for example per {@link UiState}) is the caller's job.
 */
public final class Transition {

    /** A single animatable component of a {@link Visual}. */
    public enum Property {
        TRANSLATE_X,
        TRANSLATE_Y,
        SCALE,
        OPACITY,
        BACKGROUND_COLOR
    }

    /** A transition with no motion assigned to any property: everything snaps. */
    public static final Transition NONE = new Transition(new EnumMap<>(Property.class));

    private final EnumMap<Property, Motion> motions;

    private Transition(EnumMap<Property, Motion> motions) {
        this.motions = new EnumMap<>(motions);
    }

    /** A transition assigning {@code motion} to {@code property} only. */
    public static Transition of(Property property, Motion motion) {
        Objects.requireNonNull(property, "property");
        Objects.requireNonNull(motion, "motion");
        EnumMap<Property, Motion> motions = new EnumMap<>(Property.class);
        motions.put(property, motion);
        return new Transition(motions);
    }

    /** A transition assigning {@code motion} to every property. */
    public static Transition all(Motion motion) {
        Objects.requireNonNull(motion, "motion");
        EnumMap<Property, Motion> motions = new EnumMap<>(Property.class);
        for (Property property : Property.values()) {
            motions.put(property, motion);
        }
        return new Transition(motions);
    }

    /** Returns a copy of this transition with {@code property} assigned {@code motion}. */
    public Transition and(Property property, Motion motion) {
        Objects.requireNonNull(property, "property");
        Objects.requireNonNull(motion, "motion");
        EnumMap<Property, Motion> copy = new EnumMap<>(motions);
        copy.put(property, motion);
        return new Transition(copy);
    }

    /** The motion assigned to {@code property}, or {@code null} if none (the property snaps). */
    public Motion motion(Property property) {
        Objects.requireNonNull(property, "property");
        return motions.get(property);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Transition that)) {
            return false;
        }
        return motions.equals(that.motions);
    }

    @Override
    public int hashCode() {
        return motions.hashCode();
    }

    @Override
    public String toString() {
        return "Transition" + motions;
    }
}
