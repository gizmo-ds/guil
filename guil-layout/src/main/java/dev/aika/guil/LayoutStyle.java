package dev.aika.guil;

import dev.aika.guil.internal.MutableStyle;
import dev.aika.guil.internal.StyleValidator;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Deeply immutable layout style value object.
 */
public final class LayoutStyle {

    /**
     * Default style matching Taffy defaults with {@link Direction#INHERIT}.
     */
    public static final LayoutStyle DEFAULT = new LayoutStyle(new MutableStyle());

    private final MutableStyle data;

    private LayoutStyle(MutableStyle data) {
        this.data = new MutableStyle(data);
    }

    static LayoutStyle fromMutable(MutableStyle mutable) {
        return new LayoutStyle(mutable);
    }

    void copyTo(MutableStyle target) {
        target.copyFrom(this.data);
    }

    /**
     * Creates a new style builder initialized to {@link #DEFAULT}.
     *
     * @return new builder
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Creates a new style builder initialized from this style.
     *
     * @return builder pre-populated with this style's values
     */
    public Builder toBuilder() {
        return new Builder(this.data);
    }

    public Display display() { return data.display; }
    public Direction direction() { return data.direction; }
    public Position position() { return data.position; }
    public BoxSizing boxSizing() { return data.boxSizing; }
    public boolean itemIsTable() { return data.itemIsTable; }
    public boolean itemIsReplaced() { return data.itemIsReplaced; }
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
    public float flexGrow() { return data.flexGrow; }
    public float flexShrink() { return data.flexShrink; }
    public Length flexBasis() { return data.flexBasis; }

    public GridTemplate columnTemplate() { return data.columnTemplate; }
    public GridTemplate rowTemplate() { return data.rowTemplate; }
    public List<Track> autoColumns() { return data.autoColumns; }
    public List<Track> autoRows() { return data.autoRows; }
    public GridAutoFlow gridAutoFlow() { return data.gridAutoFlow; }
    public List<GridArea> gridAreas() { return data.gridAreas; }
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

    /**
     * Mutable builder for constructing or editing {@link LayoutStyle} values.
     */
    public static final class Builder {
        private final MutableStyle m;

        Builder() {
            this.m = new MutableStyle();
        }

        Builder(MutableStyle source) {
            this.m = new MutableStyle(source);
        }

        MutableStyle internalMutable() {
            return m;
        }

        public Builder display(Display display) {
            m.display = Objects.requireNonNull(display, "display must not be null");
            return this;
        }

        public Builder direction(Direction direction) {
            m.direction = Objects.requireNonNull(direction, "direction must not be null");
            return this;
        }

        public Builder position(Position position) {
            m.position = Objects.requireNonNull(position, "position must not be null");
            return this;
        }

        public Builder relative() {
            m.position = Position.RELATIVE;
            return this;
        }

        public Builder absolute() {
            m.position = Position.ABSOLUTE;
            return this;
        }

        public Builder boxSizing(BoxSizing boxSizing) {
            m.boxSizing = Objects.requireNonNull(boxSizing, "boxSizing must not be null");
            return this;
        }

        public Builder itemIsTable(boolean itemIsTable) {
            m.itemIsTable = itemIsTable;
            return this;
        }

        public Builder itemIsReplaced(boolean itemIsReplaced) {
            m.itemIsReplaced = itemIsReplaced;
            return this;
        }

        public Builder overflow(Overflow overflow) {
            Objects.requireNonNull(overflow, "overflow must not be null");
            m.overflowX = overflow;
            m.overflowY = overflow;
            return this;
        }

        public Builder overflow(Overflow x, Overflow y) {
            m.overflowX = Objects.requireNonNull(x, "overflowX must not be null");
            m.overflowY = Objects.requireNonNull(y, "overflowY must not be null");
            return this;
        }

        public Builder overflowX(Overflow overflowX) {
            m.overflowX = Objects.requireNonNull(overflowX, "overflowX must not be null");
            return this;
        }

        public Builder overflowY(Overflow overflowY) {
            m.overflowY = Objects.requireNonNull(overflowY, "overflowY must not be null");
            return this;
        }

        public Builder scrollbarWidth(float scrollbarWidth) {
            m.scrollbarWidth = StyleValidator.requireNonNegativeFinite(scrollbarWidth, "scrollbarWidth");
            return this;
        }

