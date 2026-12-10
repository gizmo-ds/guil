package dev.aika.guil.internal;

import dev.aika.guil.Align;

/**
 * Single-axis absolute-positioning math from Taffy's {@code src/compute/oof.rs}.
 *
 * <p>All coordinates are physical (left-to-right / top-to-bottom) and relative to the start of the
 * containing block's inset-resolution area. {@link Float#NaN} represents CSS {@code auto}.
 */
public record PositionedAxis(
    /** The size of the containing block in this axis ({@code cb_size}). */
    float size,
    /** Resolved inset on the physical start edge; {@code NaN} means {@code auto}. */
    float startInset,
    /** Resolved inset on the physical end edge; {@code NaN} means {@code auto}. */
    float endInset,
    /** Resolved margin on the physical start edge; {@code NaN} means {@code auto}. */
    float startMargin,
    /** Resolved margin on the physical end edge; {@code NaN} means {@code auto}. */
    float endMargin,
    /** Static position area plus the alignment to apply within it. */
    StaticPosition anchor,
    /** The box's resolved self-alignment in this axis. */
    Align alignment,
    /** Whether this is the inline axis of the containing block. */
    boolean inline,
    /** Whether the logical start edge of the containing block is the physical end edge. */
    boolean reversed,
    /** Whether the containing block is a scroll container which scrolls in this axis. */
    boolean scroll
) {

    /** The physical edge of the static-position area an alignment keyword resolves to. */
    public enum Edge {
        START,
        CENTER,
        END
    }

    /**
     * The static position in a single axis: the alignment container ({@code start}/{@code end}
     * coordinates) plus the physical alignment keyword to apply to the box's margin box within
     * it.
     */
    public record StaticPosition(float start, float end, Edge edge, boolean safe) {

        /**
         * Translate the area by {@code delta}, keeping the alignment and safety unchanged. Used as
         * a candidate bubbles up the tree.
         */
        public StaticPosition translated(float delta) {
            return new StaticPosition(start + delta, end + delta, edge, safe);
        }
    }

    /** The resolved placement of the box's border box and its auto margins. */
    public record Placement(float offset, float startMargin, float endMargin) {
    }

    /** A resolved {@code [start, end]} interval. */
    private record Line(float start, float end) {
    }

    /**
     * The stretch-fit size of the box's border box: the inset-modified containing block minus the
     * non-auto margins (auto margins treated as zero), clamped at zero.
     */
    float stretchSize() {
        Line imcb = insetModifiedContainingBlock();
        float nonAutoMarginSum = FloatMath.or(startMargin, 0f) + FloatMath.or(endMargin, 0f);
        return FloatMath.f32Max(imcb.end - imcb.start - nonAutoMarginSum, 0f);
    }

    /** Whether both insets are specified (upstream {@code no_auto_inset}). */
    boolean bothInsetsSpecified() {
        return !Float.isNaN(startInset) && !Float.isNaN(endInset);
    }

    /**
     * Whether an {@code auto} size in this axis is the stretch-fit size rather than fit-content.
     *
     * @param replacedOrTable {@code true} for replaced boxes or tables, which never stretch by
     *                        default
     */
    boolean stretchesAutoSize(boolean replacedOrTable) {
        return bothInsetsSpecified() && (alignment == Align.STRETCH || alignment == Align.AUTO && !replacedOrTable);
    }

    /**
     * Resolve the box's auto margins and physical border-box offset given its final border-box
     * size.
     */
    Placement place(float boxSize) {
        Line imcb = insetModifiedContainingBlock();
        Line margin = resolveMargins(boxSize, imcb);
        float offset = position(boxSize, margin, imcb);
        return new Placement(offset, margin.start, margin.end);
    }

    /** The physical edge corresponding to the logical start edge of the containing block. */
    private Edge startEdge() {
        return reversed ? Edge.END : Edge.START;
    }

    /** The physical edge corresponding to the logical end edge of the containing block. */
    private Edge endEdge() {
        return reversed ? Edge.START : Edge.END;
    }

    /**
     * The inset-modified containing block (IMCB) in this axis.
     *
     * <p>See <a href="https://www.w3.org/TR/css-position-3/#resolving-insets">CSS Position 3
     * &sect;resolving-insets</a>.
     */
    private Line insetModifiedContainingBlock() {
        float imcbStart;
        float imcbEnd;
        Edge weakerEdge;
        boolean startAuto = Float.isNaN(startInset);
        boolean endAuto = Float.isNaN(endInset);

        if (!startAuto && !endAuto) {
            imcbStart = startInset;
            imcbEnd = size - endInset;
            weakerEdge = endEdge();
        } else if (!startAuto) {
            // A lone auto inset resolves to zero and is the weaker inset.
            imcbStart = startInset;
            imcbEnd = size;
            weakerEdge = Edge.END;
        } else if (!endAuto) {
            imcbStart = 0.0f;
            imcbEnd = size - endInset;
            weakerEdge = Edge.START;
        } else {
            // Both insets are auto: resolve them from the static-position rectangle and the
            // alignment within it.
            imcbStart = 0.0f;
            imcbEnd = 0.0f;
            switch (anchor.edge()) {
                case START -> {
                    imcbStart = anchor.start();
                    imcbEnd = size;
                }
                case END -> {
                    imcbStart = 0.0f;
                    imcbEnd = anchor.end();
                }
                case CENTER -> {
                    // Center the IMCB on the static-position rectangle's center, bounded by the
                    // nearer edge of the containing block.
                    float center = (anchor.start() + anchor.end()) / 2.0f;
                    float startDistance = center;
                    float endDistance = size - center;
                    if (Math.abs(startDistance) <= Math.abs(endDistance)) {
                        imcbStart = 0.0f;
                        imcbEnd = 2.0f * startDistance;
                    } else {
                        imcbStart = size - 2.0f * endDistance;
                        imcbEnd = size;
                    }
                }
            }
            weakerEdge = endEdge();
        }

        // Overconstrained insets: reduce the weaker inset to bring the IMCB size up to zero.
        if (imcbEnd < imcbStart) {
            if (weakerEdge == Edge.START) {
                imcbStart = imcbEnd;
            } else {
                imcbEnd = imcbStart;
            }
        }
        return new Line(imcbStart, imcbEnd);
    }

    /**
     * Resolve the box's auto margins given its final size.
     *
     * <p>See <a href="https://www.w3.org/TR/css-position-3/#abspos-margins">CSS Position 3
     * &sect;abspos-margins</a>.
     */
    private Line resolveMargins(float boxSize, Line imcb) {
        float freeSpace = imcb.end - imcb.start - boxSize;
        boolean startAuto = Float.isNaN(startMargin);
        boolean endAuto = Float.isNaN(endMargin);

        if (!startAuto && !endAuto) {
            return new Line(startMargin, endMargin);
        }
        // If either inset is auto then auto margins resolve to zero.
        if (!bothInsetsSpecified()) {
            return new Line(FloatMath.or(startMargin, 0f), FloatMath.or(endMargin, 0f));
        }
        if (!startAuto) {
            // start specified, end auto
            return new Line(startMargin, freeSpace - startMargin);
        }
        if (!endAuto) {
            // start auto, end specified
            return new Line(freeSpace - endMargin, endMargin);
        }
        // Both auto. In the inline axis, negative free space is absorbed entirely by the end
        // margin.
        if (freeSpace < 0.0f && inline) {
            return reversed ? new Line(freeSpace, 0.0f) : new Line(0.0f, freeSpace);
        }
        return new Line(freeSpace / 2.0f, freeSpace / 2.0f);
    }

    /**
     * Compute the physical start of the box's border box given its final size and resolved
     * margins.
     *
     * <p>See <a href="https://www.w3.org/TR/css-position-3/#abspos-alignment">CSS Position 3
     * &sect;abspos-alignment</a>.
     */
    private float position(float boxSize, Line margin, Line imcb) {
        boolean startAuto = Float.isNaN(startInset);
        boolean endAuto = Float.isNaN(endInset);

        if (startAuto && endAuto) {
            // Both insets are auto: static alignment, with safe overflow relative to the IMCB.
            StaticPosition sp = anchor;
            float marginBoxSize = boxSize + margin.start + margin.end;
            float offset = sp.safe() && marginBoxSize > imcb.end - imcb.start
                ? alignInLine(imcb, marginBoxSize, startEdge())
                : alignInLine(new Line(sp.start(), sp.end()), marginBoxSize, sp.edge());
            return offset + margin.start;
        }
        if (!startAuto && endAuto) {
            // One auto inset: the margin box is aligned to the edge of the stronger inset.
            return imcb.start + margin.start;
        }
        if (startAuto) {
            return imcb.end - boxSize - margin.end;
        }

        // Both insets specified. Auto margins have already absorbed all of the free space.
        if (Float.isNaN(startMargin) || Float.isNaN(endMargin)) {
            return imcb.start + margin.start;
        }

        float marginBoxSize = boxSize + margin.start + margin.end;
        float imcbSize = imcb.end - imcb.start;
        Edge edge = switch (Alignment.bareKeyword(alignment)) {
            case CENTER -> Edge.CENTER;
            case END, FLEX_END, SELF_END -> endEdge();
            default -> startEdge();
        };
        float aligned = alignInLine(imcb, marginBoxSize, edge);
        if (marginBoxSize <= imcbSize || alignment == Align.AUTO || Alignment.isUnsafe(alignment)) {
            return aligned + margin.start;
        }
        if (Alignment.isSafe(alignment)) return alignInLine(imcb, marginBoxSize, startEdge()) + margin.start;

        // Default safety allows overflow into the containing block and along the scrolling direction.
        float limitStart = scroll && reversed ? Float.NEGATIVE_INFINITY : Math.min(imcb.start, 0f);
        float limitEnd = scroll && !reversed ? Float.POSITIVE_INFINITY : Math.max(imcb.end, size);
        if (marginBoxSize <= limitEnd - limitStart) {
            return Math.max(Math.min(aligned, limitEnd - marginBoxSize), limitStart) + margin.start;
        }
        return alignInLine(new Line(limitStart, limitEnd), marginBoxSize, startEdge()) + margin.start;
    }

    /** Position a box of {@code size} within {@code container} aligned to {@code edge}. */
    private static float alignInLine(Line container, float size, Edge edge) {
        return switch (edge) {
            case START -> container.start;
            case END -> container.end - size;
            case CENTER -> (container.start + container.end - size) / 2.0f;
        };
    }

}
