package dev.aika.guil.ui;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/** Optional host colors, painters and geometry. The default theme provides no control skin. */
public final class UiTheme {
    public static final UiTheme DEFAULT = builder().build();

    private final Map<String, CustomPainter> surfaces;
    private final Map<String, CustomPainter> overlays;
    private final Map<String, Map<String, CustomPainter>> parts;
    private final int textColor;
    private final Integer inputTextColor;
    private final boolean textShadow;
    private final Integer disabledTextColor;
    private final Integer focusOutlineColor;
    private final int buttonBackground;
    private final int buttonHoverBackground;
    private final int buttonPressedBackground;
    private final int buttonDisabledBackground;
    private final int accentColor;
    private final int controlBackground;
    private final Integer dropdownHighlightedTextColor;
    private final int controlBorder;
    private final int controlFocusedBorder;
    private final Integer placeholderColor;
    private final int invalidBorderColor;
    private final int scrollbarTrack;
    private final int scrollbarThumb;
    private final UiMetrics metrics;
    private final CustomPainter textFieldPainter;
    private final CustomPainter textAreaPainter;
    private final Dropdown.OptionPainter dropdownOptionPainter;
    private final Tabs.TabPainter tabPainter;
    private final Tabs.ArrowPainter tabArrowPainter;
    private final Tree.RowPainter treeRowPainter;
    private final Tree.IndicatorPainter treeIndicatorPainter;
    private final Integer treeLineColor;
    private final Tree.LinePainter treeLinePainter;
    private final ScrollbarPainter scrollbarPainter;

    private UiTheme(Builder b) {
        surfaces = Map.copyOf(b.surfaces);
        overlays = Map.copyOf(b.overlays);
        var snapshot = new HashMap<String, Map<String, CustomPainter>>();
        b.parts.forEach((type, painters) -> snapshot.put(type, Map.copyOf(painters)));
        parts = Map.copyOf(snapshot);
        this.textColor = b.textColor;
        this.inputTextColor = b.inputTextColor;
        this.textShadow = b.textShadow;
        this.disabledTextColor = b.disabledTextColor;
        this.focusOutlineColor = b.focusOutlineColor;
        this.buttonBackground = b.buttonBackground;
        this.buttonHoverBackground = b.buttonHoverBackground;
        this.buttonPressedBackground = b.buttonPressedBackground;
        this.buttonDisabledBackground = b.buttonDisabledBackground;
        this.accentColor = b.accentColor;
        this.controlBackground = b.controlBackground;
        this.dropdownHighlightedTextColor = b.dropdownHighlightedTextColor;
        this.controlBorder = b.controlBorder;
        this.controlFocusedBorder = b.controlFocusedBorder;
        this.placeholderColor = b.placeholderColor;
        this.invalidBorderColor = b.invalidBorderColor;
        this.scrollbarTrack = b.scrollbarTrack;
        this.scrollbarThumb = b.scrollbarThumb;
        this.metrics = b.metrics;
        this.textFieldPainter = b.textFieldPainter;
        this.textAreaPainter = b.textAreaPainter;
        this.dropdownOptionPainter = b.dropdownOptionPainter;
        this.tabPainter = b.tabPainter;
        this.tabArrowPainter = b.tabArrowPainter;
        this.treeRowPainter = b.treeRowPainter;
        this.treeIndicatorPainter = b.treeIndicatorPainter;
        this.treeLineColor = b.treeLineColor;
        this.treeLinePainter = b.treeLinePainter;
        this.scrollbarPainter = b.scrollbarPainter;
    }

    public static Builder builder() { return new Builder(); }
    public Builder toBuilder() { return new Builder(this); }

    public UiMetrics metrics() { return metrics; }

    boolean layoutDiffers(UiTheme other) {
        return !metrics.equals(other.metrics)
            || (textAreaPainter == null) != (other.textAreaPainter == null)
            || changesIndicatorPresence(other) || other.changesIndicatorPresence(this);
    }