        public Builder size(float width, float height) {
            return width(width).height(height);
        }

        public Builder size(Length width, Length height) {
            return width(width).height(height);
        }

        public Builder size(Length width, float height) {
            return width(width).height(height);
        }

        public Builder size(float width, Length height) {
            return width(width).height(height);
        }

        public Builder width(float width) {
            return width(Length.px(StyleValidator.requireNonNegativeFinite(width, "width")));
        }

        public Builder width(Length width) {
            m.width = StyleValidator.requireLengthAllowAutoNonNegative(width, "width");
            return this;
        }

        public Builder height(float height) {
            return height(Length.px(StyleValidator.requireNonNegativeFinite(height, "height")));
        }

        public Builder height(Length height) {
            m.height = StyleValidator.requireLengthAllowAutoNonNegative(height, "height");
            return this;
        }

        public Builder widthPercent(float percent) {
            return width(Length.percent(StyleValidator.requireNonNegativeFinite(percent, "widthPercent")));
        }

        public Builder heightPercent(float percent) {
            return height(Length.percent(StyleValidator.requireNonNegativeFinite(percent, "heightPercent")));
        }

        public Builder fill() {
            return fillWidth().fillHeight();
        }

        public Builder fillWidth() {
            return widthPercent(100.0f);
        }

        public Builder fillHeight() {
            return heightPercent(100.0f);
        }

        public Builder minSize(float width, float height) {
            return minWidth(width).minHeight(height);
        }

        public Builder minSize(Length width, Length height) {
            return minWidth(width).minHeight(height);
        }

        public Builder minSize(Length width, float height) {
            return minWidth(width).minHeight(height);
        }

        public Builder minSize(float width, Length height) {
            return minWidth(width).minHeight(height);
        }

        public Builder minWidth(float minWidth) {
            return minWidth(Length.px(StyleValidator.requireNonNegativeFinite(minWidth, "minWidth")));
        }

        public Builder minWidth(Length minWidth) {
            m.minWidth = StyleValidator.requireLengthAllowAutoNonNegative(minWidth, "minWidth");
            return this;
        }

        public Builder minHeight(float minHeight) {
            return minHeight(Length.px(StyleValidator.requireNonNegativeFinite(minHeight, "minHeight")));
        }

        public Builder minHeight(Length minHeight) {
            m.minHeight = StyleValidator.requireLengthAllowAutoNonNegative(minHeight, "minHeight");
            return this;
        }

        public Builder maxSize(float width, float height) {
            return maxWidth(width).maxHeight(height);
        }

        public Builder maxSize(Length width, Length height) {
            return maxWidth(width).maxHeight(height);
        }

        public Builder maxSize(Length width, float height) {
            return maxWidth(width).maxHeight(height);
        }

        public Builder maxSize(float width, Length height) {
            return maxWidth(width).maxHeight(height);
        }

        public Builder maxWidth(float maxWidth) {
            return maxWidth(Length.px(StyleValidator.requireNonNegativeFinite(maxWidth, "maxWidth")));
        }

        public Builder maxWidth(Length maxWidth) {
            m.maxWidth = StyleValidator.requireLengthAllowAutoNonNegative(maxWidth, "maxWidth");
            return this;
        }

        public Builder maxHeight(float maxHeight) {
            return maxHeight(Length.px(StyleValidator.requireNonNegativeFinite(maxHeight, "maxHeight")));
        }

        public Builder maxHeight(Length maxHeight) {
            m.maxHeight = StyleValidator.requireLengthAllowAutoNonNegative(maxHeight, "maxHeight");
            return this;
        }

        public Builder aspectRatio(float ratio) {
            m.aspectRatio = StyleValidator.requirePositiveFinite(ratio, "aspectRatio");
            return this;
        }

        public Builder aspectRatio(Float ratio) {
            m.aspectRatio = ratio == null ? Float.NaN : StyleValidator.requirePositiveFinite(ratio, "aspectRatio");
            return this;
        }

        public Builder clearAspectRatio() {
            m.aspectRatio = Float.NaN;
            return this;
        }

        public Builder inset(float all) {
            Length len = Length.px(StyleValidator.requireFinite(all, "inset"));
            return inset(len, len, len, len);
        }

