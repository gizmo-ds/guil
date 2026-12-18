package dev.aika.guil;

import dev.aika.guil.internal.MutableStyle;
import dev.aika.guil.internal.StyleValidator;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;

/** Immutable layout style value. */
public final class LayoutStyle {

    public static final LayoutStyle DEFAULT = new LayoutStyle(new MutableStyle(), 0);

    final MutableStyle data;
    // Declaration provenance affects the cascade, not layout equality or hashing.
    private final long declarations;

    private LayoutStyle(MutableStyle data, long declarations) {
        this.data = data.copy();
        this.declarations = declarations;
    }

    private enum Property {
        DISPLAY("display", (from, to) -> to.display = from.display),
        DIRECTION("direction", (from, to) -> to.direction = from.direction),
        POSITION("position", (from, to) -> to.position = from.position),
        CONTAIN("contain", (from, to) -> to.contain = from.contain),
        BOX_SIZING("box-sizing", (from, to) -> to.boxSizing = from.boxSizing),
        ITEM_IS_TABLE("item-is-table", (from, to) -> to.itemIsTable = from.itemIsTable),
        ITEM_IS_REPLACED("item-is-replaced", (from, to) -> to.itemIsReplaced = from.itemIsReplaced),
        ITEM_IS_COMPRESSIBLE_REPLACED("item-is-compressible-replaced", (from, to) -> to.itemIsCompressibleReplaced = from.itemIsCompressibleReplaced),
        OVERFLOW_X("overflow-x", (from, to) -> to.overflowX = from.overflowX),
        OVERFLOW_Y("overflow-y", (from, to) -> to.overflowY = from.overflowY),
        SCROLLBAR_WIDTH("scrollbar-width", (from, to) -> to.scrollbarWidth = from.scrollbarWidth),
        WIDTH("width", (from, to) -> to.width = from.width),
        HEIGHT("height", (from, to) -> to.height = from.height),
        MIN_WIDTH("min-width", (from, to) -> to.minWidth = from.minWidth),
        MIN_HEIGHT("min-height", (from, to) -> to.minHeight = from.minHeight),
        MAX_WIDTH("max-width", (from, to) -> to.maxWidth = from.maxWidth),
        MAX_HEIGHT("max-height", (from, to) -> to.maxHeight = from.maxHeight),
        ASPECT_RATIO("aspect-ratio", (from, to) -> to.aspectRatio = from.aspectRatio),
        INSET_TOP("top", (from, to) -> to.insetTop = from.insetTop),
        INSET_RIGHT("right", (from, to) -> to.insetRight = from.insetRight),
        INSET_BOTTOM("bottom", (from, to) -> to.insetBottom = from.insetBottom),
        INSET_LEFT("left", (from, to) -> to.insetLeft = from.insetLeft),
        MARGIN_TOP("margin-top", (from, to) -> to.marginTop = from.marginTop),
        MARGIN_RIGHT("margin-right", (from, to) -> to.marginRight = from.marginRight),
        MARGIN_BOTTOM("margin-bottom", (from, to) -> to.marginBottom = from.marginBottom),
        MARGIN_LEFT("margin-left", (from, to) -> to.marginLeft = from.marginLeft),
        PADDING_TOP("padding-top", (from, to) -> to.paddingTop = from.paddingTop),
        PADDING_RIGHT("padding-right", (from, to) -> to.paddingRight = from.paddingRight),
        PADDING_BOTTOM("padding-bottom", (from, to) -> to.paddingBottom = from.paddingBottom),
        PADDING_LEFT("padding-left", (from, to) -> to.paddingLeft = from.paddingLeft),
        BORDER_TOP("border-top-width", (from, to) -> to.borderTop = from.borderTop),
        BORDER_RIGHT("border-right-width", (from, to) -> to.borderRight = from.borderRight),
        BORDER_BOTTOM("border-bottom-width", (from, to) -> to.borderBottom = from.borderBottom),
        BORDER_LEFT("border-left-width", (from, to) -> to.borderLeft = from.borderLeft),
        GAP_X("column-gap", (from, to) -> to.gapX = from.gapX),
        GAP_Y("row-gap", (from, to) -> to.gapY = from.gapY),
        ALIGN_ITEMS("align-items", (from, to) -> to.alignItems = from.alignItems),
        ALIGN_SELF("align-self", (from, to) -> to.alignSelf = from.alignSelf),
        JUSTIFY_ITEMS("justify-items", (from, to) -> to.justifyItems = from.justifyItems),
        JUSTIFY_SELF("justify-self", (from, to) -> to.justifySelf = from.justifySelf),
        ALIGN_CONTENT("align-content", (from, to) -> to.alignContent = from.alignContent),
        JUSTIFY_CONTENT("justify-content", (from, to) -> to.justifyContent = from.justifyContent),
        TEXT_ALIGN("text-align", (from, to) -> to.textAlign = from.textAlign),
        FLEX_DIRECTION("flex-direction", (from, to) -> to.flexDirection = from.flexDirection),
        FLEX_WRAP("flex-wrap", (from, to) -> to.flexWrap = from.flexWrap),
        FLEX_LINE_COUNT("flex-line-count", (from, to) -> to.flexLineCount = from.flexLineCount),
        FLEX_GROW("flex-grow", (from, to) -> to.flexGrow = from.flexGrow),
        FLEX_SHRINK("flex-shrink", (from, to) -> to.flexShrink = from.flexShrink),
        FLEX_BASIS("flex-basis", (from, to) -> to.flexBasis = from.flexBasis),
        COLUMN_TEMPLATE("grid-template-columns", (from, to) -> to.columnTemplate = from.columnTemplate),
        ROW_TEMPLATE("grid-template-rows", (from, to) -> to.rowTemplate = from.rowTemplate),
        AUTO_COLUMNS("grid-auto-columns", (from, to) -> to.autoColumns = from.autoColumns),
        AUTO_ROWS("grid-auto-rows", (from, to) -> to.autoRows = from.autoRows),
        GRID_AUTO_FLOW("grid-auto-flow", (from, to) -> to.gridAutoFlow = from.gridAutoFlow),
        GRID_AREAS("grid-template-areas", (from, to) -> {
            to.gridAreas = from.gridAreas;
            to.gridTemplateAreaRowCount = from.gridTemplateAreaRowCount;
            to.gridTemplateAreaColumnCount = from.gridTemplateAreaColumnCount;
        }),
        GRID_COLUMN_START("grid-column-start", (from, to) -> to.gridColumnStart = from.gridColumnStart),
        GRID_COLUMN_END("grid-column-end", (from, to) -> to.gridColumnEnd = from.gridColumnEnd),
        GRID_ROW_START("grid-row-start", (from, to) -> to.gridRowStart = from.gridRowStart),
        GRID_ROW_END("grid-row-end", (from, to) -> to.gridRowEnd = from.gridRowEnd);

