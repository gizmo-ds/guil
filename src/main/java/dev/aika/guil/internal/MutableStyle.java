package dev.aika.guil.internal;

import com.google.common.collect.ImmutableList;
import dev.aika.guil.*;

import java.util.Objects;

/**
 * Internal mutable style storage held by {@link Node} to avoid full style copies on fluent setters.
 */
public final class MutableStyle {

    public Display display = Display.FLEX;
    public Direction direction = Direction.INHERIT;
    public Position position = Position.RELATIVE;
    public BoxSizing boxSizing = BoxSizing.BORDER_BOX;
    public boolean itemIsTable = false;
    public boolean itemIsReplaced = false;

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
    public float flexGrow = 0.0f;
    public float flexShrink = 1.0f;
    public Length flexBasis = Length.AUTO;

    public GridTemplate columnTemplate = GridTemplate.empty();
    public GridTemplate rowTemplate = GridTemplate.empty();
    public ImmutableList<Track> autoColumns = ImmutableList.of();
    public ImmutableList<Track> autoRows = ImmutableList.of();
    public GridAutoFlow gridAutoFlow = GridAutoFlow.ROW;
    public ImmutableList<GridArea> gridAreas = ImmutableList.of();

    public GridPlacement gridColumnStart = GridPlacement.auto();
    public GridPlacement gridColumnEnd = GridPlacement.auto();
    public GridPlacement gridRowStart = GridPlacement.auto();
    public GridPlacement gridRowEnd = GridPlacement.auto();

    public MutableStyle() {
    }

    public MutableStyle(MutableStyle other) {
        copyFrom(other);
    }

    public void copyFrom(MutableStyle other) {
        this.display = other.display;
        this.direction = other.direction;
        this.position = other.position;
        this.boxSizing = other.boxSizing;
        this.itemIsTable = other.itemIsTable;
        this.itemIsReplaced = other.itemIsReplaced;

        this.overflowX = other.overflowX;
        this.overflowY = other.overflowY;
        this.scrollbarWidth = other.scrollbarWidth;

        this.width = other.width;
        this.height = other.height;
        this.minWidth = other.minWidth;
        this.minHeight = other.minHeight;
        this.maxWidth = other.maxWidth;
        this.maxHeight = other.maxHeight;
        this.aspectRatio = other.aspectRatio;

        this.insetTop = other.insetTop;
        this.insetRight = other.insetRight;
        this.insetBottom = other.insetBottom;
        this.insetLeft = other.insetLeft;

        this.marginTop = other.marginTop;
        this.marginRight = other.marginRight;
        this.marginBottom = other.marginBottom;
        this.marginLeft = other.marginLeft;

        this.paddingTop = other.paddingTop;
        this.paddingRight = other.paddingRight;
        this.paddingBottom = other.paddingBottom;
        this.paddingLeft = other.paddingLeft;

        this.borderTop = other.borderTop;
        this.borderRight = other.borderRight;
        this.borderBottom = other.borderBottom;
        this.borderLeft = other.borderLeft;

        this.gapX = other.gapX;
        this.gapY = other.gapY;

        this.alignItems = other.alignItems;
        this.alignSelf = other.alignSelf;
        this.justifyItems = other.justifyItems;
        this.justifySelf = other.justifySelf;
        this.alignContent = other.alignContent;
        this.justifyContent = other.justifyContent;
        this.textAlign = other.textAlign;

        this.flexDirection = other.flexDirection;
        this.flexWrap = other.flexWrap;
        this.flexGrow = other.flexGrow;
        this.flexShrink = other.flexShrink;
        this.flexBasis = other.flexBasis;

        this.columnTemplate = other.columnTemplate;
        this.rowTemplate = other.rowTemplate;
        this.autoColumns = other.autoColumns;
        this.autoRows = other.autoRows;
        this.gridAutoFlow = other.gridAutoFlow;
        this.gridAreas = other.gridAreas;

        this.gridColumnStart = other.gridColumnStart;
        this.gridColumnEnd = other.gridColumnEnd;
        this.gridRowStart = other.gridRowStart;
        this.gridRowEnd = other.gridRowEnd;
    }

    public boolean equalsStyle(MutableStyle other) {
        if (this == other) return true;
        return display == other.display
            && direction == other.direction
            && position == other.position
            && boxSizing == other.boxSizing
            && itemIsTable == other.itemIsTable
            && itemIsReplaced == other.itemIsReplaced
            && overflowX == other.overflowX
            && overflowY == other.overflowY
            && Float.floatToIntBits(scrollbarWidth) == Float.floatToIntBits(other.scrollbarWidth)
            && Objects.equals(width, other.width)
            && Objects.equals(height, other.height)
            && Objects.equals(minWidth, other.minWidth)
            && Objects.equals(minHeight, other.minHeight)
            && Objects.equals(maxWidth, other.maxWidth)
            && Objects.equals(maxHeight, other.maxHeight)
            && Float.floatToIntBits(aspectRatio) == Float.floatToIntBits(other.aspectRatio)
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
            && Float.floatToIntBits(flexGrow) == Float.floatToIntBits(other.flexGrow)
            && Float.floatToIntBits(flexShrink) == Float.floatToIntBits(other.flexShrink)
            && Objects.equals(flexBasis, other.flexBasis)
            && Objects.equals(columnTemplate, other.columnTemplate)
            && Objects.equals(rowTemplate, other.rowTemplate)
            && Objects.equals(autoColumns, other.autoColumns)
            && Objects.equals(autoRows, other.autoRows)
            && gridAutoFlow == other.gridAutoFlow
            && Objects.equals(gridAreas, other.gridAreas)
            && Objects.equals(gridColumnStart, other.gridColumnStart)
            && Objects.equals(gridColumnEnd, other.gridColumnEnd)
            && Objects.equals(gridRowStart, other.gridRowStart)
            && Objects.equals(gridRowEnd, other.gridRowEnd);
    }

    public int styleHashCode() {
        int h = Objects.hash(
            display, direction, position, boxSizing, itemIsTable, itemIsReplaced,
            overflowX, overflowY, Float.floatToIntBits(scrollbarWidth),
            width, height, minWidth, minHeight, maxWidth, maxHeight, Float.floatToIntBits(aspectRatio)
        );
        h = 31 * h + Objects.hash(
            insetTop, insetRight, insetBottom, insetLeft,
            marginTop, marginRight, marginBottom, marginLeft,
            paddingTop, paddingRight, paddingBottom, paddingLeft,
            borderTop, borderRight, borderBottom, borderLeft,
            gapX, gapY
        );
        h = 31 * h + Objects.hash(
            alignItems, alignSelf, justifyItems, justifySelf, alignContent, justifyContent, textAlign,
            flexDirection, flexWrap, Float.floatToIntBits(flexGrow), Float.floatToIntBits(flexShrink), flexBasis
        );
        h = 31 * h + Objects.hash(
            columnTemplate, rowTemplate, autoColumns, autoRows, gridAutoFlow, gridAreas,
            gridColumnStart, gridColumnEnd, gridRowStart, gridRowEnd
        );
        return h;
    }
}