        public Builder inset(Length all) {
            StyleValidator.requireLengthAllowAutoAllowNegative(all, "inset");
            return inset(all, all, all, all);
        }

        public Builder inset(float vertical, float horizontal) {
            Length v = Length.px(StyleValidator.requireFinite(vertical, "insetVertical"));
            Length h = Length.px(StyleValidator.requireFinite(horizontal, "insetHorizontal"));
            return inset(v, h, v, h);
        }

        public Builder inset(Length vertical, Length horizontal) {
            StyleValidator.requireLengthAllowAutoAllowNegative(vertical, "insetVertical");
            StyleValidator.requireLengthAllowAutoAllowNegative(horizontal, "insetHorizontal");
            return inset(vertical, horizontal, vertical, horizontal);
        }

        public Builder inset(float top, float right, float bottom, float left) {
            return top(top).right(right).bottom(bottom).left(left);
        }

        public Builder inset(Length top, Length right, Length bottom, Length left) {
            return top(top).right(right).bottom(bottom).left(left);
        }

        public Builder top(float top) {
            return top(Length.px(StyleValidator.requireFinite(top, "top")));
        }

        public Builder top(Length top) {
            m.insetTop = StyleValidator.requireLengthAllowAutoAllowNegative(top, "top");
            return this;
        }

        public Builder right(float right) {
            return right(Length.px(StyleValidator.requireFinite(right, "right")));
        }

        public Builder right(Length right) {
            m.insetRight = StyleValidator.requireLengthAllowAutoAllowNegative(right, "right");
            return this;
        }

        public Builder bottom(float bottom) {
            return bottom(Length.px(StyleValidator.requireFinite(bottom, "bottom")));
        }

        public Builder bottom(Length bottom) {
            m.insetBottom = StyleValidator.requireLengthAllowAutoAllowNegative(bottom, "bottom");
            return this;
        }

        public Builder left(float left) {
            return left(Length.px(StyleValidator.requireFinite(left, "left")));
        }

        public Builder left(Length left) {
            m.insetLeft = StyleValidator.requireLengthAllowAutoAllowNegative(left, "left");
            return this;
        }

        public Builder margin(float all) {
            Length len = Length.px(StyleValidator.requireFinite(all, "margin"));
            return margin(len, len, len, len);
        }

        public Builder margin(Length all) {
            StyleValidator.requireLengthAllowAutoAllowNegative(all, "margin");
            return margin(all, all, all, all);
        }

        public Builder margin(float vertical, float horizontal) {
            Length v = Length.px(StyleValidator.requireFinite(vertical, "marginVertical"));
            Length h = Length.px(StyleValidator.requireFinite(horizontal, "marginHorizontal"));
            return margin(v, h, v, h);
        }

        public Builder margin(Length vertical, Length horizontal) {
            StyleValidator.requireLengthAllowAutoAllowNegative(vertical, "marginVertical");
            StyleValidator.requireLengthAllowAutoAllowNegative(horizontal, "marginHorizontal");
            return margin(vertical, horizontal, vertical, horizontal);
        }

        public Builder margin(float top, float right, float bottom, float left) {
            return marginTop(top).marginRight(right).marginBottom(bottom).marginLeft(left);
        }

        public Builder margin(Length top, Length right, Length bottom, Length left) {
            return marginTop(top).marginRight(right).marginBottom(bottom).marginLeft(left);
        }

        public Builder marginTop(float v) {
            return marginTop(Length.px(StyleValidator.requireFinite(v, "marginTop")));
        }

        public Builder marginTop(Length v) {
            m.marginTop = StyleValidator.requireLengthAllowAutoAllowNegative(v, "marginTop");
            return this;
        }

        public Builder marginRight(float v) {
            return marginRight(Length.px(StyleValidator.requireFinite(v, "marginRight")));
        }

        public Builder marginRight(Length v) {
            m.marginRight = StyleValidator.requireLengthAllowAutoAllowNegative(v, "marginRight");
            return this;
        }

        public Builder marginBottom(float v) {
            return marginBottom(Length.px(StyleValidator.requireFinite(v, "marginBottom")));
        }

        public Builder marginBottom(Length v) {
            m.marginBottom = StyleValidator.requireLengthAllowAutoAllowNegative(v, "marginBottom");
            return this;
        }

