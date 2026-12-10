package dev.aika.guil.ui.animation;

import java.util.Objects;

/**
 * Runtime-internal animated value driven by an explicit nanosecond clock
 * (for example {@link System#nanoTime()}).
 *
 * <p>This type is public only because the runtime lives in another package;
 * it is not a stable API and may change without notice.</p>
 *
 * <p>All motion is analytic in elapsed time, so the sampled value depends
 * only on the supplied timestamps, never on how often {@link #advance(long)}
 * is called. {@link #value()} returns the value as of the last
 * {@code advance}/{@link #retarget}/{@link #play} call. Retargeting first
 * samples the old trajectory at the retarget instant and carries its
 * velocity into a spring (including when the old trajectory was a tween or
 * keyframes); a tween or keyframe sequence has no free initial velocity, so
 * retargeting <em>into</em> one keeps the sampled position but the velocity
 * becomes whatever that trajectory dictates. Springs snap exactly onto
 * their target once the remaining motion is below tolerance (relative to
 * the travel distance, floored at 1, so colour channels, ratios, and
 * pixels all settle cleanly).</p>
 *
 * <p>Numeric range: endpoints may be any finite {@code double}, including
 * opposite extremes such as {@code -1e308} to {@code 1e308}. Tweens and
 * keyframes use an overflow-safe weighted interpolation (and saturate
 * velocity at {@code +/-Double.MAX_VALUE} when the true velocity is not
 * representable), springs are evaluated in coordinates normalized by the
 * endpoint magnitude, and a trajectory value that would overflow the
 * {@code double} range saturates at {@code +/-Double.MAX_VALUE} instead of
 * becoming infinite or NaN. Spring damping is bounded by
 * {@link Motion#spring(Duration, double)} ({@code bounce >= -1e8}).</p>
 */
public final class Track {
    /** Settle tolerance as a fraction of the (floored, capped) travel distance. */
    private static final double SETTLE_FRACTION = 1e-5;
    /** Damping ratios this close to 1 use the critically damped limiting form. */
    private static final double CRITICAL_BAND = 1e-4;

    private enum Mode { NONE, MOTION, KEYFRAMES }

    /** A sampled position/velocity pair; {@code finished} marks trajectory end (or spring settle). */
    private record Sample(double value, double velocity, boolean finished) {}

    private double value;
    private double velocity;
    private boolean active;

    private Mode mode = Mode.NONE;
    private long startNanos;

    // MOTION state
    private Motion motion;
    private double target;
    private double startValue;
    private double startVelocity;
    /** Normalization scale for springs: max(1, |startValue|, |target|). */
    private double springScale = 1.0;
    /** Settle tolerance in normalized spring coordinates (position / springScale). */
    private double settleEpsilonNormalized;

    // KEYFRAMES state
    private Keyframes keyframes;

    public Track(double initialValue) {
        requireFinite(initialValue, "initial value");
        this.value = initialValue;
        this.velocity = 0.0;
        this.target = initialValue;
    }

    /** The value as of the last advance/retarget/play call. */
    public double value() {
        return value;
    }

    /** Whether an animation is in progress. */
    public boolean active() {
        return active;
    }

    /** Advances the animation to {@code now} (nanoseconds, monotonic clock). */
    public void advance(long now) {
        if (!active) {
            return;
        }
        apply(sample(now));
    }

    /**
     * Animates toward {@code newTarget} under {@code newMotion}, starting
     * from the old trajectory sampled at {@code now}. Retargeting to the
     * target already being animated toward, with an equal motion, is a
     * no-op (the clock is not restarted), so drivers may repeat the call
     * every frame.
     */
    public void retarget(double newTarget, Motion newMotion, long now) {
        requireFinite(newTarget, "target");
        Objects.requireNonNull(newMotion, "motion");

        if (mode == Mode.MOTION && active && Double.compare(target, newTarget) == 0
            && motion.equals(newMotion)) {
            apply(sample(now));
            return;
        }
        if (!active && Double.compare(value, newTarget) == 0) {
            velocity = 0.0;
            target = newTarget;
            return;
        }

        Sample sampled = active ? sample(now) : new Sample(value, velocity, true);
        // A zero-duration tween completes immediately.
        if (!newMotion.isSpring() && newMotion.durationNanos() == 0) {
            finishAt(newTarget);
            return;
        }
        // Already there with no velocity: nothing to animate.
        if (Double.compare(sampled.value(), newTarget) == 0 && sampled.velocity() == 0.0) {
            finishAt(newTarget);
            return;
        }

        mode = Mode.MOTION;
        keyframes = null;
        motion = newMotion;
        target = newTarget;
        startValue = sampled.value();
        startVelocity = sampled.velocity();
        startNanos = now;
        springScale = Math.max(1.0, Math.max(Math.abs(startValue), Math.abs(newTarget)));
        settleEpsilonNormalized = SETTLE_FRACTION * travelScale(startValue, newTarget) / springScale;
        active = true;
        velocity = sampled.velocity();
        // Evaluate at the start instant so a spring already at rest on its
        // target settles instead of reporting active.
        apply(sample(now));
    }

