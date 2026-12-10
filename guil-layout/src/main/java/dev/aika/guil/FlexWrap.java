package dev.aika.guil;

/** Line wrapping mode of a Flexbox container. */
public enum FlexWrap {
    NO_WRAP,
    WRAP,
    WRAP_REVERSE,
    /**
     * Wrap onto multiple lines and balance the main sizes of the lines, so that the lines are as equal as
     * possible in length rather than as full as possible. See CSS Flexbox Level 2 {@code flex-wrap: balance}.
     */
    BALANCE,
    /** {@link #BALANCE} with the cross-axis direction of the lines reversed, as {@link #WRAP_REVERSE}. */
    BALANCE_REVERSE;

    /** Whether this mode wraps items onto multiple lines. */
    public boolean isWrap() {
        return this != NO_WRAP;
    }

    /** Whether the cross-axis direction of the lines is reversed. */
    public boolean isReverse() {
        return this == WRAP_REVERSE || this == BALANCE_REVERSE;
    }

    /** Whether line lengths are balanced instead of filled greedily. */
    public boolean isBalance() {
        return this == BALANCE || this == BALANCE_REVERSE;
    }
}
