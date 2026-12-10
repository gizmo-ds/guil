package dev.aika.guil.ui.animation;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

class TrackTest {
    private static final long T0 = 1_000_000_000L;
    private static final double EPS = 1e-9;

    private static long at(long millis) {
        return T0 + millis * 1_000_000L;
    }

    @Test
    void springValueDependsOnlyOnTimestampNotFrameRate() {
        Motion spring = Motion.spring(Duration.ofMillis(400), 0.5);
        Track coarse = new Track(0.0);
        Track fine = new Track(0.0);
        coarse.retarget(1.0, spring, T0);
        fine.retarget(1.0, spring, T0);

        for (long millis = 16; millis < 250; millis += 16) {
            fine.advance(at(millis));
        }
        coarse.advance(at(250));
        fine.advance(at(250));

        assertEquals(coarse.value(), fine.value(), 1e-9);
    }

    @Test
    void underdampedSpringOvershootsAndCriticalAndOverdampedSettleExactly() {
        Track bouncy = new Track(0.0);
        bouncy.retarget(1.0, Motion.spring(Duration.ofMillis(400), 0.5), T0);
        bouncy.advance(at(231));
        assertTrue(bouncy.value() > 1.02, "expected overshoot but was " + bouncy.value());
        bouncy.advance(at(10_000));
        assertFalse(bouncy.active());
        assertEquals(1.0, bouncy.value(), 0.0);

        for (double bounce : new double[] {0.0, -1.0}) {
            Track calm = new Track(0.0);
            calm.retarget(1.0, Motion.spring(Duration.ofMillis(300), bounce), T0);
            for (long millis = 16; millis <= 3_000; millis += 16) {
                calm.advance(at(millis));
                assertTrue(calm.value() <= 1.0,
                    "bounce=" + bounce + " overshot to " + calm.value());
            }
            assertFalse(calm.active(), "bounce=" + bounce + " should have settled");
            assertEquals(1.0, calm.value(), 0.0);
        }
    }

    @Test
    void tweenEasesAndFinishesExactlyOnDuration() {
        Track track = new Track(0.0);
        track.retarget(10.0, Motion.tween(Duration.ofSeconds(1), Easing.LINEAR), T0);
        track.advance(at(500));
        assertEquals(5.0, track.value(), EPS);
        track.advance(at(1_000));
        assertFalse(track.active());
        assertEquals(10.0, track.value(), 0.0);

        Track snapping = new Track(3.0);
        snapping.retarget(7.0, Motion.tween(Duration.ZERO, Easing.EASE_IN), T0);
        assertFalse(snapping.active());
        assertEquals(7.0, snapping.value(), 0.0);
    }

    @Test
    void repeatedSameTargetRetargetDoesNotRestart() {
        Track track = new Track(0.0);
        Motion tween = Motion.tween(Duration.ofSeconds(2), Easing.LINEAR);
        track.retarget(100.0, tween, T0);
        track.advance(at(500));
        assertEquals(25.0, track.value(), EPS);

        // Same target with an equal motion, as a state-driven driver would repeat each frame.
        track.retarget(100.0, Motion.tween(Duration.ofSeconds(2), Easing.LINEAR), at(500));
        track.retarget(100.0, tween, at(600));
        track.advance(at(750));
        assertEquals(37.5, track.value(), EPS);
    }

    @Test
    void retargetSamplesOldTrajectoryAndPreservesVelocityIntoSpring() {
        // Tween -> spring: at 250 ms the linear tween is at 25 moving at 100/s.
        Track track = new Track(0.0);
        track.retarget(100.0, Motion.tween(Duration.ofSeconds(1), Easing.LINEAR), T0);
        track.advance(at(250));
        track.retarget(100.0, Motion.spring(Duration.ofMillis(400), 0.5), at(250));
        assertEquals(25.0, track.value(), EPS);
        track.advance(at(260));
        assertTrue(track.value() > 25.8,
            "velocity should carry the spring upward, was " + track.value());

        // Spring -> spring backwards: the value still rises briefly on retained velocity.
        Track spring = new Track(0.0);
        Motion motion = Motion.spring(Duration.ofMillis(300), 0.0);
        spring.retarget(100.0, motion, T0);
        spring.advance(at(30));
        double sampled = spring.value();
        spring.retarget(0.0, motion, at(30));
        assertEquals(sampled, spring.value(), EPS);
        spring.advance(at(31));
        assertTrue(spring.value() > sampled,
            "retained velocity should keep rising briefly: " + sampled + " -> " + spring.value());
    }

    @Test
    void keyframesRunFromCurrentValueWithPerSegmentEasing() {
        Track track = new Track(0.0);
        track.play(Keyframes.of(
            Keyframes.at(Duration.ofMillis(100), 10.0),
            Keyframes.at(Duration.ofMillis(300), 30.0, Easing.EASE_IN)), T0);
        track.advance(at(100));
        assertEquals(10.0, track.value(), EPS);
        track.advance(at(200));
        // EASE_IN at fraction 0.5 is 0.125: 10 + 20 * 0.125.
        assertEquals(12.5, track.value(), EPS);
        track.advance(at(300));
        assertFalse(track.active());
        assertEquals(30.0, track.value(), 0.0);
    }

