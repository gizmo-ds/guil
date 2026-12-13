package dev.aika.guil.ui;

import dev.aika.guil.Align;
import dev.aika.guil.BoxSizing;
import dev.aika.guil.Contain;
import dev.aika.guil.Direction;
import dev.aika.guil.Display;
import dev.aika.guil.FlexDirection;
import dev.aika.guil.FlexWrap;
import dev.aika.guil.Justify;
import dev.aika.guil.LayoutStyle;
import dev.aika.guil.Length;
import dev.aika.guil.Overflow;
import dev.aika.guil.Position;
import dev.aika.guil.TextAlign;
import dev.aika.guil.Track;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/** UI appearance and layout style value layered over {@link LayoutStyle}. */
public final class UiStyle {
    public static final UiStyle DEFAULT = new Builder().build();

    private final LayoutStyle layout;
    private final Integer textColor;
    private final Boolean textShadow;
    private final Integer disabledTextColor;
    private final Integer background;
    private final Integer hoverBackground;
    private final Integer pressedBackground;
    private final Integer disabledBackground;
    private final Integer focusOutlineColor;
    private final Integer borderColor;
    private final boolean clip;
    private final Map<String, Object> properties;

    private UiStyle(Builder builder) {
        layout = builder.layout.build();
        textColor = builder.textColor;
        textShadow = builder.textShadow;
        disabledTextColor = builder.disabledTextColor;
        background = builder.background;
        hoverBackground = builder.hoverBackground;
        pressedBackground = builder.pressedBackground;
        disabledBackground = builder.disabledBackground;
        focusOutlineColor = builder.focusOutlineColor;
        borderColor = builder.borderColor;
        clip = builder.clip;
        properties = builder.properties == null ? Map.of() : Map.copyOf(builder.properties);
    }

    public static Builder builder() {
        return new Builder();
    }

    static UiStyle fromLayout(LayoutStyle layout) {
        return new Builder(layout).build();
    }

    public LayoutStyle layoutStyle() { return layout; }
    public Integer textColor() { return textColor; }
    public Boolean textShadow() { return textShadow; }
    public Integer disabledTextColor() { return disabledTextColor; }
    /** Returns the default background ARGB override, or {@code null} if unset. */
    public Integer backgroundColor() { return background; }
    /** Returns the hover background ARGB override, or {@code null} if unset. */
    public Integer hoverBackgroundColor() { return hoverBackground; }
    /** Returns the pressed background ARGB override, or {@code null} if unset. */
    public Integer pressedBackgroundColor() { return pressedBackground; }
    /** Returns the disabled background ARGB override, or {@code null} if unset. */
    public Integer disabledBackgroundColor() { return disabledBackground; }
    public Integer focusOutlineColor() { return focusOutlineColor; }
    public Integer borderColor() { return borderColor; }
    public boolean clips() { return clip; }

    /** Returns a custom property by its exact name, or {@code null} if absent. */
    public <T> T property(String name, Class<T> type) {
        return type.cast(properties.get(Objects.requireNonNull(name, "name must not be null")));
    }

    public Builder toBuilder() { return new Builder(this); }

    /** Mutable UI style builder with direct passthrough to high-frequency layout properties. */
    public static final class Builder {
        private final LayoutStyle.Builder layout;
        private Integer textColor;
        private Boolean textShadow;
        private Integer disabledTextColor;
        private Integer background;
        private Integer hoverBackground;
        private Integer pressedBackground;
        private Integer disabledBackground;
        private Integer focusOutlineColor;
        private Integer borderColor;
        private boolean clip;
        private Map<String, Object> properties;

        public Builder() {
            layout = LayoutStyle.builder();
        }

        private Builder(UiStyle source) {
            layout = source.layout.toBuilder();
            textColor = source.textColor;
            textShadow = source.textShadow;
            disabledTextColor = source.disabledTextColor;
            background = source.background;
            hoverBackground = source.hoverBackground;
            pressedBackground = source.pressedBackground;
            disabledBackground = source.disabledBackground;
            focusOutlineColor = source.focusOutlineColor;
            borderColor = source.borderColor;
            clip = source.clip;
            if (!source.properties.isEmpty()) properties = new HashMap<>(source.properties);
        }

