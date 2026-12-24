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
import dev.aika.guil.Node;
import dev.aika.guil.Overflow;
import dev.aika.guil.Position;
import dev.aika.guil.TextAlign;
import dev.aika.guil.Track;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/** UI appearance and layout style value layered over {@link LayoutStyle}. */
public final class UiStyle {
    private static final Builder EMPTY = new Builder();
    public static final UiStyle DEFAULT = new UiStyle(EMPTY, LayoutStyle.DEFAULT);

    private final LayoutStyle layout;
    private static final int TEXT_COLOR = 1 << 0;
    private static final int TEXT_SHADOW = 1 << 1;
    private static final int PLACEHOLDER_COLOR = 1 << 2;
    private static final int BACKGROUND = 1 << 3;
    private static final int FOCUS_OUTLINE_COLOR = 1 << 4;
    private static final int BORDER_COLOR = 1 << 5;
    private static final int CLIP = 1 << 6;
    private final int declarations;
    private final Set<String> customDeclarations;
    private final Integer textColor;
    private final Boolean textShadow;
    private final Integer placeholderColor;
    private final Integer background;
    private final Integer focusOutlineColor;
    private final Integer borderColor;
    private final boolean clip;
    private final Map<String, Object> properties;

    private UiStyle(Builder builder, LayoutStyle layout) {
        this.layout = layout;
        declarations = builder.declarations;
        customDeclarations = builder.customDeclarations == null ? Set.of() : Set.copyOf(builder.customDeclarations);
        textColor = builder.textColor;
        textShadow = builder.textShadow;
        placeholderColor = builder.placeholderColor;
        background = builder.background;
        focusOutlineColor = builder.focusOutlineColor;
        borderColor = builder.borderColor;
        clip = builder.clip;
        properties = builder.properties == null ? Map.of() : Map.copyOf(builder.properties);
    }

    public static Builder builder() {
        return new Builder();
    }

    // Node.style() already returns an immutable snapshot with no explicit declarations.
    static UiStyle fromNode(Node node) {
        return new UiStyle(EMPTY, node.style());
    }

    static UiStyle fromLayout(LayoutStyle layout) {
        return new Builder(layout).build();
    }

    public LayoutStyle layoutStyle() { return layout; }
    public Integer textColor() { return textColor; }
    public Boolean textShadow() { return textShadow; }
    public Integer placeholderColor() { return placeholderColor; }
    /** Returns the default background ARGB override, or {@code null} if unset. */
    public Integer backgroundColor() { return background; }
    public Integer focusOutlineColor() { return focusOutlineColor; }
    public Integer borderColor() { return borderColor; }
    public boolean clips() { return clip; }

    /** Returns a custom property by its exact name, or {@code null} if absent. */
    public <T> T property(String name, Class<T> type) {
        return type.cast(properties.get(Objects.requireNonNull(name, "name must not be null")));
    }

    boolean sameValues(UiStyle other) {
        return this == other || layout.equals(other.layout) && Objects.equals(textColor, other.textColor)
            && Objects.equals(textShadow, other.textShadow) && Objects.equals(placeholderColor, other.placeholderColor)
            && Objects.equals(background, other.background) && Objects.equals(borderColor, other.borderColor)
            && Objects.equals(focusOutlineColor, other.focusOutlineColor) && clip == other.clip
            && properties.equals(other.properties);
    }

    boolean declares(String name) {
        return switch (name) {
            case "color" -> (declarations & TEXT_COLOR) != 0;
            case "text-shadow" -> (declarations & TEXT_SHADOW) != 0;
            case "placeholder-color" -> (declarations & PLACEHOLDER_COLOR) != 0;
            case "background-color" -> (declarations & BACKGROUND) != 0;
            case "focus-outline-color" -> (declarations & FOCUS_OUTLINE_COLOR) != 0;
            case "border-color" -> (declarations & BORDER_COLOR) != 0;
            case "border-top-color", "border-bottom-color", "border-left-color", "border-right-color" ->
                (declarations & BORDER_COLOR) != 0 || customDeclarations.contains(name);
            case "clip" -> (declarations & CLIP) != 0;
            default -> layout.declares(name) || customDeclarations.contains(name);
        };
    }

    void copyProperty(String name, Builder target) {
        switch (name) {
            case "color" -> target.textColor(textColor);
            case "text-align" -> {
                layout.copyProperty(name, target.layout);
                target.property(name, properties.get(name));
            }
            case "text-shadow" -> {
                if (textShadow == null) target.inheritTextShadow();
                else target.textShadow(textShadow);
                if (properties.containsKey(name)) target.property(name, properties.get(name));
            }
            case "placeholder-color" -> target.placeholderColor(placeholderColor);
            case "background-color" -> {
                target.backgroundColor(background);
                if (properties.containsKey(name)) target.property(name, properties.get(name));
            }
            case "focus-outline-color" -> target.focusOutlineColor(focusOutlineColor);
            case "border-color" -> target.borderColor(borderColor);
            case "clip" -> target.clip(clip);
            default -> {
                if (!layout.copyProperty(name, target.layout)) target.property(name, properties.get(name));
            }
        }
    }

    public Builder toBuilder() { return new Builder(this); }

