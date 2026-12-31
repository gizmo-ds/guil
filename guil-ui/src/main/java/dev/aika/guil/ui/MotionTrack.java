package dev.aika.guil.ui;

import java.util.Objects;

/**
 * Runtime-internal animated value driven by an explicit nanosecond clock.
 */
final class MotionTrack {
    private static final double SETTLE_FRACTION = 1e-5;
    private static final double CRITICAL_BAND = 1e-4;

    private double value;
    private double velocity;
    private boolean active;

    private long startNanos;
    private Motion motion;
    private double target;
    private double startValue;
    private double startVelocity;
    private double springScale = 1.0;
    private double settleEpsilonNormalized;
    private Keyframes keyframes;

    MotionTrack(double initialValue) {
        requireFinite(initialValue, "initial value");
        this.value = initialValue;
        this.target = initialValue;
    }

    /** The value as of the last advance/retarget/play call. */
    double value() { return value; }

    /** Whether an animation is in progress. */
    boolean active() { return active; }

    /** Advances the animation to {@code now} (nanoseconds, monotonic clock). */
    void advance(long now) {
        if (!active) return;
        long elapsed = Math.max(0L, now - startNanos);
        if (motion != null) {
            if (motion.isSpring()) sampleSpring(elapsed);
            else sampleTween(elapsed);
        } else if (keyframes != null) {
            sampleKeyframes(elapsed);
        } else {
            finishAt(value);
        }
    }

    /** Animates toward {@code newTarget} under {@code newMotion}, starting from the old trajectory sampled at {@code now}. */
    void retarget(double newTarget, Motion newMotion, long now) {
        requireFinite(newTarget, "target");
        Objects.requireNonNull(newMotion, "motion");

        if (motion != null && active && Double.compare(target, newTarget) == 0 && motion.equals(newMotion)) {
            advance(now);
            return;
        }
        if (!active && Double.compare(value, newTarget) == 0) {
            velocity = 0.0;
            target = newTarget;
            return;
        }

        if (active) advance(now);
        if (!newMotion.isSpring() && newMotion.durationNanos() == 0) {
            finishAt(newTarget);
            return;
        }
        if (Double.compare(value, newTarget) == 0 && velocity == 0.0) {
            finishAt(newTarget);
            return;
        }

        keyframes = null;
        motion = newMotion;
        target = newTarget;
        startValue = value;
        startVelocity = velocity;
        startNanos = now;
        springScale = Math.max(1.0, Math.max(Math.abs(startValue), Math.abs(newTarget)));
        settleEpsilonNormalized = SETTLE_FRACTION * travelScale(startValue, newTarget) / springScale;
        active = true;
        advance(now);
    }

    /** Jumps immediately to {@code newValue}, cancelling any animation. */
    void snapTo(double newValue) {
        requireFinite(newValue, "value");
        finishAt(newValue);
    }

    /** Stops sampling without changing the current value or the saved target. */
    void stop() {
        velocity = 0.0;
        active = false;
        motion = null;
        keyframes = null;
    }

    /** Replaces the destination without exposing it to a subsequent retarget. */
    void deferTarget(double newTarget) {
        requireFinite(newTarget, "target");
        stop();
        target = newTarget;
    }

    /** Jumps to the saved destination, including the last frame of a sequence. */
    void finish() { finishAt(target); }

    /** Plays {@code newKeyframes} from the value sampled at {@code now}. */
    void play(Keyframes newKeyframes, long now) {
        Objects.requireNonNull(newKeyframes, "keyframes");
        if (active) advance(now);
        keyframes = newKeyframes;
        motion = null;
        startValue = value;
        startVelocity = velocity;
        startNanos = now;
        target = newKeyframes.frames().get(newKeyframes.frames().size() - 1).value();
        active = true;
        advance(now);
    }

    private void sampleTween(long elapsedNanos) {
        long duration = motion.durationNanos();
        if (elapsedNanos >= duration) { finishAt(target); return; }
        double fraction = (double) elapsedNanos / (double) duration;
        setActive(
            interpolated(startValue, target, motion.easing().apply(fraction)),
            segmentVelocity(startValue, target, motion.easing().derivative(fraction), duration / 1e9)
        );
    }