        public Builder marginLeft(float v) {
            return marginLeft(Length.px(StyleValidator.requireFinite(v, "marginLeft")));
        }

        public Builder marginLeft(Length v) {
            m.marginLeft = StyleValidator.requireLengthAllowAutoAllowNegative(v, "marginLeft");
            return this;
        }

        public Builder padding(float all) {
            Length len = Length.px(StyleValidator.requireNonNegativeFinite(all, "padding"));
            return padding(len, len, len, len);
        }

        public Builder padding(Length all) {
            StyleValidator.requireLengthNoAutoNonNegative(all, "padding");
            return padding(all, all, all, all);
        }

        public Builder padding(float vertical, float horizontal) {
            Length v = Length.px(StyleValidator.requireNonNegativeFinite(vertical, "paddingVertical"));
            Length h = Length.px(StyleValidator.requireNonNegativeFinite(horizontal, "paddingHorizontal"));
            return padding(v, h, v, h);
        }

        public Builder padding(Length vertical, Length horizontal) {
            StyleValidator.requireLengthNoAutoNonNegative(vertical, "paddingVertical");
            StyleValidator.requireLengthNoAutoNonNegative(horizontal, "paddingHorizontal");
            return padding(vertical, horizontal, vertical, horizontal);
        }

        public Builder padding(float top, float right, float bottom, float left) {
            return paddingTop(top).paddingRight(right).paddingBottom(bottom).paddingLeft(left);
        }

        public Builder padding(Length top, Length right, Length bottom, Length left) {
            return paddingTop(top).paddingRight(right).paddingBottom(bottom).paddingLeft(left);
        }

        public Builder paddingTop(float v) {
            return paddingTop(Length.px(StyleValidator.requireNonNegativeFinite(v, "paddingTop")));
        }

        public Builder paddingTop(Length v) {
            m.paddingTop = StyleValidator.requireLengthNoAutoNonNegative(v, "paddingTop");
            return this;
        }

        public Builder paddingRight(float v) {
            return paddingRight(Length.px(StyleValidator.requireNonNegativeFinite(v, "paddingRight")));
        }

        public Builder paddingRight(Length v) {
            m.paddingRight = StyleValidator.requireLengthNoAutoNonNegative(v, "paddingRight");
            return this;
        }

        public Builder paddingBottom(float v) {
            return paddingBottom(Length.px(StyleValidator.requireNonNegativeFinite(v, "paddingBottom")));
        }

        public Builder paddingBottom(Length v) {
            m.paddingBottom = StyleValidator.requireLengthNoAutoNonNegative(v, "paddingBottom");
            return this;
        }

        public Builder paddingLeft(float v) {
            return paddingLeft(Length.px(StyleValidator.requireNonNegativeFinite(v, "paddingLeft")));
        }

        public Builder paddingLeft(Length v) {
            m.paddingLeft = StyleValidator.requireLengthNoAutoNonNegative(v, "paddingLeft");
            return this;
        }

        public Builder border(float all) {
            Length len = Length.px(StyleValidator.requireNonNegativeFinite(all, "border"));
            return border(len, len, len, len);
        }

        public Builder border(Length all) {
            StyleValidator.requireLengthNoAutoNonNegative(all, "border");
            return border(all, all, all, all);
        }

        public Builder border(float vertical, float horizontal) {
            Length v = Length.px(StyleValidator.requireNonNegativeFinite(vertical, "borderVertical"));
            Length h = Length.px(StyleValidator.requireNonNegativeFinite(horizontal, "borderHorizontal"));
            return border(v, h, v, h);
        }

        public Builder border(Length vertical, Length horizontal) {
            StyleValidator.requireLengthNoAutoNonNegative(vertical, "borderVertical");
            StyleValidator.requireLengthNoAutoNonNegative(horizontal, "borderHorizontal");
            return border(vertical, horizontal, vertical, horizontal);
        }

        public Builder border(float top, float right, float bottom, float left) {
            return borderTop(top).borderRight(right).borderBottom(bottom).borderLeft(left);
        }

        public Builder border(Length top, Length right, Length bottom, Length left) {
            return borderTop(top).borderRight(right).borderBottom(bottom).borderLeft(left);
        }