    // Only auto-sized indicators use a part registration to decide whether to reserve space.
    private boolean changesIndicatorPresence(UiTheme other) {
        for (var entry : parts.entrySet()) {
            var names = entry.getValue();
            if (names.containsKey("arrow") && other.partPainter(entry.getKey(), "arrow") == null
                    || names.containsKey("indicator") && other.partPainter(entry.getKey(), "indicator") == null) return true;
        }
        return false;
    }

    /** The surface registered for this exact GCSS type, or null for the built-in surface. */
    public CustomPainter surfacePainter(String type) { return surfaces.get(type); }
    public CustomPainter overlayPainter(String type) { return overlays.get(type); }
    public CustomPainter partPainter(String type, String name) {
        Map<String, CustomPainter> painters = parts.get(type);
        return painters == null ? null : painters.get(name);
    }

    public int textColor() { return textColor; }
    /** Default text and caret color for text and number editors. Falls back to {@link #textColor()}. */
    public int inputTextColor() { return inputTextColor != null ? inputTextColor : textColor; }
    public boolean textShadow() { return textShadow; }
    public int disabledTextColor() { return disabledTextColor != null ? disabledTextColor : textColor; }
    public int focusOutlineColor() { return focusOutlineColor != null ? focusOutlineColor : textColor; }
    public int buttonBackground() { return buttonBackground; }
    public int buttonHoverBackground() { return buttonHoverBackground; }
    public int buttonPressedBackground() { return buttonPressedBackground; }
    public int buttonDisabledBackground() { return buttonDisabledBackground; }
    public int accentColor() { return accentColor; }
    public int controlBackground() { return controlBackground; }
    public int dropdownHighlightedTextColor() {
        if (dropdownHighlightedTextColor != null) return dropdownHighlightedTextColor;
        return (controlBackground >>> 24) == 0 ? textColor : controlBackground;
    }
    public int controlBorder() { return controlBorder; }
    public int controlFocusedBorder() { return controlFocusedBorder; }
    public int placeholderColor() { return placeholderColor != null ? placeholderColor : textColor; }
    public int invalidBorderColor() { return invalidBorderColor; }
    public int scrollbarTrack() { return scrollbarTrack; }
    public int scrollbarThumb() { return scrollbarThumb; }
    /** Optional full replacement for {@link TextField} rendering, including editor content. */
    public CustomPainter textFieldPainter() { return textFieldPainter; }
    /** Optional full replacement for {@link TextArea} rendering, including editor content. */
    public CustomPainter textAreaPainter() { return textAreaPainter; }
    /** Optional surface painter for {@link Dropdown} options. Defaults to button rendering. */
    public Dropdown.OptionPainter dropdownOptionPainter() { return dropdownOptionPainter; }
    /** Optional surface painter for {@link Tabs} labels. */
    public Tabs.TabPainter tabPainter() { return tabPainter; }
    /** Optional full painter for each overflow arrow button in {@link Tabs}. */
    public Tabs.ArrowPainter tabArrowPainter() { return tabArrowPainter; }
    /** Optional surface painter for {@link Tree} rows. */
    public Tree.RowPainter treeRowPainter() { return treeRowPainter; }
    /** Optional painter for the expansion indicator on each {@link Tree} branch. */
    public Tree.IndicatorPainter treeIndicatorPainter() { return treeIndicatorPainter; }
    /** Connector color for {@link Tree} rows. Defaults to {@link #textColor()} at 20% of its alpha. */
    public int treeLineColor() {
        if (treeLineColor != null) return treeLineColor;
        return (int) Math.round((textColor >>> 24) * 0.2) << 24 | (textColor & 0xffffff);
    }
    /** Optional painter for each {@link Tree} connector segment. */
    public Tree.LinePainter treeLinePainter() { return treeLinePainter; }
    /** Optional painter for {@link ScrollView} and {@link TextArea} scrollbars. Null uses track and thumb colors. */
    public ScrollbarPainter scrollbarPainter() { return scrollbarPainter; }