    /** Jumps immediately to {@code newValue}, cancelling any animation. */
    public void snapTo(double newValue) {
        requireFinite(newValue, "value");
        finishAt(newValue);
    }

    /**
     * Plays {@code newKeyframes} from the value sampled at {@code now}.
     * A first frame at zero duration takes effect immediately.
     */
    public void play(Keyframes newKeyframes, long now) {
        Objects.requireNonNull(newKeyframes, "keyframes");
        Sample sampled = active ? sample(now) : new Sample(value, velocity, true);
        mode = Mode.KEYFRAMES;
        keyframes = newKeyframes;
        motion = null;
        startValue = sampled.value();
        startVelocity = sampled.velocity();
        startNanos = now;
        target = newKeyframes.frames().get(newKeyframes.frames().size() - 1).value();
        active = true;
        apply(sample(now));
    }

    // -- sampling -----------------------------------------------------------

    private Sample sample(long now) {
        long elapsed = Math.max(0L, now - startNanos);
        return switch (mode) {
            case NONE -> new Sample(value, velocity, true);
            case MOTION -> motion.isSpring()
                ? sampleSpring(elapsed)
                : sampleTween(elapsed);
            case KEYFRAMES -> sampleKeyframes(elapsed);
        };
    }

    private Sample sampleTween(long elapsedNanos) {
        long duration = motion.durationNanos();
        if (elapsedNanos >= duration) {
            return new Sample(target, 0.0, true);
        }
        double fraction = (double) elapsedNanos / (double) duration;
        double sampled = interpolated(startValue, target, motion.easing().apply(fraction));
        double sampledVelocity = segmentVelocity(startValue, target,
            motion.easing().derivative(fraction), duration / 1e9);
        return new Sample(sampled, sampledVelocity, false);
    }

    private Sample sampleSpring(long elapsedNanos) {
        double omega = naturalFrequency(motion);
        double zeta = motion.dampingRatio();
        // Normalized coordinates: yn = y / springScale, vn = v / springScale.
        // Every quotient lies in [-1, 1] resp. stays finite, and the endpoint
        // difference below cannot overflow even for opposite extremes.
        double y0 = startValue / springScale - target / springScale;
        double v0 = startVelocity / springScale;
        double y;
        double v;
        boolean settled;
        if (elapsedNanos == 0) {
            y = y0;
            v = v0;
            settled = springSettled(y, v, zeta, omega);
        } else {
            double t = elapsedNanos / 1e9;
            if (zeta < 1.0 - CRITICAL_BAND) {
                double alpha = zeta * omega;
                double dampedOmega = omega * Math.sqrt(1.0 - zeta * zeta);
                double b = (v0 + alpha * y0) / dampedOmega;
                double decay = Math.exp(-alpha * t);
                double cos = Math.cos(dampedOmega * t);
                double sin = Math.sin(dampedOmega * t);
                y = decay * (y0 * cos + b * sin);
                v = decay * (v0 * cos - (y0 * dampedOmega + alpha * b) * sin);
                settled = springSettled(y, v, zeta, omega);
            } else if (zeta > 1.0 + CRITICAL_BAND) {
                // sqrt(zeta^2 - 1) without squaring zeta (overflow-safe);
                // slow root in the stable form zeta - root == 1 / (zeta + root).
                double inv = 1.0 / zeta;
                double root = zeta * Math.sqrt(Math.max(0.0, (1.0 - inv) * (1.0 + inv)));
                double slow = -omega / (zeta + root);
                double fast = -omega * (zeta + root);
                double a = (v0 - fast * y0) / (slow - fast);
                double b = y0 - a;
                double slowExp = Math.exp(slow * t);
                double fastExp = Math.exp(fast * t);
                y = a * slowExp + b * fastExp;
                v = a * slow * slowExp + b * fast * fastExp;
                settled = springSettled(y, v, zeta, omega);
            } else {
                // Critically damped limiting form (also used for zeta within
                // CRITICAL_BAND of 1, where the other forms lose precision).
                double c = v0 + omega * y0;
                double decay = Math.exp(-omega * t);
                y = decay * (y0 + c * t);
                v = decay * (v0 - omega * c * t);
                settled = springSettled(y, v, zeta, omega);
            }
        }
        y = clampFinite(y);
        v = clampFinite(v);
        if (settled) {
            return new Sample(target, 0.0, true);
        }
        double sampled = springScale * (target / springScale + y);
        sampled = clampFinite(sampled);
        double sampledVelocity = clampFinite(springScale * v);
        return new Sample(sampled, sampledVelocity, false);
    }

