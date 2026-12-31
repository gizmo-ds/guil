package dev.aika.guil.ui;

/** How a runtime presents changes in its main tree and overlays. */
public enum MotionPreference {
    /** Play animations as configured. */
    FULL,
    /** Keep finite opacity and background color tweens, but skip spatial motion, springs and loops. */
    REDUCED,
    /** Skip all built-in animation and keep the focused text caret steady. */
    OFF
}
