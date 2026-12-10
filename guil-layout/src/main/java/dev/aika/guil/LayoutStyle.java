package dev.aika.guil;

import dev.aika.guil.internal.MutableStyle;
import dev.aika.guil.internal.StyleValidator;

import java.util.List;
import java.util.Optional;

/** Immutable layout style value. */
public final class LayoutStyle {

    public static final LayoutStyle DEFAULT = new LayoutStyle(new MutableStyle());

    final MutableStyle data;

    private LayoutStyle(MutableStyle data) {
        this.data = data.copy();
    }

    static LayoutStyle fromMutable(MutableStyle mutable) {
        return new LayoutStyle(mutable);
    }

    public static Builder builder() {
        return new Builder();
    }

    public Builder toBuilder() {
        return new Builder(this.data);
    }

    public Display display() { return data.display; }
    public Direction direction() { return data.direction; }
    public Position position() { return data.position; }
    public Contain contain() { return data.contain; }
    public BoxSizing boxSizing() { return data.boxSizing; }
    public boolean itemIsTable() { return data.itemIsTable; }
    public boolean itemIsReplaced() { return data.itemIsReplaced; }
    public boolean itemIsCompressibleReplaced() { return data.itemIsCompressibleReplaced; }
    public Overflow overflowX() { return data.overflowX; }
    public Overflow overflowY() { return data.overflowY; }
    public float scrollbarWidth() { return data.scrollbarWidth; }

    public Length width() { return data.width; }
    public Length height() { return data.height; }
    public Length minWidth() { return data.minWidth; }
    public Length minHeight() { return data.minHeight; }
    public Length maxWidth() { return data.maxWidth; }
    public Length maxHeight() { return data.maxHeight; }
    public Optional<Float> aspectRatio() {
        return Float.isNaN(data.aspectRatio) ? Optional.empty() : Optional.of(data.aspectRatio);
    }

    public Length insetTop() { return data.insetTop; }
    public Length insetRight() { return data.insetRight; }
    public Length insetBottom() { return data.insetBottom; }
    public Length insetLeft() { return data.insetLeft; }

    public Length marginTop() { return data.marginTop; }
    public Length marginRight() { return data.marginRight; }
    public Length marginBottom() { return data.marginBottom; }
    public Length marginLeft() { return data.marginLeft; }

    public Length paddingTop() { return data.paddingTop; }
    public Length paddingRight() { return data.paddingRight; }
    public Length paddingBottom() { return data.paddingBottom; }
    public Length paddingLeft() { return data.paddingLeft; }

    public Length borderTop() { return data.borderTop; }
    public Length borderRight() { return data.borderRight; }
    public Length borderBottom() { return data.borderBottom; }
    public Length borderLeft() { return data.borderLeft; }

    public Length gapX() { return data.gapX; }
    public Length gapY() { return data.gapY; }

    public Align alignItems() { return data.alignItems; }
    public Align alignSelf() { return data.alignSelf; }
    public Align justifyItems() { return data.justifyItems; }
    public Align justifySelf() { return data.justifySelf; }
    public Justify alignContent() { return data.alignContent; }
    public Justify justifyContent() { return data.justifyContent; }
    public TextAlign textAlign() { return data.textAlign; }

    public FlexDirection flexDirection() { return data.flexDirection; }
    public FlexWrap flexWrap() { return data.flexWrap; }
    /**
     * Minimum line count for balanced wrapping. All wrapping modes use this count when
     * dividing definite cross-axis space for item measurement. Defaults to {@code 1}.
     */
    public int flexLineCount() { return data.flexLineCount; }
    public float flexGrow() { return data.flexGrow; }
    public float flexShrink() { return data.flexShrink; }
    public Length flexBasis() { return data.flexBasis; }

