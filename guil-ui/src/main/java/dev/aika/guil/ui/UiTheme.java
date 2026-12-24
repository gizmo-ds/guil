package dev.aika.guil.ui;

import java.util.Objects;
import java.util.function.Consumer;

/** Optional host colors, painters and geometry. The default theme provides no control skin. */
public final class UiTheme {
    public static final UiTheme DEFAULT = builder().build();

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
    private final CustomPainter buttonPainter;
    private final CustomPainter checkboxPainter;
    private final CustomPainter switchPainter;
    private final CustomPainter switchTrackPainter;
    private final CustomPainter switchThumbPainter;
    private final CustomPainter sliderPainter;
    private final CustomPainter textFieldPainter;
    private final CustomPainter textFieldSurfacePainter;
    private final CustomPainter textAreaPainter;
    private final CustomPainter textAreaSurfacePainter;
    private final CustomPainter progressBarPainter;
    private final CustomPainter dropdownButtonPainter;
    private final CustomPainter dropdownMenuPainter;
    private final Dropdown.OptionPainter dropdownOptionPainter;
    private final Tabs.TabPainter tabPainter;
    private final Tabs.ArrowPainter tabArrowPainter;
    private final Tree.RowPainter treeRowPainter;
    private final Tree.IndicatorPainter treeIndicatorPainter;
    private final Integer treeLineColor;
    private final Tree.LinePainter treeLinePainter;
    private final CustomPainter dropdownArrowPainter;
    private final CustomPainter cycleIndicatorPainter;
    private final CustomPainter panelPainter;
    private final ScrollbarPainter scrollbarPainter;

    private UiTheme(Builder b) {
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
        this.buttonPainter = b.buttonPainter;
        this.checkboxPainter = b.checkboxPainter;
        this.switchPainter = b.switchPainter;
        this.switchTrackPainter = b.switchTrackPainter;
        this.switchThumbPainter = b.switchThumbPainter;
        this.sliderPainter = b.sliderPainter;
        this.textFieldPainter = b.textFieldPainter;
        this.textFieldSurfacePainter = b.textFieldSurfacePainter;
        this.textAreaPainter = b.textAreaPainter;
        this.textAreaSurfacePainter = b.textAreaSurfacePainter;
        this.progressBarPainter = b.progressBarPainter;
        this.dropdownButtonPainter = b.dropdownButtonPainter;
        this.dropdownMenuPainter = b.dropdownMenuPainter;
        this.dropdownOptionPainter = b.dropdownOptionPainter;
        this.tabPainter = b.tabPainter;
        this.tabArrowPainter = b.tabArrowPainter;
        this.treeRowPainter = b.treeRowPainter;
        this.treeIndicatorPainter = b.treeIndicatorPainter;
        this.treeLineColor = b.treeLineColor;
        this.treeLinePainter = b.treeLinePainter;
        this.dropdownArrowPainter = b.dropdownArrowPainter;
        this.cycleIndicatorPainter = b.cycleIndicatorPainter;
        this.panelPainter = b.panelPainter;
        this.scrollbarPainter = b.scrollbarPainter;
    }

    public static Builder builder() { return new Builder(); }
    public Builder toBuilder() { return new Builder(this); }

    public UiMetrics metrics() { return metrics; }