    private void sampleSpring(long elapsedNanos) {
        double omega = 2.0 * Math.PI / (motion.durationNanos() / 1e9);
        double zeta = motion.dampingRatio();
        double y0 = startValue / springScale - target / springScale;
        double v0 = startVelocity / springScale;
        double y, v;
        if (elapsedNanos == 0) {
            y = y0;
            v = v0;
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
            } else if (zeta > 1.0 + CRITICAL_BAND) {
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
            } else {
                double c = v0 + omega * y0;
                double decay = Math.exp(-omega * t);
                y = decay * (y0 + c * t);
                v = decay * (v0 - omega * c * t);
            }
        }
        boolean settled;
        if (zeta < 1.0 - CRITICAL_BAND) {
            double alpha = zeta * omega;
            double dampedOmega = omega * Math.sqrt(1.0 - zeta * zeta);
            settled = Math.hypot(y, (v + alpha * y) / dampedOmega) <= settleEpsilonNormalized;
        } else {
            settled = Math.abs(y) <= settleEpsilonNormalized && Math.abs(v) <= settleEpsilonNormalized * omega;
        }
        if (settled) { finishAt(target); return; }
        setActive(springScale * (target / springScale + clampFinite(y)), springScale * clampFinite(v));
    }

    private void sampleKeyframes(long elapsedNanos) {
        var frames = keyframes.frames();
        long total = frames.get(frames.size() - 1).timeNanos();
        if (elapsedNanos >= total) { finishAt(frames.get(frames.size() - 1).value()); return; }
        double prevVal = startValue;
        long prevTime = 0;
        for (Keyframes.Frame frame : frames) {
            long frameTime = frame.timeNanos();
            if (elapsedNanos < frameTime) {
                long segment = frameTime - prevTime;
                double fraction = (double) (elapsedNanos - prevTime) / segment;
                setActive(
                    interpolated(prevVal, frame.value(), frame.easing().apply(fraction)),
                    segmentVelocity(prevVal, frame.value(), frame.easing().derivative(fraction), segment / 1e9)
                );
                return;
            }
            prevVal = frame.value();
            prevTime = frameTime;
        }
        finishAt(frames.get(frames.size() - 1).value());
    }

    private static double interpolated(double from, double to, double fraction) {
        if (fraction <= 0.0 || from == to) return from;
        if (fraction >= 1.0) return to;
        double delta = to - from;
        if (Double.isFinite(delta)) {
            double result = from + delta * fraction;
            return Double.isFinite(result) ? result : (fraction < 0.5 ? from : to);
        }
        return (1.0 - fraction) * from + fraction * to;
    }

    private static double segmentVelocity(double from, double to, double derivative, double seconds) {
        if (derivative == 0.0 || from == to) return 0.0;
        double ratio = derivative / seconds;
        double delta = to - from;
        double vel = Double.isFinite(delta)
            ? delta * ratio
            : (to > from ? 1.0 : -1.0) * (Math.abs(from) * ratio + Math.abs(to) * ratio);
        return Double.isInfinite(vel) ? (to > from ? Double.MAX_VALUE : -Double.MAX_VALUE) : vel;
    }

    private static double travelScale(double from, double to) {
        double travel;
        if (from == to) travel = 0.0;
        else if ((from < 0.0) != (to < 0.0) && from != 0.0 && to != 0.0) {
            travel = Math.abs(from) + Math.abs(to);
            if (Double.isInfinite(travel)) travel = Double.MAX_VALUE;
        } else {
            travel = Math.abs(to - from);
        }
        return Math.max(1.0, travel);
    }

    private static double clampFinite(double number) {
        if (Double.isNaN(number)) return 0.0;
        if (Double.isInfinite(number)) return number > 0 ? Double.MAX_VALUE : -Double.MAX_VALUE;
        return number;
    }

    private void setActive(double nextVal, double nextVel) {
        value = clampFinite(nextVal);
        velocity = clampFinite(nextVel);
        active = true;
    }

    private void finishAt(double finalValue) {
        stop();
        value = finalValue;
        target = finalValue;
        startValue = finalValue;
        startVelocity = 0.0;
    }

    private static void requireFinite(double number, String what) {
        if (!Double.isFinite(number)) {
            throw new IllegalArgumentException(what + " must be finite: " + number);
        }
    }
}