    public GridTemplate columnTemplate() { return data.columnTemplate; }
    public GridTemplate rowTemplate() { return data.rowTemplate; }
    public List<Track> autoColumns() { return data.autoColumns; }
    public List<Track> autoRows() { return data.autoRows; }
    public GridAutoFlow gridAutoFlow() { return data.gridAutoFlow; }
    public List<GridArea> gridAreas() { return data.gridAreas; }
    /**
     * Row count of the {@code grid-template-areas} template. Zero when only named areas are set.
     * Trailing rows of the template may be anonymous ({@code .}) and therefore have no
     * corresponding {@link GridArea}.
     */
    public int gridTemplateAreaRowCount() { return data.gridTemplateAreaRowCount; }
    /**
     * Column count of the {@code grid-template-areas} template. Zero when only named areas are set.
     * Trailing columns of the template may be anonymous ({@code .}) and therefore have no
     * corresponding {@link GridArea}.
     */
    public int gridTemplateAreaColumnCount() { return data.gridTemplateAreaColumnCount; }
    public GridPlacement gridColumnStart() { return data.gridColumnStart; }
    public GridPlacement gridColumnEnd() { return data.gridColumnEnd; }
    public GridPlacement gridRowStart() { return data.gridRowStart; }
    public GridPlacement gridRowEnd() { return data.gridRowEnd; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof LayoutStyle other)) return false;
        return data.equalsStyle(other.data);
    }

    @Override
    public int hashCode() {
        return data.styleHashCode();
    }

    /** Mutable builder for {@link LayoutStyle}. */
    public static final class Builder {
        private final MutableStyle m;

        Builder() {
            this.m = new MutableStyle();
        }

        Builder(MutableStyle source) {
            this.m = source.copy();
        }

        public Builder display(Display display) { m.setDisplay(display); return this; }
        public Builder direction(Direction direction) { m.setDirection(direction); return this; }
        public Builder position(Position position) { m.setPosition(position); return this; }
        public Builder contain(Contain contain) { m.setContain(contain); return this; }
        public Builder relative() { m.position = Position.RELATIVE; return this; }
        public Builder absolute() { m.position = Position.ABSOLUTE; return this; }
        public Builder boxSizing(BoxSizing boxSizing) { m.setBoxSizing(boxSizing); return this; }
        public Builder itemIsTable(boolean itemIsTable) { m.itemIsTable = itemIsTable; return this; }
        public Builder itemIsReplaced(boolean itemIsReplaced) { m.itemIsReplaced = itemIsReplaced; return this; }

        /** Applies compressible sizing rules to an intrinsically sized control. */
        public Builder itemIsCompressibleReplaced(boolean value) { m.itemIsCompressibleReplaced = value; return this; }

        public Builder overflow(Overflow overflow) {
            StyleValidator.nonNull(overflow, "overflow");
            m.setOverflow(overflow, overflow);
            return this;
        }
        public Builder overflow(Overflow x, Overflow y) { m.setOverflow(x, y); return this; }
        public Builder overflowX(Overflow overflowX) { m.setOverflowX(overflowX); return this; }
        public Builder overflowY(Overflow overflowY) { m.setOverflowY(overflowY); return this; }
        public Builder scrollbarWidth(float scrollbarWidth) { m.setScrollbarWidth(scrollbarWidth); return this; }

        public Builder size(float width, float height) { return width(width).height(height); }
        public Builder size(Length width, Length height) { return width(width).height(height); }
        public Builder size(Length width, float height) { return width(width).height(height); }
        public Builder size(float width, Length height) { return width(width).height(height); }

        public Builder width(float width) { return width(Length.px(width)); }
        public Builder width(Length width) { m.setWidth(width); return this; }
        public Builder height(float height) { return height(Length.px(height)); }
        public Builder height(Length height) { m.setHeight(height); return this; }
        public Builder widthPercent(float percent) { return width(Length.percent(percent)); }
        public Builder heightPercent(float percent) { return height(Length.percent(percent)); }
        public Builder fill() { return fillWidth().fillHeight(); }
        public Builder fillWidth() { return widthPercent(100.0f); }
        public Builder fillHeight() { return heightPercent(100.0f); }

        public Builder minSize(float width, float height) { return minWidth(width).minHeight(height); }
        public Builder minSize(Length width, Length height) { return minWidth(width).minHeight(height); }
        public Builder minSize(Length width, float height) { return minWidth(width).minHeight(height); }
        public Builder minSize(float width, Length height) { return minWidth(width).minHeight(height); }
        public Builder minWidth(float minWidth) { return minWidth(Length.px(minWidth)); }
        public Builder minWidth(Length minWidth) { m.setMinWidth(minWidth); return this; }
        public Builder minHeight(float minHeight) { return minHeight(Length.px(minHeight)); }
        public Builder minHeight(Length minHeight) { m.setMinHeight(minHeight); return this; }

        public Builder maxSize(float width, float height) { return maxWidth(width).maxHeight(height); }
        public Builder maxSize(Length width, Length height) { return maxWidth(width).maxHeight(height); }
        public Builder maxSize(Length width, float height) { return maxWidth(width).maxHeight(height); }
        public Builder maxSize(float width, Length height) { return maxWidth(width).maxHeight(height); }
        public Builder maxWidth(float maxWidth) { return maxWidth(Length.px(maxWidth)); }
        public Builder maxWidth(Length maxWidth) { m.setMaxWidth(maxWidth); return this; }
        public Builder maxHeight(float maxHeight) { return maxHeight(Length.px(maxHeight)); }
        public Builder maxHeight(Length maxHeight) { m.setMaxHeight(maxHeight); return this; }

        public Builder aspectRatio(float ratio) { m.setAspectRatio(ratio); return this; }
        public Builder aspectRatio(Float ratio) { return ratio == null ? clearAspectRatio() : aspectRatio(ratio.floatValue()); }
        public Builder clearAspectRatio() { m.clearAspectRatio(); return this; }

        public Builder inset(float all) { return inset(Length.px(all)); }
        public Builder inset(Length all) { return inset(all, all, all, all); }
        public Builder inset(float vertical, float horizontal) { return inset(Length.px(vertical), Length.px(horizontal)); }
        public Builder inset(Length vertical, Length horizontal) { return inset(vertical, horizontal, vertical, horizontal); }
        public Builder inset(float top, float right, float bottom, float left) {
            return inset(Length.px(top), Length.px(right), Length.px(bottom), Length.px(left));
        }
        public Builder inset(Length top, Length right, Length bottom, Length left) { m.setInset(top, right, bottom, left); return this; }
        public Builder top(float top) { return top(Length.px(top)); }
        public Builder top(Length top) { m.setInset(0, top); return this; }
        public Builder right(float right) { return right(Length.px(right)); }
        public Builder right(Length right) { m.setInset(1, right); return this; }
        public Builder bottom(float bottom) { return bottom(Length.px(bottom)); }
        public Builder bottom(Length bottom) { m.setInset(2, bottom); return this; }
        public Builder left(float left) { return left(Length.px(left)); }
        public Builder left(Length left) { m.setInset(3, left); return this; }

        public Builder margin(float all) { return margin(Length.px(all)); }
        public Builder margin(Length all) { return margin(all, all, all, all); }
        public Builder margin(float vertical, float horizontal) { return margin(Length.px(vertical), Length.px(horizontal)); }
        public Builder margin(Length vertical, Length horizontal) { return margin(vertical, horizontal, vertical, horizontal); }
        public Builder margin(float top, float right, float bottom, float left) {
            return margin(Length.px(top), Length.px(right), Length.px(bottom), Length.px(left));
        }
        public Builder margin(Length top, Length right, Length bottom, Length left) { m.setMargin(top, right, bottom, left); return this; }
        public Builder marginTop(float v) { return marginTop(Length.px(v)); }
        public Builder marginTop(Length v) { m.setMargin(0, v); return this; }
        public Builder marginRight(float v) { return marginRight(Length.px(v)); }
        public Builder marginRight(Length v) { m.setMargin(1, v); return this; }
        public Builder marginBottom(float v) { return marginBottom(Length.px(v)); }
        public Builder marginBottom(Length v) { m.setMargin(2, v); return this; }
        public Builder marginLeft(float v) { return marginLeft(Length.px(v)); }
        public Builder marginLeft(Length v) { m.setMargin(3, v); return this; }

        public Builder padding(float all) { return padding(Length.px(all)); }
        public Builder padding(Length all) { return padding(all, all, all, all); }
        public Builder padding(float vertical, float horizontal) { return padding(Length.px(vertical), Length.px(horizontal)); }
        public Builder padding(Length vertical, Length horizontal) { return padding(vertical, horizontal, vertical, horizontal); }
        public Builder padding(float top, float right, float bottom, float left) {
            return padding(Length.px(top), Length.px(right), Length.px(bottom), Length.px(left));
        }
        public Builder padding(Length top, Length right, Length bottom, Length left) { m.setPadding(top, right, bottom, left); return this; }
        public Builder paddingTop(float v) { return paddingTop(Length.px(v)); }
        public Builder paddingTop(Length v) { m.setPadding(0, v); return this; }
        public Builder paddingRight(float v) { return paddingRight(Length.px(v)); }
        public Builder paddingRight(Length v) { m.setPadding(1, v); return this; }
        public Builder paddingBottom(float v) { return paddingBottom(Length.px(v)); }
        public Builder paddingBottom(Length v) { m.setPadding(2, v); return this; }
        public Builder paddingLeft(float v) { return paddingLeft(Length.px(v)); }
        public Builder paddingLeft(Length v) { m.setPadding(3, v); return this; }

        public Builder border(float all) { return border(Length.px(all)); }
        public Builder border(Length all) { return border(all, all, all, all); }
        public Builder border(float vertical, float horizontal) { return border(Length.px(vertical), Length.px(horizontal)); }
        public Builder border(Length vertical, Length horizontal) { return border(vertical, horizontal, vertical, horizontal); }
        public Builder border(float top, float right, float bottom, float left) {
            return border(Length.px(top), Length.px(right), Length.px(bottom), Length.px(left));
        }
        public Builder border(Length top, Length right, Length bottom, Length left) { m.setBorder(top, right, bottom, left); return this; }
        public Builder borderTop(float v) { return borderTop(Length.px(v)); }
        public Builder borderTop(Length v) { m.setBorder(0, v); return this; }
        public Builder borderRight(float v) { return borderRight(Length.px(v)); }
        public Builder borderRight(Length v) { m.setBorder(1, v); return this; }
        public Builder borderBottom(float v) { return borderBottom(Length.px(v)); }
        public Builder borderBottom(Length v) { m.setBorder(2, v); return this; }
        public Builder borderLeft(float v) { return borderLeft(Length.px(v)); }
        public Builder borderLeft(Length v) { m.setBorder(3, v); return this; }

        public Builder gap(float all) { return gap(Length.px(all)); }
        public Builder gap(Length all) { return gap(all, all); }
        public Builder gap(float x, float y) { return gapX(x).gapY(y); }
        public Builder gap(Length x, Length y) { return gapX(x).gapY(y); }
        public Builder gapX(float x) { return gapX(Length.px(x)); }
        public Builder gapX(Length x) { m.setGapX(x); return this; }
        public Builder gapY(float y) { return gapY(Length.px(y)); }
        public Builder gapY(Length y) { m.setGapY(y); return this; }

        public Builder alignItems(Align align) { m.setAlignItems(align); return this; }
        public Builder alignSelf(Align align) { m.setAlignSelf(align); return this; }
        public Builder justifyItems(Align align) { m.setJustifyItems(align); return this; }
        public Builder justifySelf(Align align) { m.setJustifySelf(align); return this; }
        public Builder alignContent(Justify justify) { m.setAlignContent(justify); return this; }
        public Builder justifyContent(Justify justify) { m.setJustifyContent(justify); return this; }
        public Builder textAlign(TextAlign textAlign) { m.setTextAlign(textAlign); return this; }
        public Builder center() { m.center(); return this; }

        public Builder flexDirection(FlexDirection flexDirection) { m.setFlexDirection(flexDirection); return this; }
        public Builder flexWrap(FlexWrap flexWrap) { m.setFlexWrap(flexWrap); return this; }
        public Builder flexLineCount(int flexLineCount) { m.setFlexLineCount(flexLineCount); return this; }
        /** Sets {@code flexGrow} and switches {@code auto} {@code flexBasis} to {@code 0%}. */
        public Builder grow(float factor) { m.grow(factor); return this; }
        public Builder flexGrow(float flexGrow) { m.setFlexGrow(flexGrow); return this; }
        public Builder flexShrink(float flexShrink) { m.setFlexShrink(flexShrink); return this; }
        public Builder flexBasis(float px) { return flexBasis(Length.px(px)); }
        public Builder flexBasis(Length flexBasis) { m.setFlexBasis(flexBasis); return this; }

        public Builder columnTracks(Track... tracks) { m.setColumnTracks(tracks); return this; }
        public Builder rowTracks(Track... tracks) { m.setRowTracks(tracks); return this; }
        public Builder columns(int count) { m.setColumns(count); return this; }
        public Builder columnTemplate(GridTemplate template) { m.setColumnTemplate(template); return this; }
        public Builder rowTemplate(GridTemplate template) { m.setRowTemplate(template); return this; }

        public Builder autoColumns(Track... tracks) {
            m.autoColumns = List.of(StyleValidator.nonNull(tracks, "autoColumns"));
            return this;
        }
        public Builder autoRows(Track... tracks) {
            m.autoRows = List.of(StyleValidator.nonNull(tracks, "autoRows"));
            return this;
        }
        public Builder gridAutoFlow(GridAutoFlow flow) {
            m.gridAutoFlow = StyleValidator.nonNull(flow, "gridAutoFlow");
            return this;
        }
        public Builder gridAreas(GridArea... areas) {
            m.gridAreas = List.of(StyleValidator.nonNull(areas, "gridAreas"));
            return this;
        }
        /**
         * Sets the size of the {@code grid-template-areas} template. Needed when the template
         * contains trailing anonymous ({@code .}) cells which extend beyond the named areas.
         *
         * @param rowCount    number of rows in the template
         * @param columnCount number of columns in the template
         */
        public Builder gridTemplateAreaSize(int rowCount, int columnCount) {
            if (rowCount < 0) {
                throw new IllegalArgumentException("gridTemplateAreaSize rowCount must not be negative: " + rowCount);
            }
            if (columnCount < 0) {
                throw new IllegalArgumentException("gridTemplateAreaSize columnCount must not be negative: " + columnCount);
            }
            m.gridTemplateAreaRowCount = rowCount;
            m.gridTemplateAreaColumnCount = columnCount;
            return this;
        }
        public Builder gridArea(String name) {
            if (name == null || name.isEmpty()) {
                throw new IllegalArgumentException("gridArea name must not be null or empty");
            }
            GridPlacement p = GridPlacement.namedLine(name, 1);
            m.gridRowStart = p;
            m.gridRowEnd = p;
            m.gridColumnStart = p;
            m.gridColumnEnd = p;
            return this;
        }
        public Builder gridColumn(GridPlacement start, GridPlacement end) {
            m.gridColumnStart = StyleValidator.nonNull(start, "gridColumnStart");
            m.gridColumnEnd = StyleValidator.nonNull(end, "gridColumnEnd");
            return this;
        }
        public Builder gridRow(GridPlacement start, GridPlacement end) {
            m.gridRowStart = StyleValidator.nonNull(start, "gridRowStart");
            m.gridRowEnd = StyleValidator.nonNull(end, "gridRowEnd");
            return this;
        }
        public Builder gridColumnSpan(int count) { m.setGridColumnSpan(count); return this; }
        public Builder gridRowSpan(int count) { m.setGridRowSpan(count); return this; }

        public LayoutStyle build() {
            return new LayoutStyle(m);
        }
    }
}