        public Builder borderTop(float v) {
            return borderTop(Length.px(StyleValidator.requireNonNegativeFinite(v, "borderTop")));
        }

        public Builder borderTop(Length v) {
            m.borderTop = StyleValidator.requireLengthNoAutoNonNegative(v, "borderTop");
            return this;
        }

        public Builder borderRight(float v) {
            return borderRight(Length.px(StyleValidator.requireNonNegativeFinite(v, "borderRight")));
        }

        public Builder borderRight(Length v) {
            m.borderRight = StyleValidator.requireLengthNoAutoNonNegative(v, "borderRight");
            return this;
        }

        public Builder borderBottom(float v) {
            return borderBottom(Length.px(StyleValidator.requireNonNegativeFinite(v, "borderBottom")));
        }

        public Builder borderBottom(Length v) {
            m.borderBottom = StyleValidator.requireLengthNoAutoNonNegative(v, "borderBottom");
            return this;
        }

        public Builder borderLeft(float v) {
            return borderLeft(Length.px(StyleValidator.requireNonNegativeFinite(v, "borderLeft")));
        }

        public Builder borderLeft(Length v) {
            m.borderLeft = StyleValidator.requireLengthNoAutoNonNegative(v, "borderLeft");
            return this;
        }

        public Builder gap(float all) {
            Length len = Length.px(StyleValidator.requireNonNegativeFinite(all, "gap"));
            m.gapX = len;
            m.gapY = len;
            return this;
        }

        public Builder gap(Length all) {
            StyleValidator.requireLengthNoAutoNonNegative(all, "gap");
            m.gapX = all;
            m.gapY = all;
            return this;
        }

        public Builder gap(float x, float y) {
            return gapX(x).gapY(y);
        }

        public Builder gap(Length x, Length y) {
            return gapX(x).gapY(y);
        }

        public Builder gapX(float x) {
            return gapX(Length.px(StyleValidator.requireNonNegativeFinite(x, "gapX")));
        }

        public Builder gapX(Length x) {
            m.gapX = StyleValidator.requireLengthNoAutoNonNegative(x, "gapX");
            return this;
        }

        public Builder gapY(float y) {
            return gapY(Length.px(StyleValidator.requireNonNegativeFinite(y, "gapY")));
        }

        public Builder gapY(Length y) {
            m.gapY = StyleValidator.requireLengthNoAutoNonNegative(y, "gapY");
            return this;
        }

        public Builder alignItems(Align align) {
            m.alignItems = Objects.requireNonNull(align, "alignItems must not be null");
            return this;
        }

        public Builder alignSelf(Align align) {
            m.alignSelf = Objects.requireNonNull(align, "alignSelf must not be null");
            return this;
        }

        public Builder justifyItems(Align align) {
            m.justifyItems = Objects.requireNonNull(align, "justifyItems must not be null");
            return this;
        }

        public Builder justifySelf(Align align) {
            m.justifySelf = Objects.requireNonNull(align, "justifySelf must not be null");
            return this;
        }

        public Builder alignContent(Justify justify) {
            m.alignContent = Objects.requireNonNull(justify, "alignContent must not be null");
            return this;
        }

        public Builder justifyContent(Justify justify) {
            m.justifyContent = Objects.requireNonNull(justify, "justifyContent must not be null");
            return this;
        }

        public Builder textAlign(TextAlign textAlign) {
            m.textAlign = Objects.requireNonNull(textAlign, "textAlign must not be null");
            return this;
        }

        public Builder center() {
            if (m.display == Display.GRID) {
                m.justifyItems = Align.CENTER;
                m.alignItems = Align.CENTER;
            } else {
                m.justifyContent = Justify.CENTER;
                m.alignItems = Align.CENTER;
            }
            return this;
        }

        public Builder flexDirection(FlexDirection flexDirection) {
            m.flexDirection = Objects.requireNonNull(flexDirection, "flexDirection must not be null");
            return this;
        }

        public Builder flexWrap(FlexWrap flexWrap) {
            m.flexWrap = Objects.requireNonNull(flexWrap, "flexWrap must not be null");
            return this;
        }

        public Builder grow(float factor) {
            m.flexGrow = StyleValidator.requireNonNegativeFinite(factor, "grow");
            if (m.flexBasis.isAuto()) {
                m.flexBasis = Length.percent(0.0f);
            }
            return this;
        }

