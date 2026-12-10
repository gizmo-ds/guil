package dev.aika.guil.internal;

import dev.aika.guil.*;

import java.util.List;
import java.util.Objects;

/**
 * Internal mutable style storage shared by {@link Node} and {@link LayoutStyle}.
 */
public final class MutableStyle implements Cloneable {

    public Display display = Display.FLEX;
    public Direction direction = Direction.INHERIT;
    public Position position = Position.STATIC;
    public Contain contain = Contain.NONE;
    public BoxSizing boxSizing = BoxSizing.BORDER_BOX;
    public boolean itemIsTable = false;
    public boolean itemIsReplaced = false;
    public boolean itemIsCompressibleReplaced = false;

    public boolean isCompressibleReplaced() {
        return itemIsReplaced || itemIsCompressibleReplaced;
    }

    public Overflow overflowX = Overflow.VISIBLE;
    public Overflow overflowY = Overflow.VISIBLE;
    public float scrollbarWidth = 0.0f;

    public Length width = Length.AUTO;
    public Length height = Length.AUTO;
    public Length minWidth = Length.AUTO;
    public Length minHeight = Length.AUTO;
    public Length maxWidth = Length.AUTO;
    public Length maxHeight = Length.AUTO;
    public float aspectRatio = Float.NaN;

    public Length insetTop = Length.AUTO;
    public Length insetRight = Length.AUTO;
    public Length insetBottom = Length.AUTO;
    public Length insetLeft = Length.AUTO;

    public Length marginTop = Length.ZERO;
    public Length marginRight = Length.ZERO;
    public Length marginBottom = Length.ZERO;
    public Length marginLeft = Length.ZERO;

    public Length paddingTop = Length.ZERO;
    public Length paddingRight = Length.ZERO;
    public Length paddingBottom = Length.ZERO;
    public Length paddingLeft = Length.ZERO;

    public Length borderTop = Length.ZERO;
    public Length borderRight = Length.ZERO;
    public Length borderBottom = Length.ZERO;
    public Length borderLeft = Length.ZERO;

    public Length gapX = Length.ZERO;
    public Length gapY = Length.ZERO;

    public Align alignItems = Align.AUTO;
    public Align alignSelf = Align.AUTO;
    public Align justifyItems = Align.AUTO;
    public Align justifySelf = Align.AUTO;
    public Justify alignContent = Justify.AUTO;
    public Justify justifyContent = Justify.AUTO;
    public TextAlign textAlign = TextAlign.AUTO;

    public FlexDirection flexDirection = FlexDirection.ROW;
    public FlexWrap flexWrap = FlexWrap.NO_WRAP;
    /** Minimum line count for balancing and divisor for cross-axis space when wrapping. */
    public int flexLineCount = 1;
    public float flexGrow = 0.0f;
    public float flexShrink = 1.0f;
    public Length flexBasis = Length.AUTO;

    public GridTemplate columnTemplate = GridTemplate.empty();
    public GridTemplate rowTemplate = GridTemplate.empty();
    public List<Track> autoColumns = List.of();
    public List<Track> autoRows = List.of();
    public GridAutoFlow gridAutoFlow = GridAutoFlow.ROW;
    public List<GridArea> gridAreas = List.of();
    /**
     * Row count of the {@code grid-template-areas} template. May exceed the extent of the named
     * areas because trailing cells may be anonymous ({@code .}).
     */
    public int gridTemplateAreaRowCount = 0;
    /** Column count of the {@code grid-template-areas} template (see {@link #gridTemplateAreaRowCount}). */
    public int gridTemplateAreaColumnCount = 0;

    public GridPlacement gridColumnStart = GridPlacement.auto();
    public GridPlacement gridColumnEnd = GridPlacement.auto();
    public GridPlacement gridRowStart = GridPlacement.auto();
    public GridPlacement gridRowEnd = GridPlacement.auto();

    public MutableStyle copy() {
        try {
            return (MutableStyle) super.clone();
        } catch (CloneNotSupportedException e) {
            throw new AssertionError(e);
        }
    }

    private static boolean diffFloat(float a, float b) {
        return Float.floatToIntBits(a) != Float.floatToIntBits(b);
    }

    public boolean setDisplay(Display v) {
        StyleValidator.nonNull(v, "display");
        if (display == v) return false;
        display = v;
        return true;
    }