    public static final class Builder {
        private final Map<String, CustomPainter> surfaces = new HashMap<>();
        private final Map<String, CustomPainter> overlays = new HashMap<>();
        private final Map<String, Map<String, CustomPainter>> parts = new HashMap<>();
        private int textColor = 0xFF000000;
        private Integer inputTextColor;
        private boolean textShadow;
        private Integer disabledTextColor;
        private Integer focusOutlineColor;
        private int buttonBackground;
        private int buttonHoverBackground;
        private int buttonPressedBackground;
        private int buttonDisabledBackground;
        private int accentColor;
        private int controlBackground;
        private Integer dropdownHighlightedTextColor;
        private int controlBorder;
        private int controlFocusedBorder;
        private Integer placeholderColor;
        private int invalidBorderColor;
        private int scrollbarTrack;
        private int scrollbarThumb;
        private UiMetrics metrics = UiMetrics.DEFAULT;
        private CustomPainter textFieldPainter;
        private CustomPainter textAreaPainter;
        private Dropdown.OptionPainter dropdownOptionPainter;
        private Tabs.TabPainter tabPainter;
        private Tabs.ArrowPainter tabArrowPainter;
        private Tree.RowPainter treeRowPainter;
        private Tree.IndicatorPainter treeIndicatorPainter;
        private Integer treeLineColor;
        private Tree.LinePainter treeLinePainter;
        private ScrollbarPainter scrollbarPainter;

        public Builder() { }

        private Builder(UiTheme t) {
            surfaces.putAll(t.surfaces);
            overlays.putAll(t.overlays);
            t.parts.forEach((type, painters) -> parts.put(type, new HashMap<>(painters)));
            this.textColor = t.textColor;
            this.inputTextColor = t.inputTextColor;
            this.textShadow = t.textShadow;
            this.disabledTextColor = t.disabledTextColor;
            this.focusOutlineColor = t.focusOutlineColor;
            this.buttonBackground = t.buttonBackground;
            this.buttonHoverBackground = t.buttonHoverBackground;
            this.buttonPressedBackground = t.buttonPressedBackground;
            this.buttonDisabledBackground = t.buttonDisabledBackground;
            this.accentColor = t.accentColor;
            this.controlBackground = t.controlBackground;
            this.dropdownHighlightedTextColor = t.dropdownHighlightedTextColor;
            this.controlBorder = t.controlBorder;
            this.controlFocusedBorder = t.controlFocusedBorder;
            this.placeholderColor = t.placeholderColor;
            this.invalidBorderColor = t.invalidBorderColor;
            this.scrollbarTrack = t.scrollbarTrack;
            this.scrollbarThumb = t.scrollbarThumb;
            this.metrics = t.metrics;
            this.textFieldPainter = t.textFieldPainter;
            this.textAreaPainter = t.textAreaPainter;
            this.dropdownOptionPainter = t.dropdownOptionPainter;
            this.tabPainter = t.tabPainter;
            this.tabArrowPainter = t.tabArrowPainter;
            this.treeRowPainter = t.treeRowPainter;
            this.treeIndicatorPainter = t.treeIndicatorPainter;
            this.treeLineColor = t.treeLineColor;
            this.treeLinePainter = t.treeLinePainter;
            this.scrollbarPainter = t.scrollbarPainter;
        }

        /** Sets a surface by GCSS type. Use "panel" for opt-in panel backgrounds. Null clears it. */
        public Builder surfacePainter(String type, CustomPainter painter) {
            UiNode.requireIdentifier(type);
            if (painter == null) surfaces.remove(type);
            else surfaces.put(type, painter);
            return this;
        }

        /** Sets the final decoration above the control and its children. Null clears it. */
        public Builder overlayPainter(String type, CustomPainter painter) {
            UiNode.requireIdentifier(type);
            if (painter == null) overlays.remove(type);
            else overlays.put(type, painter);
            return this;
        }

        /** Sets a painter for all instances of type::part(name). Null restores built-in painting. */
        public Builder partPainter(String type, String name, CustomPainter painter) {
            UiNode.requireIdentifier(type);
            UiNode.requireIdentifier(name);
            if (painter != null) parts.computeIfAbsent(type, ignored -> new HashMap<>()).put(name, painter);
            else {
                Map<String, CustomPainter> painters = parts.get(type);
                if (painters != null) {
                    painters.remove(name);
                    if (painters.isEmpty()) parts.remove(type);
                }
            }
            return this;
        }