        final String name;
        final long mask;
        final BiConsumer<MutableStyle, MutableStyle> copy;
        static final Property[] BY_ORDINAL = values();
        static final Map<String, Property> BY_NAME = new HashMap<>();

        static {
            for (Property property : BY_ORDINAL) BY_NAME.put(property.name, property);
        }

        Property(String name, BiConsumer<MutableStyle, MutableStyle> copy) {
            if (ordinal() >= Long.SIZE) throw new IllegalStateException("Too many layout properties");
            this.name = name;
            this.mask = 1L << ordinal();
            this.copy = copy;
        }
    }

    /** Whether the builder explicitly set this longhand, even to its initial value. */
    public boolean declares(String name) {
        Property property = Property.BY_NAME.get(name);
        return property != null && (declarations & property.mask) != 0;
    }

    /** Copies one longhand without disturbing adjacent values. Returns false for non-layout names. */
    public boolean copyProperty(String name, Builder target) {
        Property property = Property.BY_NAME.get(name);
        if (property == null) return false;
        property.copy.accept(data, target.m);
        target.declarations |= property.mask;
        return true;
    }

    static LayoutStyle fromMutable(MutableStyle mutable) {
        return new LayoutStyle(mutable, 0);
    }

    public static Builder builder() {
        return new Builder();
    }