    public boolean setDirection(Direction v) {
        StyleValidator.nonNull(v, "direction");
        if (direction == v) return false;
        direction = v;
        return true;
    }

    public boolean setPosition(Position v) {
        StyleValidator.nonNull(v, "position");
        if (position == v) return false;
        position = v;
        return true;
    }

    public boolean setBoxSizing(BoxSizing v) {
        StyleValidator.nonNull(v, "boxSizing");
        if (boxSizing == v) return false;
        boxSizing = v;
        return true;
    }

    public boolean setContain(Contain v) {
        StyleValidator.nonNull(v, "contain");
        if (contain == v) return false;
        contain = v;
        return true;
    }

    public boolean setOverflow(Overflow x, Overflow y) {
        StyleValidator.nonNull(x, "overflowX");
        StyleValidator.nonNull(y, "overflowY");
        if (overflowX == x && overflowY == y) return false;
        overflowX = x;
        overflowY = y;
        return true;
    }

    public boolean setOverflowX(Overflow x) {
        StyleValidator.nonNull(x, "overflowX");
        if (overflowX == x) return false;
        overflowX = x;
        return true;
    }

    public boolean setOverflowY(Overflow y) {
        StyleValidator.nonNull(y, "overflowY");
        if (overflowY == y) return false;
        overflowY = y;
        return true;
    }

    public boolean setScrollbarWidth(float v) {
        v = StyleValidator.requireNonNegativeFinite(v, "scrollbarWidth");
        if (!diffFloat(scrollbarWidth, v)) return false;
        scrollbarWidth = v;
        return true;
    }

    public boolean setWidth(Length v) {
        StyleValidator.requireSize(v, "width");
        if (width.equals(v)) return false;
        width = v;
        return true;
    }

    public boolean setHeight(Length v) {
        StyleValidator.requireSize(v, "height");
        if (height.equals(v)) return false;
        height = v;
        return true;
    }

    public boolean setMinWidth(Length v) {
        StyleValidator.requireLengthAllowAutoNonNegative(v, "minWidth");
        if (minWidth.equals(v)) return false;
        minWidth = v;
        return true;
    }

    public boolean setMinHeight(Length v) {
        StyleValidator.requireLengthAllowAutoNonNegative(v, "minHeight");
        if (minHeight.equals(v)) return false;
        minHeight = v;
        return true;
    }

    public boolean setMaxWidth(Length v) {
        StyleValidator.requireLengthAllowAutoNonNegative(v, "maxWidth");
        if (maxWidth.equals(v)) return false;
        maxWidth = v;
        return true;
    }

    public boolean setMaxHeight(Length v) {
        StyleValidator.requireLengthAllowAutoNonNegative(v, "maxHeight");
        if (maxHeight.equals(v)) return false;
        maxHeight = v;
        return true;
    }

    public boolean setAspectRatio(float ratio) {
        float v = StyleValidator.requirePositiveFinite(ratio, "aspectRatio");
        if (!Float.isNaN(aspectRatio) && !diffFloat(aspectRatio, v)) return false;
        aspectRatio = v;
        return true;
    }

    public boolean clearAspectRatio() {
        if (Float.isNaN(aspectRatio)) return false;
        aspectRatio = Float.NaN;
        return true;
    }

    public boolean setGapX(Length v) {
        StyleValidator.requireLengthNoAutoNonNegative(v, "gapX");
        if (gapX.equals(v)) return false;
        gapX = v;
        return true;
    }

    public boolean setGapY(Length v) {
        StyleValidator.requireLengthNoAutoNonNegative(v, "gapY");
        if (gapY.equals(v)) return false;
        gapY = v;
        return true;
    }

    public boolean setPadding(Length top, Length right, Length bottom, Length left) {
        StyleValidator.requireLengthNoAutoNonNegative(top, "paddingTop");
        StyleValidator.requireLengthNoAutoNonNegative(right, "paddingRight");
        StyleValidator.requireLengthNoAutoNonNegative(bottom, "paddingBottom");
        StyleValidator.requireLengthNoAutoNonNegative(left, "paddingLeft");
        if (paddingTop.equals(top) && paddingRight.equals(right)
            && paddingBottom.equals(bottom) && paddingLeft.equals(left)) return false;
        paddingTop = top;
        paddingRight = right;
        paddingBottom = bottom;
        paddingLeft = left;
        return true;
    }

