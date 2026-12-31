package dev.aika.guil.ui;

import java.util.EnumMap;
import java.util.Objects;

/**
 * An immutable per-property choice of {@link Motion}.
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
        this.motions = motions;
    }

    public static Transition of(Property property, Motion motion) {
        Objects.requireNonNull(property, "property");
        Objects.requireNonNull(motion, "motion");
        EnumMap<Property, Motion> m = new EnumMap<>(Property.class);
        m.put(property, motion);
        return new Transition(m);
    }

    public static Transition all(Motion motion) {
        Objects.requireNonNull(motion, "motion");
        EnumMap<Property, Motion> m = new EnumMap<>(Property.class);
        for (Property p : Property.values()) m.put(p, motion);
        return new Transition(m);
    }

    public Transition and(Property property, Motion motion) {
        Objects.requireNonNull(property, "property");
        Objects.requireNonNull(motion, "motion");
        EnumMap<Property, Motion> copy = new EnumMap<>(motions);
        copy.put(property, motion);
        return new Transition(copy);
    }

    public Motion motion(Property property) {
        return motions.get(Objects.requireNonNull(property, "property"));
    }

    Transition forPreference(MotionPreference preference) {
        if (preference == MotionPreference.FULL || this == NONE) return this;
        if (preference == MotionPreference.OFF) return NONE;
        EnumMap<Property, Motion> reduced = new EnumMap<>(motions);
        reduced.entrySet().removeIf(entry -> entry.getValue().isSpring()
            || (entry.getKey() != Property.OPACITY && entry.getKey() != Property.BACKGROUND_COLOR));
        return reduced.isEmpty() ? NONE : new Transition(reduced);
    }

    @Override
    public boolean equals(Object other) {
        return this == other || (other instanceof Transition that && motions.equals(that.motions));
    }

    @Override
    public int hashCode() { return motions.hashCode(); }

    @Override
    public String toString() { return "Transition" + motions; }
}
