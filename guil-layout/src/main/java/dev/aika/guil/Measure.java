package dev.aika.guil;

/** Computes the finite, non-negative intrinsic content-box {@link Size} of a leaf node. */
@FunctionalInterface
public interface Measure {

    Size measure(MeasureInput input);

    /** Returns baseline offsets from the top of the final content box. */
    default Baselines baselines(MeasureInput input, Size contentBox) {
        return Baselines.NONE;
    }
}