    public boolean setPadding(int side, Length v) {
        StyleValidator.requireLengthNoAutoNonNegative(v, "padding");
        if (side == 0) { if (paddingTop.equals(v)) return false; paddingTop = v; }
        else if (side == 1) { if (paddingRight.equals(v)) return false; paddingRight = v; }
        else if (side == 2) { if (paddingBottom.equals(v)) return false; paddingBottom = v; }
        else { if (paddingLeft.equals(v)) return false; paddingLeft = v; }
        return true;
    }

    public boolean setBorder(Length top, Length right, Length bottom, Length left) {
        StyleValidator.requireLengthNoAutoNonNegative(top, "borderTop");
        StyleValidator.requireLengthNoAutoNonNegative(right, "borderRight");
        StyleValidator.requireLengthNoAutoNonNegative(bottom, "borderBottom");
        StyleValidator.requireLengthNoAutoNonNegative(left, "borderLeft");
        if (borderTop.equals(top) && borderRight.equals(right)
            && borderBottom.equals(bottom) && borderLeft.equals(left)) return false;
        borderTop = top;
        borderRight = right;
        borderBottom = bottom;
        borderLeft = left;
        return true;
    }

    public boolean setBorder(int side, Length v) {
        StyleValidator.requireLengthNoAutoNonNegative(v, "border");
        if (side == 0) { if (borderTop.equals(v)) return false; borderTop = v; }
        else if (side == 1) { if (borderRight.equals(v)) return false; borderRight = v; }
        else if (side == 2) { if (borderBottom.equals(v)) return false; borderBottom = v; }
        else { if (borderLeft.equals(v)) return false; borderLeft = v; }
        return true;
    }

    /**
     * Resolves the four padding edges against {@code base}, treating {@code auto} as zero.
     *
     * @param base the percentage basis (the containing block's width)
     */
    public Edges resolvePadding(float base) {
        return FloatMath.resolveEdgesOrZero(paddingTop, paddingRight, paddingBottom, paddingLeft, base);
    }

    /**
     * Resolves the four border widths against {@code base}, treating {@code auto} as zero.
     *
     * @param base the percentage basis (the containing block's width)
     */
    public Edges resolveBorder(float base) {
        return FloatMath.resolveEdgesOrZero(borderTop, borderRight, borderBottom, borderLeft, base);
    }

    public boolean setMargin(Length top, Length right, Length bottom, Length left) {
        StyleValidator.requireLengthAllowAuto(top, "marginTop");
        StyleValidator.requireLengthAllowAuto(right, "marginRight");
        StyleValidator.requireLengthAllowAuto(bottom, "marginBottom");
        StyleValidator.requireLengthAllowAuto(left, "marginLeft");
        if (marginTop.equals(top) && marginRight.equals(right)
            && marginBottom.equals(bottom) && marginLeft.equals(left)) return false;
        marginTop = top;
        marginRight = right;
        marginBottom = bottom;
        marginLeft = left;
        return true;
    }

    public boolean setMargin(int side, Length v) {
        StyleValidator.requireLengthAllowAuto(v, "margin");
        if (side == 0) { if (marginTop.equals(v)) return false; marginTop = v; }
        else if (side == 1) { if (marginRight.equals(v)) return false; marginRight = v; }
        else if (side == 2) { if (marginBottom.equals(v)) return false; marginBottom = v; }
        else { if (marginLeft.equals(v)) return false; marginLeft = v; }
        return true;
    }

    public boolean setInset(Length top, Length right, Length bottom, Length left) {
        StyleValidator.requireLengthAllowAuto(top, "top");
        StyleValidator.requireLengthAllowAuto(right, "right");
        StyleValidator.requireLengthAllowAuto(bottom, "bottom");
        StyleValidator.requireLengthAllowAuto(left, "left");
        if (insetTop.equals(top) && insetRight.equals(right)
            && insetBottom.equals(bottom) && insetLeft.equals(left)) return false;
        insetTop = top;
        insetRight = right;
        insetBottom = bottom;
        insetLeft = left;
        return true;
    }