        private Builder(LayoutStyle source) {
            layout = Objects.requireNonNull(source, "layout style must not be null").toBuilder();
        }

        public Builder layout(Consumer<LayoutStyle.Builder> editor) {
            Objects.requireNonNull(editor, "editor must not be null").accept(layout);
            return this;
        }

        // ---- Layout passthrough ----

        public Builder display(Display display) { layout.display(display); return this; }
        public Builder direction(Direction direction) { layout.direction(direction); return this; }
        public Builder position(Position position) { layout.position(position); return this; }
        public Builder contain(Contain contain) { layout.contain(contain); return this; }
        public Builder absolute() { layout.absolute(); return this; }
        public Builder relative() { layout.relative(); return this; }
        public Builder boxSizing(BoxSizing boxSizing) { layout.boxSizing(boxSizing); return this; }
        public Builder flexDirection(FlexDirection flexDirection) { layout.flexDirection(flexDirection); return this; }
        public Builder flexWrap(FlexWrap flexWrap) { layout.flexWrap(flexWrap); return this; }
        public Builder flexLineCount(int flexLineCount) { layout.flexLineCount(flexLineCount); return this; }

        public Builder width(float width) { layout.width(width); return this; }
        public Builder width(Length width) { layout.width(width); return this; }
        public Builder widthPercent(float percent) { layout.widthPercent(percent); return this; }
        public Builder height(float height) { layout.height(height); return this; }
        public Builder height(Length height) { layout.height(height); return this; }
        public Builder heightPercent(float percent) { layout.heightPercent(percent); return this; }
        public Builder size(float width, float height) { layout.size(width, height); return this; }
        public Builder size(Length width, Length height) { layout.size(width, height); return this; }
        public Builder size(Length width, float height) { layout.size(width, height); return this; }
        public Builder size(float width, Length height) { layout.size(width, height); return this; }
        public Builder fill() { layout.fill(); return this; }
        public Builder fillWidth() { layout.fillWidth(); return this; }
        public Builder fillHeight() { layout.fillHeight(); return this; }

        public Builder minWidth(float width) { layout.minWidth(width); return this; }
        public Builder minWidth(Length width) { layout.minWidth(width); return this; }
        public Builder minHeight(float height) { layout.minHeight(height); return this; }
        public Builder minHeight(Length height) { layout.minHeight(height); return this; }
        public Builder minSize(float width, float height) { layout.minSize(width, height); return this; }
        public Builder minSize(Length width, Length height) { layout.minSize(width, height); return this; }
        public Builder minSize(Length width, float height) { layout.minSize(width, height); return this; }
        public Builder minSize(float width, Length height) { layout.minSize(width, height); return this; }

        public Builder maxWidth(float width) { layout.maxWidth(width); return this; }
        public Builder maxWidth(Length width) { layout.maxWidth(width); return this; }
        public Builder maxHeight(float height) { layout.maxHeight(height); return this; }
        public Builder maxHeight(Length height) { layout.maxHeight(height); return this; }
        public Builder maxSize(float width, float height) { layout.maxSize(width, height); return this; }
        public Builder maxSize(Length width, Length height) { layout.maxSize(width, height); return this; }
        public Builder maxSize(Length width, float height) { layout.maxSize(width, height); return this; }
        public Builder maxSize(float width, Length height) { layout.maxSize(width, height); return this; }

        public Builder aspectRatio(float ratio) { layout.aspectRatio(ratio); return this; }
        public Builder clearAspectRatio() { layout.clearAspectRatio(); return this; }

        public Builder grow(float factor) { layout.grow(factor); return this; }
        public Builder flexGrow(float flexGrow) { layout.flexGrow(flexGrow); return this; }
        public Builder flexShrink(float flexShrink) { layout.flexShrink(flexShrink); return this; }
        public Builder flexBasis(float px) { layout.flexBasis(px); return this; }
        public Builder flexBasis(Length flexBasis) { layout.flexBasis(flexBasis); return this; }