    boolean layoutDiffers(UiTheme other) {
        return !metrics.equals(other.metrics)
            || (textAreaPainter == null) != (other.textAreaPainter == null)
            || (dropdownArrowPainter == null) != (other.dropdownArrowPainter == null)
            || (cycleIndicatorPainter == null) != (other.cycleIndicatorPainter == null);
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
    public CustomPainter buttonPainter() { return buttonPainter; }
    public CustomPainter checkboxPainter() { return checkboxPainter; }
    public CustomPainter switchPainter() { return switchPainter; }
    public CustomPainter switchTrackPainter() { return switchTrackPainter; }
    public CustomPainter switchThumbPainter() { return switchThumbPainter; }
    public CustomPainter sliderPainter() { return sliderPainter; }
    /** Optional full replacement for {@link TextField} rendering, including editor content. */
    public CustomPainter textFieldPainter() { return textFieldPainter; }
    /** Optional background and border painter beneath the built-in {@link TextField} content. */
    public CustomPainter textFieldSurfacePainter() { return textFieldSurfacePainter; }
    /** Optional full replacement for {@link TextArea} rendering, including editor content. */
    public CustomPainter textAreaPainter() { return textAreaPainter; }
    /** Optional background and border painter beneath the built-in {@link TextArea} content. */
    public CustomPainter textAreaSurfacePainter() { return textAreaSurfacePainter; }
    /** Optional track and fill painter for {@link ProgressBar}. */
    public CustomPainter progressBarPainter() { return progressBarPainter; }
    /** Optional surface painter for a {@link Dropdown} trigger. Defaults to {@link #buttonPainter()}. */
    public CustomPainter dropdownButtonPainter() { return dropdownButtonPainter; }
    /** Optional background painter for the open {@link Dropdown} menu, drawn beneath its options. */
    public CustomPainter dropdownMenuPainter() { return dropdownMenuPainter; }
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
    public CustomPainter dropdownArrowPainter() { return dropdownArrowPainter; }
    public CustomPainter cycleIndicatorPainter() { return cycleIndicatorPainter; }
    /** Optional painter for opt-in panel backgrounds. A {@code null} value keeps style backgrounds and borders. */
    public CustomPainter panelPainter() { return panelPainter; }
    /** Optional painter for {@link ScrollView} and {@link TextArea} scrollbars. Null uses track and thumb colors. */
    public ScrollbarPainter scrollbarPainter() { return scrollbarPainter; }

    public static final class Builder {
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
        private CustomPainter buttonPainter;
        private CustomPainter checkboxPainter;
        private CustomPainter switchPainter;
        private CustomPainter switchTrackPainter;
        private CustomPainter switchThumbPainter;
        private CustomPainter sliderPainter;
        private CustomPainter textFieldPainter;
        private CustomPainter textFieldSurfacePainter;
        private CustomPainter textAreaPainter;
        private CustomPainter textAreaSurfacePainter;
        private CustomPainter progressBarPainter;
        private CustomPainter dropdownButtonPainter;
        private CustomPainter dropdownMenuPainter;
        private Dropdown.OptionPainter dropdownOptionPainter;
        private Tabs.TabPainter tabPainter;
        private Tabs.ArrowPainter tabArrowPainter;
        private Tree.RowPainter treeRowPainter;
        private Tree.IndicatorPainter treeIndicatorPainter;
        private Integer treeLineColor;
        private Tree.LinePainter treeLinePainter;
        private CustomPainter dropdownArrowPainter;
        private CustomPainter cycleIndicatorPainter;
        private CustomPainter panelPainter;
        private ScrollbarPainter scrollbarPainter;

        public Builder() { }

        private Builder(UiTheme t) {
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
            this.buttonPainter = t.buttonPainter;
            this.checkboxPainter = t.checkboxPainter;
            this.switchPainter = t.switchPainter;
            this.switchTrackPainter = t.switchTrackPainter;
            this.switchThumbPainter = t.switchThumbPainter;
            this.sliderPainter = t.sliderPainter;
            this.textFieldPainter = t.textFieldPainter;
            this.textFieldSurfacePainter = t.textFieldSurfacePainter;
            this.textAreaPainter = t.textAreaPainter;
            this.textAreaSurfacePainter = t.textAreaSurfacePainter;
            this.progressBarPainter = t.progressBarPainter;
            this.dropdownButtonPainter = t.dropdownButtonPainter;
            this.dropdownMenuPainter = t.dropdownMenuPainter;
            this.dropdownOptionPainter = t.dropdownOptionPainter;
            this.tabPainter = t.tabPainter;
            this.tabArrowPainter = t.tabArrowPainter;
            this.treeRowPainter = t.treeRowPainter;
            this.treeIndicatorPainter = t.treeIndicatorPainter;
            this.treeLineColor = t.treeLineColor;
            this.treeLinePainter = t.treeLinePainter;
            this.dropdownArrowPainter = t.dropdownArrowPainter;
            this.cycleIndicatorPainter = t.cycleIndicatorPainter;
            this.panelPainter = t.panelPainter;
            this.scrollbarPainter = t.scrollbarPainter;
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

        public Builder buttonPainter(CustomPainter painter) { this.buttonPainter = painter; return this; }
        public Builder checkboxPainter(CustomPainter painter) { this.checkboxPainter = painter; return this; }
        public Builder switchPainter(CustomPainter painter) { this.switchPainter = painter; return this; }
        /** Draws above the switch track background and below its label and thumb. */
        public Builder switchTrackPainter(CustomPainter painter) { this.switchTrackPainter = painter; return this; }
        /** Draws an icon or other content over the moving switch thumb. */
        public Builder switchThumbPainter(CustomPainter painter) { this.switchThumbPainter = painter; return this; }
        public Builder sliderPainter(CustomPainter painter) { this.sliderPainter = painter; return this; }
        public Builder textFieldPainter(CustomPainter painter) { this.textFieldPainter = painter; return this; }
        /** Replaces the field background and border when neither the field nor the theme supplies a full painter. */
        public Builder textFieldSurfacePainter(CustomPainter painter) { this.textFieldSurfacePainter = painter; return this; }
        public Builder textAreaPainter(CustomPainter painter) { this.textAreaPainter = painter; return this; }
        /** Replaces the area background and border when neither the editor nor the theme supplies a full painter. */
        public Builder textAreaSurfacePainter(CustomPainter painter) { this.textAreaSurfacePainter = painter; return this; }
        public Builder progressBarPainter(CustomPainter painter) { this.progressBarPainter = painter; return this; }
        public Builder dropdownButtonPainter(CustomPainter painter) { this.dropdownButtonPainter = painter; return this; }
        public Builder dropdownMenuPainter(CustomPainter painter) { this.dropdownMenuPainter = painter; return this; }
        public Builder dropdownOptionPainter(Dropdown.OptionPainter painter) { this.dropdownOptionPainter = painter; return this; }
        public Builder tabPainter(Tabs.TabPainter painter) { this.tabPainter = painter; return this; }
        /** Pass {@code null} to restore the built-in chevrons and button backgrounds. */
        public Builder tabArrowPainter(Tabs.ArrowPainter painter) { this.tabArrowPainter = painter; return this; }
        public Builder treeRowPainter(Tree.RowPainter painter) { this.treeRowPainter = painter; return this; }
        public Builder treeIndicatorPainter(Tree.IndicatorPainter painter) { this.treeIndicatorPainter = painter; return this; }
        /** Pass null to follow the theme text color at 20% of its alpha. */
        public Builder treeLineColor(Integer argb) { this.treeLineColor = argb; return this; }
        public Builder treeLinePainter(Tree.LinePainter painter) { this.treeLinePainter = painter; return this; }
        /** Replaces the default glyph. The clipped context describes the slot and its owning button. */
        public Builder dropdownArrowPainter(CustomPainter painter) {
            this.dropdownArrowPainter = painter;
            return this;
        }
        /** Replaces the default glyph. The clipped context describes the slot and its owning button. */
        public Builder cycleIndicatorPainter(CustomPainter painter) {
            this.cycleIndicatorPainter = painter;
            return this;
        }
        public Builder panelPainter(CustomPainter painter) { this.panelPainter = painter; return this; }
        public Builder scrollbarPainter(ScrollbarPainter painter) { this.scrollbarPainter = painter; return this; }

        public UiTheme build() { return new UiTheme(this); }
    }
}