    public boolean setInset(int side, Length v) {
        StyleValidator.requireLengthAllowAuto(v, "inset");
        if (side == 0) { if (insetTop.equals(v)) return false; insetTop = v; }
        else if (side == 1) { if (insetRight.equals(v)) return false; insetRight = v; }
        else if (side == 2) { if (insetBottom.equals(v)) return false; insetBottom = v; }
        else { if (insetLeft.equals(v)) return false; insetLeft = v; }
        return true;
    }

    public boolean center() {
        if (display == Display.GRID) {
            if (justifyItems == Align.CENTER && alignItems == Align.CENTER) return false;
            justifyItems = Align.CENTER;
            alignItems = Align.CENTER;
            return true;
        }
        if (justifyContent == Justify.CENTER && alignItems == Align.CENTER) return false;
        justifyContent = Justify.CENTER;
        alignItems = Align.CENTER;
        return true;
    }

    public boolean setAlignItems(Align v) {
        StyleValidator.nonNull(v, "alignItems");
        if (alignItems == v) return false;
        alignItems = v;
        return true;
    }

    public boolean setAlignSelf(Align v) {
        StyleValidator.nonNull(v, "alignSelf");
        if (alignSelf == v) return false;
        alignSelf = v;
        return true;
    }

    public boolean setJustifyItems(Align v) {
        StyleValidator.nonNull(v, "justifyItems");
        if (justifyItems == v) return false;
        justifyItems = v;
        return true;
    }

    public boolean setJustifySelf(Align v) {
        StyleValidator.nonNull(v, "justifySelf");
        if (justifySelf == v) return false;
        justifySelf = v;
        return true;
    }

    public boolean setAlignContent(Justify v) {
        StyleValidator.nonNull(v, "alignContent");
        if (alignContent == v) return false;
        alignContent = v;
        return true;
    }

    public boolean setJustifyContent(Justify v) {
        StyleValidator.nonNull(v, "justifyContent");
        if (justifyContent == v) return false;
        justifyContent = v;
        return true;
    }

    public boolean setTextAlign(TextAlign v) {
        StyleValidator.nonNull(v, "textAlign");
        if (textAlign == v) return false;
        textAlign = v;
        return true;
    }

    public boolean setFlexDirection(FlexDirection v) {
        StyleValidator.nonNull(v, "flexDirection");
        if (flexDirection == v) return false;
        flexDirection = v;
        return true;
    }

    public boolean setFlexWrap(FlexWrap v) {
        StyleValidator.nonNull(v, "flexWrap");
        if (flexWrap == v) return false;
        flexWrap = v;
        return true;
    }

    public boolean setFlexLineCount(int v) {
        if (v < 1) {
            throw new IllegalArgumentException("flexLineCount must be at least 1: " + v);
        }
        if (flexLineCount == v) return false;
        flexLineCount = v;
        return true;
    }

    public boolean grow(float factor) {
        float v = StyleValidator.requireNonNegativeFinite(factor, "grow");
        Length nextBasis = flexBasis.isAuto() ? Length.percent(0.0f) : flexBasis;
        if (!diffFloat(flexGrow, v) && flexBasis.equals(nextBasis)) return false;
        flexGrow = v;
        flexBasis = nextBasis;
        return true;
    }

    public boolean setFlexGrow(float v) {
        v = StyleValidator.requireNonNegativeFinite(v, "flexGrow");
        if (!diffFloat(flexGrow, v)) return false;
        flexGrow = v;
        return true;
    }

    public boolean setFlexShrink(float v) {
        v = StyleValidator.requireNonNegativeFinite(v, "flexShrink");
        if (!diffFloat(flexShrink, v)) return false;
        flexShrink = v;
        return true;
    }

    public boolean setFlexBasis(Length v) {
        StyleValidator.requireNonNegativeLength(v, "flexBasis");
        if (flexBasis.equals(v)) return false;
        flexBasis = v;
        return true;
    }

    public boolean setColumnTemplate(GridTemplate template) {
        StyleValidator.nonNull(template, "columnTemplate");
        if (columnTemplate.equals(template)) return false;
        columnTemplate = template;
        return true;
    }

    public boolean setRowTemplate(GridTemplate template) {
        StyleValidator.nonNull(template, "rowTemplate");
        if (rowTemplate.equals(template)) return false;
        rowTemplate = template;
        return true;
    }