        public Builder padding(float all) { layout.padding(all); return this; }
        public Builder padding(Length all) { layout.padding(all); return this; }
        public Builder padding(float vertical, float horizontal) { layout.padding(vertical, horizontal); return this; }
        public Builder padding(Length vertical, Length horizontal) { layout.padding(vertical, horizontal); return this; }
        public Builder padding(float top, float right, float bottom, float left) { layout.padding(top, right, bottom, left); return this; }
        public Builder padding(Length top, Length right, Length bottom, Length left) { layout.padding(top, right, bottom, left); return this; }
        public Builder paddingTop(float v) { layout.paddingTop(v); return this; }
        public Builder paddingTop(Length v) { layout.paddingTop(v); return this; }
        public Builder paddingRight(float v) { layout.paddingRight(v); return this; }
        public Builder paddingRight(Length v) { layout.paddingRight(v); return this; }
        public Builder paddingBottom(float v) { layout.paddingBottom(v); return this; }
        public Builder paddingBottom(Length v) { layout.paddingBottom(v); return this; }
        public Builder paddingLeft(float v) { layout.paddingLeft(v); return this; }
        public Builder paddingLeft(Length v) { layout.paddingLeft(v); return this; }

        public Builder margin(float all) { layout.margin(all); return this; }
        public Builder margin(Length all) { layout.margin(all); return this; }
        public Builder margin(float vertical, float horizontal) { layout.margin(vertical, horizontal); return this; }
        public Builder margin(Length vertical, Length horizontal) { layout.margin(vertical, horizontal); return this; }
        public Builder margin(float top, float right, float bottom, float left) { layout.margin(top, right, bottom, left); return this; }
        public Builder margin(Length top, Length right, Length bottom, Length left) { layout.margin(top, right, bottom, left); return this; }
        public Builder marginTop(float v) { layout.marginTop(v); return this; }
        public Builder marginTop(Length v) { layout.marginTop(v); return this; }
        public Builder marginRight(float v) { layout.marginRight(v); return this; }
        public Builder marginRight(Length v) { layout.marginRight(v); return this; }
        public Builder marginBottom(float v) { layout.marginBottom(v); return this; }
        public Builder marginBottom(Length v) { layout.marginBottom(v); return this; }
        public Builder marginLeft(float v) { layout.marginLeft(v); return this; }
        public Builder marginLeft(Length v) { layout.marginLeft(v); return this; }

        public Builder border(float all) { layout.border(all); return this; }
        public Builder border(Length all) { layout.border(all); return this; }
        public Builder border(float vertical, float horizontal) { layout.border(vertical, horizontal); return this; }
        public Builder border(Length vertical, Length horizontal) { layout.border(vertical, horizontal); return this; }
        public Builder border(float top, float right, float bottom, float left) { layout.border(top, right, bottom, left); return this; }
        public Builder border(Length top, Length right, Length bottom, Length left) { layout.border(top, right, bottom, left); return this; }

        public Builder gap(float gap) { layout.gap(gap); return this; }
        public Builder gap(Length gap) { layout.gap(gap); return this; }
        public Builder gap(float x, float y) { layout.gap(x, y); return this; }
        public Builder gap(Length x, Length y) { layout.gap(x, y); return this; }
        public Builder gapX(float x) { layout.gapX(x); return this; }
        public Builder gapX(Length x) { layout.gapX(x); return this; }
        public Builder gapY(float y) { layout.gapY(y); return this; }
        public Builder gapY(Length y) { layout.gapY(y); return this; }

        public Builder center() { layout.center(); return this; }
        public Builder alignItems(Align align) { layout.alignItems(align); return this; }
        public Builder alignSelf(Align align) { layout.alignSelf(align); return this; }
        public Builder alignContent(Justify justify) { layout.alignContent(justify); return this; }
        public Builder justifyContent(Justify justify) { layout.justifyContent(justify); return this; }
        public Builder justifyItems(Align align) { layout.justifyItems(align); return this; }
        public Builder justifySelf(Align align) { layout.justifySelf(align); return this; }
        public Builder textAlign(TextAlign textAlign) { layout.textAlign(textAlign); return this; }

        public Builder overflow(Overflow overflow) { layout.overflow(overflow); return this; }
        public Builder overflow(Overflow x, Overflow y) { layout.overflow(x, y); return this; }
        public Builder overflowX(Overflow x) { layout.overflowX(x); return this; }
        public Builder overflowY(Overflow y) { layout.overflowY(y); return this; }
        public Builder scrollbarWidth(float width) { layout.scrollbarWidth(width); return this; }

