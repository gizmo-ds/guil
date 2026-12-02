package dev.aika.guil.internal;

/**
 * Collapsible vertical margin set matching Taffy's {@code CollapsibleMarginSet}.
 */
public final class CollapsibleMarginSet {
    public static final CollapsibleMarginSet ZERO = new CollapsibleMarginSet(0.0f, 0.0f);

    public final float positive;
    public final float negative;

    public CollapsibleMarginSet(float positive, float negative) {
        this.positive = positive;
        this.negative = negative;
    }

    public static CollapsibleMarginSet fromMargin(float margin) {
        if (margin >= 0.0f) {
            return new CollapsibleMarginSet(margin, 0.0f);
        } else {
            return new CollapsibleMarginSet(0.0f, margin);
        }
    }

    public CollapsibleMarginSet collapseWithMargin(float margin) {
        if (margin >= 0.0f) {
            return new CollapsibleMarginSet(Math.max(this.positive, margin), this.negative);
        } else {
            return new CollapsibleMarginSet(this.positive, Math.min(this.negative, margin));
        }
    }

    public CollapsibleMarginSet collapseWithSet(CollapsibleMarginSet other) {
        return new CollapsibleMarginSet(
            Math.max(this.positive, other.positive),
            Math.min(this.negative, other.negative)
        );
    }

    public float resolve() {
        return positive + negative;
    }
}