    public boolean setColumnTracks(Track... tracks) {
        return setColumnTemplate(toTrackTemplate(tracks));
    }

    public boolean setRowTracks(Track... tracks) {
        return setRowTemplate(toTrackTemplate(tracks));
    }

    public boolean setColumns(int count) {
        if (count <= 0) {
            throw new IllegalArgumentException("columns count must be positive: " + count);
        }
        GridTemplate.Entry[] entries = new GridTemplate.Entry[count];
        GridTemplate.Entry col = GridTemplate.track(Track.minmax(Track.px(0.0f), Track.fr(1.0f)));
        for (int i = 0; i < count; i++) {
            entries[i] = col;
        }
        return setColumnTemplate(GridTemplate.of(entries));
    }

    public boolean setGridColumnSpan(int count) {
        GridPlacement start = GridPlacement.auto();
        GridPlacement end = GridPlacement.span(count);
        if (gridColumnStart.equals(start) && gridColumnEnd.equals(end)) return false;
        gridColumnStart = start;
        gridColumnEnd = end;
        return true;
    }

    public boolean setGridRowSpan(int count) {
        GridPlacement start = GridPlacement.auto();
        GridPlacement end = GridPlacement.span(count);
        if (gridRowStart.equals(start) && gridRowEnd.equals(end)) return false;
        gridRowStart = start;
        gridRowEnd = end;
        return true;
    }

    public static GridTemplate toTrackTemplate(Track[] tracks) {
        StyleValidator.nonNull(tracks, "tracks");
        GridTemplate.Entry[] entries = new GridTemplate.Entry[tracks.length];
        for (int i = 0; i < tracks.length; i++) {
            entries[i] = GridTemplate.track(StyleValidator.nonNull(tracks[i], "track"));
        }
        return GridTemplate.of(entries);
    }

    public boolean equalsStyle(MutableStyle other) {
        if (this == other) return true;
        return display == other.display
            && direction == other.direction
            && position == other.position
            && contain == other.contain
            && boxSizing == other.boxSizing
            && itemIsTable == other.itemIsTable
            && itemIsReplaced == other.itemIsReplaced
            && itemIsCompressibleReplaced == other.itemIsCompressibleReplaced
            && overflowX == other.overflowX
            && overflowY == other.overflowY
            && !diffFloat(scrollbarWidth, other.scrollbarWidth)
            && Objects.equals(width, other.width)
            && Objects.equals(height, other.height)
            && Objects.equals(minWidth, other.minWidth)
            && Objects.equals(minHeight, other.minHeight)
            && Objects.equals(maxWidth, other.maxWidth)
            && Objects.equals(maxHeight, other.maxHeight)
            && !diffFloat(aspectRatio, other.aspectRatio)
            && Objects.equals(insetTop, other.insetTop)
            && Objects.equals(insetRight, other.insetRight)
            && Objects.equals(insetBottom, other.insetBottom)
            && Objects.equals(insetLeft, other.insetLeft)
            && Objects.equals(marginTop, other.marginTop)
            && Objects.equals(marginRight, other.marginRight)
            && Objects.equals(marginBottom, other.marginBottom)
            && Objects.equals(marginLeft, other.marginLeft)
            && Objects.equals(paddingTop, other.paddingTop)
            && Objects.equals(paddingRight, other.paddingRight)
            && Objects.equals(paddingBottom, other.paddingBottom)
            && Objects.equals(paddingLeft, other.paddingLeft)
            && Objects.equals(borderTop, other.borderTop)
            && Objects.equals(borderRight, other.borderRight)
            && Objects.equals(borderBottom, other.borderBottom)
            && Objects.equals(borderLeft, other.borderLeft)
            && Objects.equals(gapX, other.gapX)
            && Objects.equals(gapY, other.gapY)
            && alignItems == other.alignItems
            && alignSelf == other.alignSelf
            && justifyItems == other.justifyItems
            && justifySelf == other.justifySelf
            && alignContent == other.alignContent
            && justifyContent == other.justifyContent
            && textAlign == other.textAlign
            && flexDirection == other.flexDirection
            && flexWrap == other.flexWrap
            && flexLineCount == other.flexLineCount
            && !diffFloat(flexGrow, other.flexGrow)
            && !diffFloat(flexShrink, other.flexShrink)
            && Objects.equals(flexBasis, other.flexBasis)
            && Objects.equals(columnTemplate, other.columnTemplate)
            && Objects.equals(rowTemplate, other.rowTemplate)
            && Objects.equals(autoColumns, other.autoColumns)
            && Objects.equals(autoRows, other.autoRows)
            && gridAutoFlow == other.gridAutoFlow
            && Objects.equals(gridAreas, other.gridAreas)
            && gridTemplateAreaRowCount == other.gridTemplateAreaRowCount
            && gridTemplateAreaColumnCount == other.gridTemplateAreaColumnCount
            && Objects.equals(gridColumnStart, other.gridColumnStart)
            && Objects.equals(gridColumnEnd, other.gridColumnEnd)
            && Objects.equals(gridRowStart, other.gridRowStart)
            && Objects.equals(gridRowEnd, other.gridRowEnd);
    }

