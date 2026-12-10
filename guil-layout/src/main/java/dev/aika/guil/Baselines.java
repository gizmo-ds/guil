package dev.aika.guil;

/** Vertical offsets of the first and last text baselines. NaN denotes an absent baseline. */
public record Baselines(float first, float last) {
    public static final Baselines NONE = new Baselines(Float.NaN, Float.NaN);

    public Baselines {
        if (Float.isInfinite(first) || Float.isInfinite(last)) {
            throw new IllegalArgumentException("Baseline offsets must be finite or NaN");
        }
    }
}
