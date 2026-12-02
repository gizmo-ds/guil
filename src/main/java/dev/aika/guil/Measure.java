package dev.aika.guil;

/**
 * Callback interface for computing the intrinsic content size of a leaf node.
 */
@FunctionalInterface
public interface Measure {

    /**
     * Measures the content size of a leaf node given known dimensions and available space.
     *
     * @param input measurement constraints
     * @return non-negative, finite content size
     */
    Size measure(MeasureInput input);
}