    public Builder toBuilder() {
        return new Builder(this);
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
        private long declarations;

        Builder() {
            this.m = new MutableStyle();
        }

        private Builder(LayoutStyle source) {
            this.m = source.data.copy();
            declarations = source.declarations;
        }

        /** Keeps the values as defaults without marking them as explicit declarations. */
        public Builder clearDeclarations() {
            declarations = 0;
            return this;
        }

        /** Keeps existing defaults but reapplies the source's explicit values and declaration mask. */
        public Builder restoreDeclarations(LayoutStyle source) {
            declarations = source.declarations;
            for (long bits = declarations; bits != 0; bits &= bits - 1) {
                Property.BY_ORDINAL[Long.numberOfTrailingZeros(bits)].copy.accept(source.data, m);
            }
            return this;
        }

        private Builder declare(Property property) {
            declarations |= property.mask;
            return this;
        }

        public Builder display(Display display) { m.setDisplay(display); return declare(Property.DISPLAY); }
        public Builder direction(Direction direction) { m.setDirection(direction); return declare(Property.DIRECTION); }
        public Builder position(Position position) { m.setPosition(position); return declare(Property.POSITION); }
        public Builder contain(Contain contain) { m.setContain(contain); return declare(Property.CONTAIN); }
        public Builder relative() { m.position = Position.RELATIVE; return declare(Property.POSITION); }
        public Builder absolute() { m.position = Position.ABSOLUTE; return declare(Property.POSITION); }
        public Builder boxSizing(BoxSizing boxSizing) { m.setBoxSizing(boxSizing); return declare(Property.BOX_SIZING); }
        public Builder itemIsTable(boolean itemIsTable) { m.itemIsTable = itemIsTable; return declare(Property.ITEM_IS_TABLE); }
        public Builder itemIsReplaced(boolean itemIsReplaced) { m.itemIsReplaced = itemIsReplaced; return declare(Property.ITEM_IS_REPLACED); }

        /** Applies compressible sizing rules to an intrinsically sized control. */
        public Builder itemIsCompressibleReplaced(boolean value) { m.itemIsCompressibleReplaced = value; return declare(Property.ITEM_IS_COMPRESSIBLE_REPLACED); }

        public Builder overflow(Overflow overflow) {
            StyleValidator.nonNull(overflow, "overflow");
            return overflow(overflow, overflow);
        }
        public Builder overflow(Overflow x, Overflow y) {
            m.setOverflow(x, y);
            declarations |= Property.OVERFLOW_X.mask | Property.OVERFLOW_Y.mask;
            return this;
        }
        public Builder overflowX(Overflow overflowX) { m.setOverflowX(overflowX); return declare(Property.OVERFLOW_X); }
        public Builder overflowY(Overflow overflowY) { m.setOverflowY(overflowY); return declare(Property.OVERFLOW_Y); }
        public Builder scrollbarWidth(float scrollbarWidth) { m.setScrollbarWidth(scrollbarWidth); return declare(Property.SCROLLBAR_WIDTH); }

        public Builder size(float width, float height) { return width(width).height(height); }
        public Builder size(Length width, Length height) { return width(width).height(height); }
        public Builder size(Length width, float height) { return width(width).height(height); }
        public Builder size(float width, Length height) { return width(width).height(height); }

        public Builder width(float width) { return width(Length.px(width)); }
        public Builder width(Length width) { m.setWidth(width); return declare(Property.WIDTH); }
        public Builder height(float height) { return height(Length.px(height)); }
        public Builder height(Length height) { m.setHeight(height); return declare(Property.HEIGHT); }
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
        public Builder minWidth(Length minWidth) { m.setMinWidth(minWidth); return declare(Property.MIN_WIDTH); }
        public Builder minHeight(float minHeight) { return minHeight(Length.px(minHeight)); }
        public Builder minHeight(Length minHeight) { m.setMinHeight(minHeight); return declare(Property.MIN_HEIGHT); }

        public Builder maxSize(float width, float height) { return maxWidth(width).maxHeight(height); }
        public Builder maxSize(Length width, Length height) { return maxWidth(width).maxHeight(height); }
        public Builder maxSize(Length width, float height) { return maxWidth(width).maxHeight(height); }
        public Builder maxSize(float width, Length height) { return maxWidth(width).maxHeight(height); }
        public Builder maxWidth(float maxWidth) { return maxWidth(Length.px(maxWidth)); }
        public Builder maxWidth(Length maxWidth) { m.setMaxWidth(maxWidth); return declare(Property.MAX_WIDTH); }
        public Builder maxHeight(float maxHeight) { return maxHeight(Length.px(maxHeight)); }
        public Builder maxHeight(Length maxHeight) { m.setMaxHeight(maxHeight); return declare(Property.MAX_HEIGHT); }

        public Builder aspectRatio(float ratio) { m.setAspectRatio(ratio); return declare(Property.ASPECT_RATIO); }
        public Builder aspectRatio(Float ratio) { return ratio == null ? clearAspectRatio() : aspectRatio(ratio.floatValue()); }
        public Builder clearAspectRatio() { m.clearAspectRatio(); return declare(Property.ASPECT_RATIO); }

        public Builder inset(float all) { return inset(Length.px(all)); }
        public Builder inset(Length all) { return inset(all, all, all, all); }
        public Builder inset(float vertical, float horizontal) { return inset(Length.px(vertical), Length.px(horizontal)); }
        public Builder inset(Length vertical, Length horizontal) { return inset(vertical, horizontal, vertical, horizontal); }
        public Builder inset(float top, float right, float bottom, float left) {
            return inset(Length.px(top), Length.px(right), Length.px(bottom), Length.px(left));
        }
        public Builder inset(Length top, Length right, Length bottom, Length left) {
            m.setInset(top, right, bottom, left);
            declarations |= Property.INSET_TOP.mask | Property.INSET_RIGHT.mask | Property.INSET_BOTTOM.mask | Property.INSET_LEFT.mask;
            return this;
        }
        public Builder top(float top) { return top(Length.px(top)); }
        public Builder top(Length top) { m.setInset(0, top); return declare(Property.INSET_TOP); }
        public Builder right(float right) { return right(Length.px(right)); }
        public Builder right(Length right) { m.setInset(1, right); return declare(Property.INSET_RIGHT); }
        public Builder bottom(float bottom) { return bottom(Length.px(bottom)); }
        public Builder bottom(Length bottom) { m.setInset(2, bottom); return declare(Property.INSET_BOTTOM); }
        public Builder left(float left) { return left(Length.px(left)); }
        public Builder left(Length left) { m.setInset(3, left); return declare(Property.INSET_LEFT); }

        public Builder margin(float all) { return margin(Length.px(all)); }
        public Builder margin(Length all) { return margin(all, all, all, all); }
        public Builder margin(float vertical, float horizontal) { return margin(Length.px(vertical), Length.px(horizontal)); }
        public Builder margin(Length vertical, Length horizontal) { return margin(vertical, horizontal, vertical, horizontal); }
        public Builder margin(float top, float right, float bottom, float left) {
            return margin(Length.px(top), Length.px(right), Length.px(bottom), Length.px(left));
        }
        public Builder margin(Length top, Length right, Length bottom, Length left) {
            m.setMargin(top, right, bottom, left);
            declarations |= Property.MARGIN_TOP.mask | Property.MARGIN_RIGHT.mask | Property.MARGIN_BOTTOM.mask | Property.MARGIN_LEFT.mask;
            return this;
        }
        public Builder marginTop(float v) { return marginTop(Length.px(v)); }
        public Builder marginTop(Length v) { m.setMargin(0, v); return declare(Property.MARGIN_TOP); }
        public Builder marginRight(float v) { return marginRight(Length.px(v)); }
        public Builder marginRight(Length v) { m.setMargin(1, v); return declare(Property.MARGIN_RIGHT); }
        public Builder marginBottom(float v) { return marginBottom(Length.px(v)); }
        public Builder marginBottom(Length v) { m.setMargin(2, v); return declare(Property.MARGIN_BOTTOM); }
        public Builder marginLeft(float v) { return marginLeft(Length.px(v)); }
        public Builder marginLeft(Length v) { m.setMargin(3, v); return declare(Property.MARGIN_LEFT); }

        public Builder padding(float all) { return padding(Length.px(all)); }
        public Builder padding(Length all) { return padding(all, all, all, all); }
        public Builder padding(float vertical, float horizontal) { return padding(Length.px(vertical), Length.px(horizontal)); }
        public Builder padding(Length vertical, Length horizontal) { return padding(vertical, horizontal, vertical, horizontal); }
        public Builder padding(float top, float right, float bottom, float left) {
            return padding(Length.px(top), Length.px(right), Length.px(bottom), Length.px(left));
        }
        public Builder padding(Length top, Length right, Length bottom, Length left) {
            m.setPadding(top, right, bottom, left);
            declarations |= Property.PADDING_TOP.mask | Property.PADDING_RIGHT.mask | Property.PADDING_BOTTOM.mask | Property.PADDING_LEFT.mask;
            return this;
        }
        public Builder paddingTop(float v) { return paddingTop(Length.px(v)); }
        public Builder paddingTop(Length v) { m.setPadding(0, v); return declare(Property.PADDING_TOP); }
        public Builder paddingRight(float v) { return paddingRight(Length.px(v)); }
        public Builder paddingRight(Length v) { m.setPadding(1, v); return declare(Property.PADDING_RIGHT); }
        public Builder paddingBottom(float v) { return paddingBottom(Length.px(v)); }
        public Builder paddingBottom(Length v) { m.setPadding(2, v); return declare(Property.PADDING_BOTTOM); }
        public Builder paddingLeft(float v) { return paddingLeft(Length.px(v)); }
        public Builder paddingLeft(Length v) { m.setPadding(3, v); return declare(Property.PADDING_LEFT); }

        public Builder border(float all) { return border(Length.px(all)); }
        public Builder border(Length all) { return border(all, all, all, all); }
        public Builder border(float vertical, float horizontal) { return border(Length.px(vertical), Length.px(horizontal)); }
        public Builder border(Length vertical, Length horizontal) { return border(vertical, horizontal, vertical, horizontal); }
        public Builder border(float top, float right, float bottom, float left) {
            return border(Length.px(top), Length.px(right), Length.px(bottom), Length.px(left));
        }
        public Builder border(Length top, Length right, Length bottom, Length left) {
            m.setBorder(top, right, bottom, left);
            declarations |= Property.BORDER_TOP.mask | Property.BORDER_RIGHT.mask | Property.BORDER_BOTTOM.mask | Property.BORDER_LEFT.mask;
            return this;
        }
        public Builder borderTop(float v) { return borderTop(Length.px(v)); }
        public Builder borderTop(Length v) { m.setBorder(0, v); return declare(Property.BORDER_TOP); }
        public Builder borderRight(float v) { return borderRight(Length.px(v)); }
        public Builder borderRight(Length v) { m.setBorder(1, v); return declare(Property.BORDER_RIGHT); }
        public Builder borderBottom(float v) { return borderBottom(Length.px(v)); }
        public Builder borderBottom(Length v) { m.setBorder(2, v); return declare(Property.BORDER_BOTTOM); }
        public Builder borderLeft(float v) { return borderLeft(Length.px(v)); }
        public Builder borderLeft(Length v) { m.setBorder(3, v); return declare(Property.BORDER_LEFT); }

        public Builder gap(float all) { return gap(Length.px(all)); }
        public Builder gap(Length all) { return gap(all, all); }
        public Builder gap(float x, float y) { return gapX(x).gapY(y); }
        public Builder gap(Length x, Length y) { return gapX(x).gapY(y); }
        public Builder gapX(float x) { return gapX(Length.px(x)); }
        public Builder gapX(Length x) { m.setGapX(x); return declare(Property.GAP_X); }
        public Builder gapY(float y) { return gapY(Length.px(y)); }
        public Builder gapY(Length y) { m.setGapY(y); return declare(Property.GAP_Y); }

        public Builder alignItems(Align align) { m.setAlignItems(align); return declare(Property.ALIGN_ITEMS); }
        public Builder alignSelf(Align align) { m.setAlignSelf(align); return declare(Property.ALIGN_SELF); }
        public Builder justifyItems(Align align) { m.setJustifyItems(align); return declare(Property.JUSTIFY_ITEMS); }
        public Builder justifySelf(Align align) { m.setJustifySelf(align); return declare(Property.JUSTIFY_SELF); }
        public Builder alignContent(Justify justify) { m.setAlignContent(justify); return declare(Property.ALIGN_CONTENT); }
        public Builder justifyContent(Justify justify) { m.setJustifyContent(justify); return declare(Property.JUSTIFY_CONTENT); }
        public Builder textAlign(TextAlign textAlign) { m.setTextAlign(textAlign); return declare(Property.TEXT_ALIGN); }
        public Builder center() {
            m.center();
            declare(Property.ALIGN_ITEMS);
            return declare(m.display == Display.GRID ? Property.JUSTIFY_ITEMS : Property.JUSTIFY_CONTENT);
        }

        public Builder flexDirection(FlexDirection flexDirection) { m.setFlexDirection(flexDirection); return declare(Property.FLEX_DIRECTION); }
        public Builder flexWrap(FlexWrap flexWrap) { m.setFlexWrap(flexWrap); return declare(Property.FLEX_WRAP); }
        public Builder flexLineCount(int flexLineCount) { m.setFlexLineCount(flexLineCount); return declare(Property.FLEX_LINE_COUNT); }
        /** Sets {@code flexGrow} and switches {@code auto} {@code flexBasis} to {@code 0%}. */
        public Builder grow(float factor) {
            boolean autoBasis = m.flexBasis.isAuto();
            m.grow(factor);
            if (autoBasis) declare(Property.FLEX_BASIS);
            return declare(Property.FLEX_GROW);
        }
        public Builder flexGrow(float flexGrow) { m.setFlexGrow(flexGrow); return declare(Property.FLEX_GROW); }
        public Builder flexShrink(float flexShrink) { m.setFlexShrink(flexShrink); return declare(Property.FLEX_SHRINK); }
        public Builder flexBasis(float px) { return flexBasis(Length.px(px)); }
        public Builder flexBasis(Length flexBasis) { m.setFlexBasis(flexBasis); return declare(Property.FLEX_BASIS); }

        public Builder columnTracks(Track... tracks) { m.setColumnTracks(tracks); return declare(Property.COLUMN_TEMPLATE); }
        public Builder rowTracks(Track... tracks) { m.setRowTracks(tracks); return declare(Property.ROW_TEMPLATE); }
        public Builder columns(int count) { m.setColumns(count); return declare(Property.COLUMN_TEMPLATE); }
        public Builder columnTemplate(GridTemplate template) { m.setColumnTemplate(template); return declare(Property.COLUMN_TEMPLATE); }
        public Builder rowTemplate(GridTemplate template) { m.setRowTemplate(template); return declare(Property.ROW_TEMPLATE); }

        public Builder autoColumns(Track... tracks) {
            m.autoColumns = List.of(StyleValidator.nonNull(tracks, "autoColumns"));
            return declare(Property.AUTO_COLUMNS);
        }
        public Builder autoRows(Track... tracks) {
            m.autoRows = List.of(StyleValidator.nonNull(tracks, "autoRows"));
            return declare(Property.AUTO_ROWS);
        }
        public Builder gridAutoFlow(GridAutoFlow flow) {
            m.gridAutoFlow = StyleValidator.nonNull(flow, "gridAutoFlow");
            return declare(Property.GRID_AUTO_FLOW);
        }
        public Builder gridAreas(GridArea... areas) {
            m.gridAreas = List.of(StyleValidator.nonNull(areas, "gridAreas"));
            return declare(Property.GRID_AREAS);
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
            return declare(Property.GRID_AREAS);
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
            declarations |= Property.GRID_COLUMN_START.mask | Property.GRID_COLUMN_END.mask;
            declarations |= Property.GRID_ROW_START.mask | Property.GRID_ROW_END.mask;
            return this;
        }
        public Builder gridColumn(GridPlacement start, GridPlacement end) {
            m.gridColumnStart = StyleValidator.nonNull(start, "gridColumnStart");
            m.gridColumnEnd = StyleValidator.nonNull(end, "gridColumnEnd");
            declarations |= Property.GRID_COLUMN_START.mask | Property.GRID_COLUMN_END.mask;
            return this;
        }
        public Builder gridRow(GridPlacement start, GridPlacement end) {
            m.gridRowStart = StyleValidator.nonNull(start, "gridRowStart");
            m.gridRowEnd = StyleValidator.nonNull(end, "gridRowEnd");
            declarations |= Property.GRID_ROW_START.mask | Property.GRID_ROW_END.mask;
            return this;
        }
        public Builder gridColumnSpan(int count) {
            m.setGridColumnSpan(count);
            declarations |= Property.GRID_COLUMN_START.mask | Property.GRID_COLUMN_END.mask;
            return this;
        }
        public Builder gridRowSpan(int count) {
            m.setGridRowSpan(count);
            declarations |= Property.GRID_ROW_START.mask | Property.GRID_ROW_END.mask;
            return this;
        }

        public LayoutStyle build() {
            return new LayoutStyle(m, declarations);
        }
    }
}