        public Builder textColor(int argb) { this.textColor = argb; return this; }
        /** Sets the editor default below explicit text styles. Pass null to follow the theme text color. */
        public Builder inputTextColor(Integer argb) { this.inputTextColor = argb; return this; }
        public Builder textShadow(boolean shadow) { this.textShadow = shadow; return this; }
        /** Pass null to follow the theme text color. */
        public Builder disabledTextColor(Integer argb) { this.disabledTextColor = argb; return this; }
        /** Pass null to follow the theme text color. */
        public Builder focusOutlineColor(Integer argb) { this.focusOutlineColor = argb; return this; }
        public Builder buttonBackground(int argb) { this.buttonBackground = argb; return this; }
        public Builder buttonHoverBackground(int argb) { this.buttonHoverBackground = argb; return this; }
        public Builder buttonPressedBackground(int argb) { this.buttonPressedBackground = argb; return this; }
        public Builder buttonDisabledBackground(int argb) { this.buttonDisabledBackground = argb; return this; }
        public Builder accentColor(int argb) { this.accentColor = argb; return this; }
        public Builder controlBackground(int argb) { this.controlBackground = argb; return this; }
        /** Pass null to follow the control background, or text color if the background is transparent. */
        public Builder dropdownHighlightedTextColor(Integer argb) {
            this.dropdownHighlightedTextColor = argb;
            return this;
        }
        public Builder controlBorder(int argb) { this.controlBorder = argb; return this; }
        public Builder controlFocusedBorder(int argb) { this.controlFocusedBorder = argb; return this; }
        /** Pass null to follow the theme text color. */
        public Builder placeholderColor(Integer argb) { this.placeholderColor = argb; return this; }
        public Builder invalidBorderColor(int argb) { this.invalidBorderColor = argb; return this; }
        public Builder scrollbarTrack(int argb) { this.scrollbarTrack = argb; return this; }
        public Builder scrollbarThumb(int argb) { this.scrollbarThumb = argb; return this; }
        /** Replaces all layout, clipping and hit-testing settings. */
        public Builder metrics(UiMetrics metrics) {
            this.metrics = Objects.requireNonNull(metrics, "metrics");
            return this;
        }

        /** Edits a copy of the current metrics, preserving any settings left untouched. */
        public Builder metrics(Consumer<UiMetrics.Builder> editor) {
            UiMetrics.Builder builder = metrics.toBuilder();
            editor.accept(builder);
            return metrics(builder.build());
        }

        public Builder textFieldPainter(CustomPainter painter) { this.textFieldPainter = painter; return this; }
        public Builder textAreaPainter(CustomPainter painter) { this.textAreaPainter = painter; return this; }
        public Builder dropdownOptionPainter(Dropdown.OptionPainter painter) { this.dropdownOptionPainter = painter; return this; }
        public Builder tabPainter(Tabs.TabPainter painter) { this.tabPainter = painter; return this; }
        /** Pass {@code null} to restore the built-in chevrons and button backgrounds. */
        public Builder tabArrowPainter(Tabs.ArrowPainter painter) { this.tabArrowPainter = painter; return this; }
        public Builder treeRowPainter(Tree.RowPainter painter) { this.treeRowPainter = painter; return this; }
        public Builder treeIndicatorPainter(Tree.IndicatorPainter painter) { this.treeIndicatorPainter = painter; return this; }
        /** Pass null to follow the theme text color at 20% of its alpha. */
        public Builder treeLineColor(Integer argb) { this.treeLineColor = argb; return this; }
        public Builder treeLinePainter(Tree.LinePainter painter) { this.treeLinePainter = painter; return this; }
        public Builder scrollbarPainter(ScrollbarPainter painter) { this.scrollbarPainter = painter; return this; }

        public UiTheme build() { return new UiTheme(this); }
    }
}
