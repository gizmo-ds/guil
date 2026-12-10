package dev.aika.guil.ui.animation;

import java.util.Objects;

/**
 * Runtime-internal animated {@link Visual} driven by an explicit nanosecond
 * clock.
 *
 * <p>This type is public only because the runtime lives in another package;
 * it is not a stable user API and may change without notice. Users describe
 * animation with {@link Visual}, {@link Transition} and {@link Presence};
 * the runtime drives a {@code VisualMotion} per component.
 *
 * <p>Each numeric property is backed by a {@link Track}, so retargeting
 * starts from the position sampled at the retarget instant and carries the
 * current velocity into a spring. A property whose {@link Transition} assigns
 * no motion snaps straight to its target, and repeatedly retargeting the same
 * target under an equal motion is idempotent (the animation is not
 * restarted). A {@code null} transition is treated like
 * {@link Transition#NONE}.
 *
 * <p>Sampled values are sanitised before the display {@link Visual} is built:
 * translations keep their spring overshoot, scale is clamped to a reasonable
 * positive range, opacity is clamped to {@code [0, 1]}, and non-finite
 * samples (only reachable with extreme inputs) are folded back to finite
 * bounds, so {@link #value()} never throws for sampled overshoot.
 *
 * <p>Colour is interpolated per channel in premultiplied-alpha space, so
 * fading to or from transparent -- including an unspecified colour, which
 * resolves to transparent -- does not shift the hue. Once the colour tracks
 * settle, the displayed colour is exactly the target's actual nullable ARGB
 * value.
 */
public final class VisualMotion {
    private static final double MIN_SCALE = 0.001;
    private static final double MAX_SCALE = 1024.0;

    private final Track translateX;
    private final Track translateY;
    private final Track scale;
    private final Track opacity;

    // Premultiplied colour channels, each in [0, 255].
    private final Track colorAlpha;
    private final Track colorRed;
    private final Track colorGreen;
    private final Track colorBlue;

    /** Actual (nullable) colour target; displayed verbatim once colour tracks settle. */
    private Integer colorTarget;

    public VisualMotion(Visual initial) {
        Objects.requireNonNull(initial, "initial");
        this.translateX = new Track(initial.x());
        this.translateY = new Track(initial.y());
        this.scale = new Track(initial.zoom());
        this.opacity = new Track(initial.alpha());
        Integer color = initial.backgroundColor();
        this.colorAlpha = new Track(premultipliedAlpha(color));
        this.colorRed = new Track(premultipliedRed(color));
        this.colorGreen = new Track(premultipliedGreen(color));
        this.colorBlue = new Track(premultipliedBlue(color));
        this.colorTarget = color;
    }

    /** The current display visual, sampled as of the last advance/retarget call. */
    public Visual value() {
        Integer background = colorActive() ? interpolatedColor() : colorTarget;
        return new Visual(
            finiteOr(translateX.value()),
            finiteOr(translateY.value()),
            clamp(scale.value(), MIN_SCALE, MAX_SCALE),
            clamp(opacity.value(), 0.0, 1.0),
            background);
    }

    /** Whether any property is still animating. */
    public boolean active() {
        return translateX.active() || translateY.active() || scale.active() || opacity.active()
            || colorActive();
    }

    /** Advances every property to {@code now} (nanoseconds, monotonic clock). */
    public void advance(long now) {
        translateX.advance(now);
        translateY.advance(now);
        scale.advance(now);
        opacity.advance(now);
        colorAlpha.advance(now);
        colorRed.advance(now);
        colorGreen.advance(now);
        colorBlue.advance(now);
    }