    /** Mutable UI style builder with direct passthrough to high-frequency layout properties. */
    public static final class Builder {
        private final LayoutStyle.Builder layout;
        private int declarations;
        private Set<String> customDeclarations;
        private Integer textColor;
        private Boolean textShadow;
        private Integer placeholderColor;
        private Integer background;
        private Integer focusOutlineColor;
        private Integer borderColor;
        private boolean clip;
        private Map<String, Object> properties;

        public Builder() {
            layout = LayoutStyle.builder();
        }

        private Builder(UiStyle source) {
            layout = source.layout.toBuilder();
            declarations = source.declarations;
            if (!source.customDeclarations.isEmpty()) customDeclarations = new HashSet<>(source.customDeclarations);
            textColor = source.textColor;
            textShadow = source.textShadow;
            placeholderColor = source.placeholderColor;
            background = source.background;
            focusOutlineColor = source.focusOutlineColor;
            borderColor = source.borderColor;
            clip = source.clip;
            if (!source.properties.isEmpty()) properties = new HashMap<>(source.properties);
        }

        private Builder(LayoutStyle source) {
            layout = Objects.requireNonNull(source, "layout style must not be null").toBuilder().clearDeclarations();
        }

        public Builder layout(Consumer<LayoutStyle.Builder> editor) {
            Objects.requireNonNull(editor, "editor must not be null").accept(layout);
            return this;
        }

        Builder clearDeclarations() {
            layout.clearDeclarations();
            declarations = 0;
            customDeclarations = null;
            return this;
        }

        /** Treats current values as defaults and reapplies only the source's explicit declarations. */
        Builder restoreDeclarations(UiStyle source) {
            layout.restoreDeclarations(source.layout);
            declarations = source.declarations;
            if ((declarations & TEXT_COLOR) != 0) textColor = source.textColor;
            if ((declarations & TEXT_SHADOW) != 0) textShadow = source.textShadow;
            if ((declarations & PLACEHOLDER_COLOR) != 0) placeholderColor = source.placeholderColor;
            if ((declarations & BACKGROUND) != 0) background = source.background;
            if ((declarations & FOCUS_OUTLINE_COLOR) != 0) focusOutlineColor = source.focusOutlineColor;
            if ((declarations & BORDER_COLOR) != 0) borderColor = source.borderColor;
            if ((declarations & CLIP) != 0) clip = source.clip;
            customDeclarations = null;
            for (String name : source.customDeclarations) property(name, source.properties.get(name));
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
        public Builder borderTop(float v) { layout.borderTop(v); return this; }
        public Builder borderTop(Length v) { layout.borderTop(v); return this; }
        public Builder borderRight(float v) { layout.borderRight(v); return this; }
        public Builder borderRight(Length v) { layout.borderRight(v); return this; }
        public Builder borderBottom(float v) { layout.borderBottom(v); return this; }
        public Builder borderBottom(Length v) { layout.borderBottom(v); return this; }
        public Builder borderLeft(float v) { layout.borderLeft(v); return this; }
        public Builder borderLeft(Length v) { layout.borderLeft(v); return this; }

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
            declarations |= TEXT_COLOR;
            textColor = argb;
            return this;
        }

        /** Clears the text color override, equivalent to {@code textColor(null)}. */
        public Builder inheritTextColor() {
            return textColor(null);
        }

        /** Sets whether host-native text rendering should draw a shadow. */
        public Builder textShadow(boolean shadow) {
            declarations |= TEXT_SHADOW;
            textShadow = shadow;
            if (properties != null) properties.remove("text-shadow");
            return this;
        }

        /** Inherits the text-shadow setting from the host theme. */
        public Builder inheritTextShadow() {
            declarations |= TEXT_SHADOW;
            textShadow = null;
            if (properties != null) properties.remove("text-shadow");
            return this;
        }

        /** Sets the placeholder ARGB color. Pass {@code null} to use the theme. */
        public Builder placeholderColor(Integer argb) {
            declarations |= PLACEHOLDER_COLOR;
            placeholderColor = argb;
            return this;
        }

        /** Sets the background ARGB color. Pass {@code null} to use the theme. */
        public Builder backgroundColor(Integer argb) {
            declarations |= BACKGROUND;
            background = argb;
            if (properties != null) properties.remove("background-color");
            return this;
        }

        /** Clears the background override. */
        public Builder noBackground() {
            return backgroundColor(null);
        }

        /** Sets the focus outline ARGB color. Pass {@code null} to clear only this override. */
        public Builder focusOutlineColor(Integer argb) {
            declarations |= FOCUS_OUTLINE_COLOR;
            focusOutlineColor = argb;
            return this;
        }

        /** Sets the border ARGB color. Pass {@code null} to clear only this override. */
        public Builder borderColor(Integer argb) {
            declarations |= BORDER_COLOR;
            borderColor = argb;
            return this;
        }

        public Builder clip(boolean clip) {
            declarations |= CLIP;
            this.clip = clip;
            return this;
        }

        /** Enables clipping of descendants to this node's bounds. */
        public Builder clip() { return clip(true); }

        /** Stores an immutable custom value, or explicitly clears the property with {@code null}. */
        public Builder property(String name, Object value) {
            Objects.requireNonNull(name, "name must not be null");
            if (customDeclarations == null) customDeclarations = new HashSet<>();
            customDeclarations.add(name);
            if (value == null) {
                if (properties != null) properties.remove(name);
            } else {
                if (properties == null) properties = new HashMap<>();
                properties.put(name, value);
            }
            return this;
        }

        public UiStyle build() { return new UiStyle(this, layout.build()); }
    }
}