    public int styleHashCode() {
        int h = 1;
        h = 31 * h + display.hashCode();
        h = 31 * h + direction.hashCode();
        h = 31 * h + position.hashCode();
        h = 31 * h + contain.hashCode();
        h = 31 * h + boxSizing.hashCode();
        h = 31 * h + (itemIsTable ? 1231 : 1237);
        h = 31 * h + (itemIsReplaced ? 1231 : 1237);
        h = 31 * h + (itemIsCompressibleReplaced ? 1231 : 1237);
        h = 31 * h + overflowX.hashCode();
        h = 31 * h + overflowY.hashCode();
        h = 31 * h + Float.floatToIntBits(scrollbarWidth);
        h = 31 * h + width.hashCode();
        h = 31 * h + height.hashCode();
        h = 31 * h + minWidth.hashCode();
        h = 31 * h + minHeight.hashCode();
        h = 31 * h + maxWidth.hashCode();
        h = 31 * h + maxHeight.hashCode();
        h = 31 * h + Float.floatToIntBits(aspectRatio);
        h = 31 * h + insetTop.hashCode();
        h = 31 * h + insetRight.hashCode();
        h = 31 * h + insetBottom.hashCode();
        h = 31 * h + insetLeft.hashCode();
        h = 31 * h + marginTop.hashCode();
        h = 31 * h + marginRight.hashCode();
        h = 31 * h + marginBottom.hashCode();
        h = 31 * h + marginLeft.hashCode();
        h = 31 * h + paddingTop.hashCode();
        h = 31 * h + paddingRight.hashCode();
        h = 31 * h + paddingBottom.hashCode();
        h = 31 * h + paddingLeft.hashCode();
        h = 31 * h + borderTop.hashCode();
        h = 31 * h + borderRight.hashCode();
        h = 31 * h + borderBottom.hashCode();
        h = 31 * h + borderLeft.hashCode();
        h = 31 * h + gapX.hashCode();
        h = 31 * h + gapY.hashCode();
        h = 31 * h + alignItems.hashCode();
        h = 31 * h + alignSelf.hashCode();
        h = 31 * h + justifyItems.hashCode();
        h = 31 * h + justifySelf.hashCode();
        h = 31 * h + alignContent.hashCode();
        h = 31 * h + justifyContent.hashCode();
        h = 31 * h + textAlign.hashCode();
        h = 31 * h + flexDirection.hashCode();
        h = 31 * h + flexWrap.hashCode();
        h = 31 * h + flexLineCount;
        h = 31 * h + Float.floatToIntBits(flexGrow);
        h = 31 * h + Float.floatToIntBits(flexShrink);
        h = 31 * h + flexBasis.hashCode();
        h = 31 * h + columnTemplate.hashCode();
        h = 31 * h + rowTemplate.hashCode();
        h = 31 * h + autoColumns.hashCode();
        h = 31 * h + autoRows.hashCode();
        h = 31 * h + gridAutoFlow.hashCode();
        h = 31 * h + gridAreas.hashCode();
        h = 31 * h + gridTemplateAreaRowCount;
        h = 31 * h + gridTemplateAreaColumnCount;
        h = 31 * h + gridColumnStart.hashCode();
        h = 31 * h + gridColumnEnd.hashCode();
        h = 31 * h + gridRowStart.hashCode();
        h = 31 * h + gridRowEnd.hashCode();
        return h;
    }
}