        public Builder flexGrow(float flexGrow) {
            m.flexGrow = StyleValidator.requireNonNegativeFinite(flexGrow, "flexGrow");
            return this;
        }

        public Builder flexShrink(float flexShrink) {
            m.flexShrink = StyleValidator.requireNonNegativeFinite(flexShrink, "flexShrink");
            return this;
        }

        public Builder flexBasis(float px) {
            return flexBasis(Length.px(StyleValidator.requireNonNegativeFinite(px, "flexBasis")));
        }

        public Builder flexBasis(Length flexBasis) {
            m.flexBasis = StyleValidator.requireLengthAllowAutoNonNegative(flexBasis, "flexBasis");
            return this;
        }

        public Builder columnTracks(Track... tracks) {
            return columnTemplate(toTrackTemplate(tracks));
        }

        public Builder rowTracks(Track... tracks) {
            return rowTemplate(toTrackTemplate(tracks));
        }

        public Builder columns(int count) {
            if (count <= 0) {
                throw new IllegalArgumentException("columns count must be positive: " + count);
            }
            GridTemplate.Entry[] entries = new GridTemplate.Entry[count];
            Track col = Track.minmax(Track.px(0.0f), Track.fr(1.0f));
            for (int i = 0; i < count; i++) {
                entries[i] = GridTemplate.track(col);
            }
            return columnTemplate(GridTemplate.of(entries));
        }

        public Builder columnTemplate(GridTemplate template) {
            m.columnTemplate = Objects.requireNonNull(template, "columnTemplate must not be null");
            return this;
        }

        public Builder rowTemplate(GridTemplate template) {
            m.rowTemplate = Objects.requireNonNull(template, "rowTemplate must not be null");
            return this;
        }

        public Builder autoColumns(Track... tracks) {
            Objects.requireNonNull(tracks, "autoColumns must not be null");
            for (Track t : tracks) {
                Objects.requireNonNull(t, "track must not be null");
            }
            m.autoColumns = List.of(tracks);
            return this;
        }

        public Builder autoRows(Track... tracks) {
            Objects.requireNonNull(tracks, "autoRows must not be null");
            for (Track t : tracks) {
                Objects.requireNonNull(t, "track must not be null");
            }
            m.autoRows = List.of(tracks);
            return this;
        }

        public Builder gridAutoFlow(GridAutoFlow flow) {
            m.gridAutoFlow = Objects.requireNonNull(flow, "gridAutoFlow must not be null");
            return this;
        }

        public Builder gridAreas(GridArea... areas) {
            Objects.requireNonNull(areas, "gridAreas must not be null");
            for (GridArea area : areas) {
                Objects.requireNonNull(area, "gridArea must not be null");
            }
            m.gridAreas = List.of(areas);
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
            m.gridColumnStart = Objects.requireNonNull(start, "gridColumnStart must not be null");
            m.gridColumnEnd = Objects.requireNonNull(end, "gridColumnEnd must not be null");
            return this;
        }

        public Builder gridRow(GridPlacement start, GridPlacement end) {
            m.gridRowStart = Objects.requireNonNull(start, "gridRowStart must not be null");
            m.gridRowEnd = Objects.requireNonNull(end, "gridRowEnd must not be null");
            return this;
        }

        public Builder gridColumnSpan(int count) {
            m.gridColumnStart = GridPlacement.auto();
            m.gridColumnEnd = GridPlacement.span(count);
            return this;
        }

        public Builder gridRowSpan(int count) {
            m.gridRowStart = GridPlacement.auto();
            m.gridRowEnd = GridPlacement.span(count);
            return this;
        }

        /**
         * Builds an immutable {@link LayoutStyle} snapshot.
         *
         * @return immutable style
         */
        public LayoutStyle build() {
            return new LayoutStyle(m);
        }

        private static GridTemplate toTrackTemplate(Track[] tracks) {
            Objects.requireNonNull(tracks, "tracks must not be null");
            GridTemplate.Entry[] entries = new GridTemplate.Entry[tracks.length];
            for (int i = 0; i < tracks.length; i++) {
                entries[i] = GridTemplate.track(Objects.requireNonNull(tracks[i], "track must not be null"));
            }
            return GridTemplate.of(entries);
        }
    }
}