    @Test
    void zeroFirstKeyframeJumpsImmediatelyAndKeyframesCarryVelocityIntoSpring() {
        Track track = new Track(5.0);
        track.play(Keyframes.of(
            Keyframes.at(Duration.ZERO, 7.0),
            Keyframes.at(Duration.ofMillis(200), 17.0)), T0);
        assertEquals(7.0, track.value(), EPS);
        track.advance(at(100));
        assertEquals(12.0, track.value(), EPS);

        // Linear keyframes at 250 ms: value 25, velocity 100/s into a spring.
        Track carried = new Track(0.0);
        carried.play(Keyframes.of(Keyframes.at(Duration.ofSeconds(1), 100.0)), T0);
        carried.advance(at(250));
        carried.retarget(100.0, Motion.spring(Duration.ofMillis(400), 0.5), at(250));
        assertEquals(25.0, carried.value(), EPS);
        carried.advance(at(260));
        assertTrue(carried.value() > 25.8, "was " + carried.value());
    }

    @Test
    void oppositeExtremeEndpointsStayFiniteAtEveryFraction() {
        // Tween across the full finite range: the difference overflows a
        // double, so t=0 and t=0.5 must still be exact and finite.
        Track tween = new Track(-1e308);
        tween.retarget(1e308, Motion.tween(Duration.ofSeconds(1), Easing.LINEAR), T0);
        assertEquals(-1e308, tween.value(), 0.0);
        tween.advance(at(500));
        assertEquals(0.0, tween.value(), 0.0);
        tween.advance(at(1_000));
        assertFalse(tween.active());
        assertEquals(1e308, tween.value(), 0.0);

        Track keyframed = new Track(1e308);
        keyframed.play(Keyframes.of(
            Keyframes.at(Duration.ZERO, -1e308),
            Keyframes.at(Duration.ofSeconds(1), 1e308)), T0);
        assertEquals(-1e308, keyframed.value(), 0.0);
        keyframed.advance(at(500));
        assertEquals(0.0, keyframed.value(), 0.0);

        // Spring in normalized coordinates: finite throughout, settles exactly.
        Track spring = new Track(-1e308);
        spring.retarget(1e308, Motion.spring(Duration.ofMillis(400), 0.0), T0);
        assertEquals(-1e308, spring.value(), 0.0);
        spring.advance(at(200));
        assertTrue(Double.isFinite(spring.value()));
        assertTrue(spring.value() > -1e308 && spring.value() < 1e308);
        spring.advance(at(10_000));
        assertFalse(spring.active());
        assertEquals(1e308, spring.value(), 0.0);
    }

    @Test
    void extremeOverdampingIsFiniteAndEventuallySettles() {
        Track track = new Track(0.0);
        track.retarget(1.0, Motion.spring(Duration.ofMillis(300), -1e8), T0);
        track.advance(at(10_000));
        assertTrue(Double.isFinite(track.value()));
        assertTrue(track.active());
        assertTrue(track.value() > 0.0 && track.value() < 0.001,
            "creep should barely move in 10 s, was " + track.value());
        track.advance(at(300_000_000_000L));
        assertFalse(track.active());
        assertEquals(1.0, track.value(), 0.0);
    }

    @Test
    void sparseAndDenseAdvanceSettleToTheSameTarget() {
        Motion spring = Motion.spring(Duration.ofMillis(400), 0.5);
        Track dense = new Track(0.0);
        dense.retarget(1.0, spring, T0);
        long stopMillis = -1;
        for (long millis = 16; millis <= 10_000; millis += 16) {
            dense.advance(at(millis));
            if (!dense.active()) {
                stopMillis = millis;
                break;
            }
        }
        assertTrue(stopMillis > 0, "dense spring should settle");
        assertEquals(1.0, dense.value(), 0.0);

        Track sparse = new Track(0.0);
        sparse.retarget(1.0, spring, T0);
        sparse.advance(at(stopMillis));
        assertFalse(sparse.active());
        assertEquals(dense.value(), sparse.value(), 0.0);
        // And a single jump far past the settle point agrees.
        sparse.advance(at(20_000));
        assertEquals(1.0, sparse.value(), 0.0);
    }

    @Test
    void snapToCancelsAnimation() {
        Track track = new Track(0.0);
        track.retarget(100.0, Motion.spring(Duration.ofMillis(400), 0.5), T0);
        track.advance(at(100));
        track.snapTo(42.0);
        assertFalse(track.active());
        assertEquals(42.0, track.value(), 0.0);
        track.advance(at(500));
        assertEquals(42.0, track.value(), 0.0);
    }

    @Test
    void invalidInputsAreRejected() {
        assertThrows(IllegalArgumentException.class,
            () -> Motion.spring(Duration.ZERO, 0.5));
        assertThrows(IllegalArgumentException.class,
            () -> Motion.spring(Duration.ofMillis(100), 1.0));
        assertThrows(IllegalArgumentException.class,
            () -> Motion.spring(Duration.ofMillis(100), Double.NaN));
        assertThrows(IllegalArgumentException.class,
            () -> Motion.spring(Duration.ofMillis(100), -1e9));
        assertThrows(IllegalArgumentException.class,
            () -> Motion.tween(Duration.ofMillis(-1), Easing.LINEAR));
        assertThrows(NullPointerException.class,
            () -> Motion.tween(Duration.ofMillis(100), null));
        assertThrows(IllegalArgumentException.class, () -> new Track(Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> Keyframes.of());
        assertThrows(IllegalArgumentException.class, () -> Keyframes.of(
            Keyframes.at(Duration.ofMillis(100), 1.0),
            Keyframes.at(Duration.ofMillis(100), 2.0)));
        assertThrows(IllegalArgumentException.class,
            () -> Keyframes.at(Duration.ofMillis(-1), 1.0).timeNanos());
    }
}