        public Builder inset(float all) { layout.inset(all); return this; }
        public Builder inset(Length all) { layout.inset(all); return this; }
        public Builder inset(float vertical, float horizontal) { layout.inset(vertical, horizontal); return this; }
        public Builder inset(Length vertical, Length horizontal) { layout.inset(vertical, horizontal); return this; }
        public Builder inset(float top, float right, float bottom, float left) { layout.inset(top, right, bottom, left); return this; }
        public Builder inset(Length top, Length right, Length bottom, Length left) { layout.inset(top, right, bottom, left); return this; }
        public Builder top(float top) { layout.top(top); return this; }
        public Builder top(Length top) { layout.top(top); return this; }
        public Builder right(float right) { layout.right(right); return this; }
        public Builder right(Length right) { layout.right(right); return this; }
        public Builder bottom(float bottom) { layout.bottom(bottom); return this; }
        public Builder bottom(Length bottom) { layout.bottom(bottom); return this; }
        public Builder left(float left) { layout.left(left); return this; }
        public Builder left(Length left) { layout.left(left); return this; }

        public Builder columnTracks(Track... tracks) { layout.columnTracks(tracks); return this; }
        public Builder rowTracks(Track... tracks) { layout.rowTracks(tracks); return this; }
        public Builder columns(int count) { layout.columns(count); return this; }
        public Builder gridColumnSpan(int count) { layout.gridColumnSpan(count); return this; }
        public Builder gridRowSpan(int count) { layout.gridRowSpan(count); return this; }

        // ---- Visual appearance ----

        /** Sets the text ARGB color. Pass {@code null} to clear only this override. */
        public Builder textColor(Integer argb) {
            textColor = argb;
            return this;
        }

        /** Clears the text color override, equivalent to {@code textColor(null)}. */
        public Builder inheritTextColor() {
            return textColor(null);
        }

        /** Sets whether host-native text rendering should draw a shadow. */
        public Builder textShadow(boolean shadow) {
            textShadow = shadow;
            return this;
        }

        /** Inherits the text-shadow setting from the host theme. */
        public Builder inheritTextShadow() {
            textShadow = null;
            return this;
        }

        /** Sets the disabled text ARGB color. Pass {@code null} to clear only this override. */
        public Builder disabledTextColor(Integer argb) {
            disabledTextColor = argb;
            return this;
        }

        /** Sets the default background ARGB color. Pass {@code null} to clear only this override. */
        public Builder backgroundColor(Integer argb) {
            background = argb;
            return this;
        }

        /** Sets the hover background ARGB color. Pass {@code null} to clear only this override. */
        public Builder hoverBackgroundColor(Integer argb) {
            hoverBackground = argb;
            return this;
        }

        /** Sets the pressed background ARGB color. Pass {@code null} to clear only this override. */
        public Builder pressedBackgroundColor(Integer argb) {
            pressedBackground = argb;
            return this;
        }

        /** Sets the disabled background ARGB color. Pass {@code null} to clear only this override. */
        public Builder disabledBackgroundColor(Integer argb) {
            disabledBackground = argb;
            return this;
        }

        /** Clears the default, hover, pressed and disabled background overrides. */
        public Builder noBackground() {
            background = null;
            hoverBackground = null;
            pressedBackground = null;
            disabledBackground = null;
            return this;
        }

        /** Sets the focus outline ARGB color. Pass {@code null} to clear only this override. */
        public Builder focusOutlineColor(Integer argb) {
            focusOutlineColor = argb;
            return this;
        }

        /** Sets the border ARGB color. Pass {@code null} to clear only this override. */
        public Builder borderColor(Integer argb) {
            borderColor = argb;
            return this;
        }

        public Builder clip(boolean clip) {
            this.clip = clip;
            return this;
        }

        /** Enables clipping of descendants to this node's bounds. */
        public Builder clip() { return clip(true); }

        /** Stores a custom property. Use immutable values to keep built styles stable. */
        public Builder property(String name, Object value) {
            Objects.requireNonNull(name, "name must not be null");
            Objects.requireNonNull(value, "value must not be null");
            if (properties == null) properties = new HashMap<>();
            properties.put(name, value);
            return this;
        }

        public UiStyle build() { return new UiStyle(this); }
    }
}
