package dev.aika.guil.ui;

import java.time.Duration;
import java.util.List;
import java.util.Objects;

/**
 * An immutable keyframe description played by {@link AnimatedDouble#play(Keyframes)}.
 *
 * <p>Usage:</p>
 * <pre>{@code
 * Keyframes.of(
 *     Keyframes.at(Duration.ofMillis(100), 10.0),
 *     Keyframes.at(Duration.ofMillis(300), 30.0, Easing.EASE_IN_OUT))
 * }</pre>
 *
 * <p>Playback starts from the track's current value at the moment of
 * {@code play}. Each frame's time is relative to that start, and times must
 * be strictly increasing. The easing carried by a frame applies to the
 * segment <em>ending</em> at that frame (for the first frame, the segment
 * from the starting value); frames created without an easing use
 * {@link Easing#LINEAR}. A first frame at {@link Duration#ZERO} is allowed
 * and jumps to its value immediately at the start.</p>
 */
public final class Keyframes {

    /** One keyframe: a time, the value reached at that time, and the easing of the segment ending here. */
    public record Frame(Duration time, double value, Easing easing) {
        public Frame {
            Objects.requireNonNull(time, "time");
            Objects.requireNonNull(easing, "easing");
            if (!Double.isFinite(value)) {
                throw new IllegalArgumentException("keyframe value must be finite: " + value);
            }
        }

        long timeNanos() {
            return Motion.checkedNanos(time, "keyframe time", false);
        }
    }

    private final List<Frame> frames;

    private Keyframes(List<Frame> frames) {
        this.frames = frames;
    }

    /** A keyframe with a linear segment ending at it. */
    public static Frame at(Duration time, double value) {
        return new Frame(time, value, Easing.LINEAR);
    }

    /** A keyframe whose incoming segment uses {@code easing}. */
    public static Frame at(Duration time, double value, Easing easing) {
        return new Frame(time, value, easing);
    }

    /** Builds an immutable keyframe sequence; at least one frame is required. */
    public static Keyframes of(Frame... frames) {
        Objects.requireNonNull(frames, "frames");
        if (frames.length == 0) {
            throw new IllegalArgumentException("keyframes need at least one frame");
        }
        List<Frame> copy = List.copyOf(List.of(frames));
        long previous = -1;
        for (Frame frame : copy) {
            long nanos = frame.timeNanos();
            if (nanos <= previous) {
                throw new IllegalArgumentException(
                    "keyframe times must be strictly increasing, got " + frame.time()
                        + " after " + Duration.ofNanos(previous));
            }
            previous = nanos;
        }
        return new Keyframes(copy);
    }

    /** The immutable frames, in playback order. */
    public List<Frame> frames() {
        return frames;
    }
}