    /**
     * Settle test in normalized coordinates. Underdamped springs use the
     * envelope amplitude {@code hypot(y, (v + alpha*y) / wd)}: every future
     * excursion is bounded by it (times a decaying exponential), so once it
     * is within tolerance no later sample can leave tolerance again. This
     * makes sparse and dense {@code advance} calls settle to the same
     * snapped target; the only observable difference is the snap itself,
     * bounded by the tolerance. Other regimes require both position and
     * velocity within tolerance.
     */
    private boolean springSettled(double y, double v, double zeta, double omega) {
        if (zeta < 1.0 - CRITICAL_BAND) {
            double alpha = zeta * omega;
            double dampedOmega = omega * Math.sqrt(1.0 - zeta * zeta);
            double amplitude = Math.hypot(y, (v + alpha * y) / dampedOmega);
            return amplitude <= settleEpsilonNormalized;
        }
        return Math.abs(y) <= settleEpsilonNormalized
            && Math.abs(v) <= settleEpsilonNormalized * omega;
    }

    private Sample sampleKeyframes(long elapsedNanos) {
        var frames = keyframes.frames();
        long total = frames.get(frames.size() - 1).timeNanos();
        if (elapsedNanos >= total) {
            return new Sample(frames.get(frames.size() - 1).value(), 0.0, true);
        }
        double previousValue = startValue;
        long previousTime = 0;
        for (Keyframes.Frame frame : frames) {
            long frameTime = frame.timeNanos();
            if (elapsedNanos < frameTime) {
                long segment = frameTime - previousTime;
                double fraction = (double) (elapsedNanos - previousTime) / segment;
                double sampled = interpolated(previousValue, frame.value(),
                    frame.easing().apply(fraction));
                double sampledVelocity = segmentVelocity(previousValue, frame.value(),
                    frame.easing().derivative(fraction), segment / 1e9);
                return new Sample(sampled, sampledVelocity, false);
            }
            previousValue = frame.value();
            previousTime = frameTime;
        }
        // Unreachable: elapsed < total guarantees a segment above.
        return new Sample(frames.get(frames.size() - 1).value(), 0.0, true);
    }

    // -- numeric helpers ----------------------------------------------------

    /**
     * Overflow-safe convex combination: {@code from + (to - from) * fraction}
     * when the difference is finite, otherwise the weighted sum (only
     * reachable for opposite-signed extremes, where the terms cancel).
     * Endpoints are exact at fractions 0 and 1.
     */
    private static double interpolated(double from, double to, double fraction) {
        if (fraction <= 0.0) {
            return from;
        }
        if (fraction >= 1.0) {
            return to;
        }
        if (from == to) {
            return from;
        }
        double delta = to - from;
        if (Double.isFinite(delta)) {
            double result = from + delta * fraction;
            return Double.isFinite(result) ? result : (fraction < 0.5 ? from : to);
        }
        return (1.0 - fraction) * from + fraction * to;
    }

    /**
     * Velocity of a segment: {@code (to - from) * derivative / seconds},
     * computed without overflowing on opposite extremes and saturated to
     * {@code +/-Double.MAX_VALUE} when the true velocity is unrepresentable.
     */
    private static double segmentVelocity(double from, double to, double derivative, double seconds) {
        if (derivative == 0.0 || from == to) {
            return 0.0;
        }
        double ratio = derivative / seconds;
        double delta = to - from;
        double velocity;
        if (Double.isFinite(delta)) {
            velocity = delta * ratio;
        } else {
            double magnitude = Math.abs(from) * ratio + Math.abs(to) * ratio;
            velocity = to > from ? magnitude : -magnitude;
        }
        if (Double.isInfinite(velocity)) {
            velocity = to > from ? Double.MAX_VALUE : -Double.MAX_VALUE;
        }
        return velocity;
    }

    /** Travel scale for the settle tolerance: max(1, |to - from|), overflow-capped. */
    private static double travelScale(double from, double to) {
        double travel;
        if (from == to) {
            travel = 0.0;
        } else if ((from < 0.0) != (to < 0.0) && from != 0.0 && to != 0.0) {
            travel = Math.abs(from) + Math.abs(to);
            if (Double.isInfinite(travel)) {
                travel = Double.MAX_VALUE;
            }
        } else {
            travel = Math.abs(to - from);
        }
        return Math.max(1.0, travel);
    }

    private static double clampFinite(double number) {
        if (Double.isNaN(number)) {
            return 0.0;
        }
        if (Double.isInfinite(number)) {
            return number > 0 ? Double.MAX_VALUE : -Double.MAX_VALUE;
        }
        return number;
    }

    // -- state helpers ------------------------------------------------------

    private void apply(Sample sampled) {
        if (sampled.finished()) {
            finishAt(sampled.value());
            return;
        }
        value = clampFinite(sampled.value());
        velocity = clampFinite(sampled.velocity());
        active = true;
    }

    private void finishAt(double finalValue) {
        value = finalValue;
        velocity = 0.0;
        active = false;
        mode = Mode.NONE;
        motion = null;
        keyframes = null;
        target = finalValue;
        startValue = finalValue;
        startVelocity = 0.0;
    }

    private static double naturalFrequency(Motion spring) {
        return 2.0 * Math.PI / (spring.durationNanos() / 1e9);
    }

    private static void requireFinite(double number, String what) {
        if (!Double.isFinite(number)) {
            throw new IllegalArgumentException(what + " must be finite: " + number);
        }
    }
}