    /**
     * Animates toward {@code target} under {@code transition} starting at
     * {@code now}: properties with an assigned motion animate from their
     * current sampled position (carrying velocity into springs), properties
     * without one snap immediately.
     */
    public void retarget(Visual target, Transition transition, long now) {
        Objects.requireNonNull(target, "target");
        Transition effective = transition == null ? Transition.NONE : transition;
        // Sample every trajectory at `now` first so each property (and the
        // colour resolution below) starts from the current position; Track
        // re-samples the same instant when retargeting, keeping velocity.
        advance(now);

        retargetNumeric(translateX, target.x(), effective.motion(Transition.Property.TRANSLATE_X), now);
        retargetNumeric(translateY, target.y(), effective.motion(Transition.Property.TRANSLATE_Y), now);
        retargetNumeric(scale, target.zoom(), effective.motion(Transition.Property.SCALE), now);
        retargetNumeric(opacity, target.alpha(), effective.motion(Transition.Property.OPACITY), now);
        retargetColor(target.backgroundColor(), effective.motion(Transition.Property.BACKGROUND_COLOR), now);
    }

    private static void retargetNumeric(Track track, double target, Motion motion, long now) {
        if (motion == null) {
            track.snapTo(target);
        } else {
            track.retarget(target, motion, now);
        }
    }

    private void retargetColor(Integer target, Motion motion, long now) {
        colorTarget = target;
        // An unspecified colour resolves to transparent, whose premultiplied
        // channels are all zero whatever the hue -- so fading out to null
        // preserves the current hue and fading in from null takes the
        // target's hue, with no special-casing needed here.
        double alpha = premultipliedAlpha(target);
        double red = premultipliedRed(target);
        double green = premultipliedGreen(target);
        double blue = premultipliedBlue(target);
        if (motion == null) {
            colorAlpha.snapTo(alpha);
            colorRed.snapTo(red);
            colorGreen.snapTo(green);
            colorBlue.snapTo(blue);
        } else {
            colorAlpha.retarget(alpha, motion, now);
            colorRed.retarget(red, motion, now);
            colorGreen.retarget(green, motion, now);
            colorBlue.retarget(blue, motion, now);
        }
    }

    private boolean colorActive() {
        return colorAlpha.active() || colorRed.active() || colorGreen.active() || colorBlue.active();
    }

    /** Undoes premultiplication for display; only called while a colour track is active. */
    private Integer interpolatedColor() {
        double alpha = clamp(colorAlpha.value(), 0.0, 255.0);
        int alphaByte = (int) Math.round(alpha);
        if (alphaByte == 0) {
            return 0;
        }
        int red = unpremultiply(colorRed.value(), alpha);
        int green = unpremultiply(colorGreen.value(), alpha);
        int blue = unpremultiply(colorBlue.value(), alpha);
        return (alphaByte << 24) | (red << 16) | (green << 8) | blue;
    }

    private static int unpremultiply(double premultiplied, double alpha) {
        return channel(premultiplied * 255.0 / alpha);
    }

    private static int channel(double value) {
        if (Double.isNaN(value)) {
            return 0;
        }
        long rounded = Math.round(value);
        if (rounded < 0) {
            return 0;
        }
        if (rounded > 255) {
            return 255;
        }
        return (int) rounded;
    }

    private static double premultipliedAlpha(Integer color) {
        return color == null ? 0.0 : (color >>> 24);
    }

    private static double premultipliedRed(Integer color) {
        return color == null ? 0.0 : ((color >> 16) & 0xFF) * premultipliedAlpha(color) / 255.0;
    }

    private static double premultipliedGreen(Integer color) {
        return color == null ? 0.0 : ((color >> 8) & 0xFF) * premultipliedAlpha(color) / 255.0;
    }

    private static double premultipliedBlue(Integer color) {
        return color == null ? 0.0 : (color & 0xFF) * premultipliedAlpha(color) / 255.0;
    }

    private static double clamp(double value, double min, double max) {
        if (Double.isNaN(value)) {
            return min;
        }
        if (value < min) {
            return min;
        }
        if (value > max) {
            return max;
        }
        return value;
    }

    private static double finiteOr(double value) {
        if (Double.isNaN(value)) {
            return 0.0;
        }
        if (value == Double.POSITIVE_INFINITY) {
            return Double.MAX_VALUE;
        }
        if (value == Double.NEGATIVE_INFINITY) {
            return -Double.MAX_VALUE;
        }
        return value;
    }
}
