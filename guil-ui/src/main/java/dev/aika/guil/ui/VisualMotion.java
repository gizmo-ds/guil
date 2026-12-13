package dev.aika.guil.ui;

import java.util.Objects;

/**
 * Runtime-internal animated {@link Visual} driven by an explicit nanosecond clock.
 */
final class VisualMotion {
    private static final double MIN_SCALE = 0.001;
    private static final double MAX_SCALE = 1024.0;

    // 0=tx, 1=ty, 2=scale, 3=opacity, 4=alpha, 5=red, 6=green, 7=blue
    private final MotionTrack[] tracks = new MotionTrack[8];
    private Integer colorTarget;

    VisualMotion(Visual initial) {
        Objects.requireNonNull(initial, "initial");
        tracks[0] = new MotionTrack(initial.x());
        tracks[1] = new MotionTrack(initial.y());
        tracks[2] = new MotionTrack(initial.zoom());
        tracks[3] = new MotionTrack(initial.alpha());
        Integer color = initial.backgroundColor();
        double a = color == null ? 0.0 : (color >>> 24);
        tracks[4] = new MotionTrack(a);
        tracks[5] = new MotionTrack(premul(color, 16, a));
        tracks[6] = new MotionTrack(premul(color, 8, a));
        tracks[7] = new MotionTrack(premul(color, 0, a));
        this.colorTarget = color;
    }

    /** The current display visual, sampled as of the last advance/retarget call. */
    Visual value() {
        return new Visual(
            finiteOr(tracks[0].value()),
            finiteOr(tracks[1].value()),
            clamp(tracks[2].value(), MIN_SCALE, MAX_SCALE),
            clamp(tracks[3].value(), 0.0, 1.0),
            colorActive() ? interpolatedColor() : colorTarget
        );
    }

    /** Whether any property is still animating. */
    boolean active() {
        for (MotionTrack t : tracks) if (t.active()) return true;
        return false;
    }

    /** Advances every property to {@code now} (nanoseconds, monotonic clock). */
    void advance(long now) {
        for (MotionTrack t : tracks) t.advance(now);
    }

    /** Animates toward {@code target} under {@code transition} starting at {@code now}. */
    void retarget(Visual target, Transition transition, long now) {
        Objects.requireNonNull(target, "target");
        Transition eff = transition == null ? Transition.NONE : transition;
        advance(now);

        retargetOne(tracks[0], target.x(), eff.motion(Transition.Property.TRANSLATE_X), now);
        retargetOne(tracks[1], target.y(), eff.motion(Transition.Property.TRANSLATE_Y), now);
        retargetOne(tracks[2], target.zoom(), eff.motion(Transition.Property.SCALE), now);
        retargetOne(tracks[3], target.alpha(), eff.motion(Transition.Property.OPACITY), now);

        Integer col = target.backgroundColor();
        colorTarget = col;
        Motion cm = eff.motion(Transition.Property.BACKGROUND_COLOR);
        double a = col == null ? 0.0 : (col >>> 24);
        retargetOne(tracks[4], a, cm, now);
        retargetOne(tracks[5], premul(col, 16, a), cm, now);
        retargetOne(tracks[6], premul(col, 8, a), cm, now);
        retargetOne(tracks[7], premul(col, 0, a), cm, now);
    }

    private static void retargetOne(MotionTrack track, double target, Motion motion, long now) {
        if (motion == null) track.snapTo(target);
        else track.retarget(target, motion, now);
    }

    private boolean colorActive() {
        return tracks[4].active() || tracks[5].active() || tracks[6].active() || tracks[7].active();
    }

    private Integer interpolatedColor() {
        double alpha = clamp(tracks[4].value(), 0.0, 255.0);
        int alphaByte = (int) Math.round(alpha);
        if (alphaByte == 0) return 0;
        return (alphaByte << 24)
            | (channel(tracks[5].value() * 255.0 / alpha) << 16)
            | (channel(tracks[6].value() * 255.0 / alpha) << 8)
            | channel(tracks[7].value() * 255.0 / alpha);
    }

    private static int channel(double value) {
        if (Double.isNaN(value)) return 0;
        long rounded = Math.round(value);
        return rounded < 0 ? 0 : rounded > 255 ? 255 : (int) rounded;
    }

    private static double premul(Integer color, int shift, double alpha) {
        return color == null ? 0.0 : ((color >> shift) & 0xFF) * alpha / 255.0;
    }

    private static double clamp(double value, double min, double max) {
        if (Double.isNaN(value) || value < min) return min;
        return Math.min(value, max);
    }

    private static double finiteOr(double value) {
        if (Double.isNaN(value)) return 0.0;
        if (value == Double.POSITIVE_INFINITY) return Double.MAX_VALUE;
        if (value == Double.NEGATIVE_INFINITY) return -Double.MAX_VALUE;
        return value;
    }
}
