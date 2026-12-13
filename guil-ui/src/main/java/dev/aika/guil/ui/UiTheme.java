package dev.aika.guil.ui;

/** Immutable theme providing default colors and optional control painters. */
public final class UiTheme {
    public static final UiTheme DEFAULT = builder().build();

    private final int textColor;
    private final Integer inputTextColor;
    private final boolean textShadow;
    private final int disabledTextColor;
    private final int focusOutlineColor;
    private final int buttonBackground;
    private final int buttonHoverBackground;
    private final int buttonPressedBackground;
    private final int buttonDisabledBackground;
    private final int accentColor;
    private final int controlBackground;
    private final int controlBorder;
    private final int controlFocusedBorder;
    private final int placeholderColor;
    private final int invalidBorderColor;
    private final int scrollbarTrack;
    private final int scrollbarThumb;
    private final int scrollbarThickness;
    private final CustomPainter buttonPainter;
    private final CustomPainter checkboxPainter;
    private final CustomPainter sliderPainter;
    private final CustomPainter textFieldPainter;
    private final CustomPainter textFieldSurfacePainter;
    private final CustomPainter textAreaPainter;
    private final CustomPainter progressBarPainter;
    private final CustomPainter dropdownButtonPainter;
    private final CustomPainter dropdownMenuPainter;
    private final Dropdown.OptionPainter dropdownOptionPainter;
    private final Tabs.TabPainter tabPainter;
    private final Tabs.ArrowPainter tabArrowPainter;
    private final int tabGap;
    private final int dropdownArrowWidth;
    private final CustomPainter dropdownArrowPainter;
    private final int cycleIndicatorWidth;
    private final CustomPainter cycleIndicatorPainter;
    private final int tabPaddingVertical;
    private final int tabPaddingHorizontal;
    private final int tabContentGap;
    private final int tabIconSize;
    private final int tabIconGap;
    private final int tabArrowWidth;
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
        this.controlBorder = b.controlBorder;
        this.controlFocusedBorder = b.controlFocusedBorder;
        this.placeholderColor = b.placeholderColor;
        this.invalidBorderColor = b.invalidBorderColor;
        this.scrollbarTrack = b.scrollbarTrack;
        this.scrollbarThumb = b.scrollbarThumb;
        this.scrollbarThickness = b.scrollbarThickness;
        this.buttonPainter = b.buttonPainter;
        this.checkboxPainter = b.checkboxPainter;
        this.sliderPainter = b.sliderPainter;
        this.textFieldPainter = b.textFieldPainter;
        this.textFieldSurfacePainter = b.textFieldSurfacePainter;
        this.textAreaPainter = b.textAreaPainter;
        this.progressBarPainter = b.progressBarPainter;
        this.dropdownButtonPainter = b.dropdownButtonPainter;
        this.dropdownMenuPainter = b.dropdownMenuPainter;
        this.dropdownOptionPainter = b.dropdownOptionPainter;
        this.tabPainter = b.tabPainter;
        this.tabArrowPainter = b.tabArrowPainter;
        this.tabGap = b.tabGap;
        this.dropdownArrowWidth = b.dropdownArrowWidth;
        this.dropdownArrowPainter = b.dropdownArrowPainter;
        this.cycleIndicatorWidth = b.cycleIndicatorWidth;
        this.cycleIndicatorPainter = b.cycleIndicatorPainter;
        this.tabPaddingVertical = b.tabPaddingVertical;
        this.tabPaddingHorizontal = b.tabPaddingHorizontal;
        this.tabContentGap = b.tabContentGap;
        this.tabIconSize = b.tabIconSize;
        this.tabIconGap = b.tabIconGap;
        this.tabArrowWidth = b.tabArrowWidth;
        this.panelPainter = b.panelPainter;
        this.scrollbarPainter = b.scrollbarPainter;
    }

    public static Builder builder() { return new Builder(); }
    public Builder toBuilder() { return new Builder(this); }

    public int textColor() { return textColor; }
    /** Default text and caret color for text and number editors. Falls back to {@link #textColor()}. */
    public int inputTextColor() { return inputTextColor != null ? inputTextColor : textColor; }
    public boolean textShadow() { return textShadow; }
    public int disabledTextColor() { return disabledTextColor; }
    public int focusOutlineColor() { return focusOutlineColor; }
    public int buttonBackground() { return buttonBackground; }
    public int buttonHoverBackground() { return buttonHoverBackground; }
    public int buttonPressedBackground() { return buttonPressedBackground; }
    public int buttonDisabledBackground() { return buttonDisabledBackground; }
    public int accentColor() { return accentColor; }
    public int controlBackground() { return controlBackground; }
    public int controlBorder() { return controlBorder; }
    public int controlFocusedBorder() { return controlFocusedBorder; }
    public int placeholderColor() { return placeholderColor; }
    public int invalidBorderColor() { return invalidBorderColor; }
    public int scrollbarTrack() { return scrollbarTrack; }
    public int scrollbarThumb() { return scrollbarThumb; }
    /** Width of vertical tracks and height of horizontal tracks in logical pixels. */
    public int scrollbarThickness() { return scrollbarThickness; }
    public CustomPainter buttonPainter() { return buttonPainter; }
    public CustomPainter checkboxPainter() { return checkboxPainter; }
    public CustomPainter sliderPainter() { return sliderPainter; }
    /** Optional full replacement for {@link TextField} rendering, including editor content. */
    public CustomPainter textFieldPainter() { return textFieldPainter; }
    /** Optional background and border painter beneath the built-in {@link TextField} content. */
    public CustomPainter textFieldSurfacePainter() { return textFieldSurfacePainter; }
    /** Optional background and border painter for {@link TextArea}, drawn beneath the editor content. */
    public CustomPainter textAreaPainter() { return textAreaPainter; }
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
    public int tabGap() { return tabGap; }
    public int dropdownArrowWidth() { return dropdownArrowWidth; }
    public CustomPainter dropdownArrowPainter() { return dropdownArrowPainter; }
    public int cycleIndicatorWidth() { return cycleIndicatorWidth; }
    public CustomPainter cycleIndicatorPainter() { return cycleIndicatorPainter; }
    public int tabPaddingVertical() { return tabPaddingVertical; }
    public int tabPaddingHorizontal() { return tabPaddingHorizontal; }
    public int tabContentGap() { return tabContentGap; }
    public int tabIconSize() { return tabIconSize; }
    public int tabIconGap() { return tabIconGap; }
    /** Preferred width of each overflow arrow button in logical pixels. */
    public int tabArrowWidth() { return tabArrowWidth; }
    /** Optional painter for opt-in panel backgrounds. A {@code null} value keeps style backgrounds and borders. */
    public CustomPainter panelPainter() { return panelPainter; }
    /** Optional painter for {@link ScrollView} scrollbars. A {@code null} value uses track and thumb colors. */
    public ScrollbarPainter scrollbarPainter() { return scrollbarPainter; }

    public static final class Builder {
        private int textColor = 0xFFFFFFFF;
        private Integer inputTextColor;
        private boolean textShadow;
        private int disabledTextColor = 0xFFB7C0CA;
        private int focusOutlineColor = 0xFFFFD166;
        private int buttonBackground = 0xFF3C4654;
        private int buttonHoverBackground = 0xFF4B5D73;
        private int buttonPressedBackground = 0xFF263647;
        private int buttonDisabledBackground = 0xFF37404A;
        private int accentColor = 0xFF5B9BD5;
        private int controlBackground = 0xFF242B35;
        private int controlBorder = 0xFF526072;
        private int controlFocusedBorder = 0xFFFFD166;
        private int placeholderColor = 0xFF8C97A6;
        private int invalidBorderColor = 0xFFE05252;
        private int scrollbarTrack = 0x441A2029;
        private int scrollbarThumb = 0xAA6A7A8E;
        private int scrollbarThickness = 4;
        private CustomPainter buttonPainter;
        private CustomPainter checkboxPainter;
        private CustomPainter sliderPainter;
        private CustomPainter textFieldPainter;
        private CustomPainter textFieldSurfacePainter;
        private CustomPainter textAreaPainter;
        private CustomPainter progressBarPainter;
        private CustomPainter dropdownButtonPainter;
        private CustomPainter dropdownMenuPainter;
        private Dropdown.OptionPainter dropdownOptionPainter;
        private Tabs.TabPainter tabPainter;
        private Tabs.ArrowPainter tabArrowPainter;
        private int tabGap = 2;
        private int dropdownArrowWidth = -1;
        private CustomPainter dropdownArrowPainter;
        private int cycleIndicatorWidth = -1;
        private CustomPainter cycleIndicatorPainter;
        private int tabPaddingVertical = 6;
        private int tabPaddingHorizontal = 10;
        private int tabContentGap = 6;
        private int tabIconSize = 12;
        private int tabIconGap = 4;
        private int tabArrowWidth = 16;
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
            this.controlBorder = t.controlBorder;
            this.controlFocusedBorder = t.controlFocusedBorder;
            this.placeholderColor = t.placeholderColor;
            this.invalidBorderColor = t.invalidBorderColor;
            this.scrollbarTrack = t.scrollbarTrack;
            this.scrollbarThumb = t.scrollbarThumb;
            this.scrollbarThickness = t.scrollbarThickness;
            this.buttonPainter = t.buttonPainter;
            this.checkboxPainter = t.checkboxPainter;
            this.sliderPainter = t.sliderPainter;
            this.textFieldPainter = t.textFieldPainter;
            this.textFieldSurfacePainter = t.textFieldSurfacePainter;
            this.textAreaPainter = t.textAreaPainter;
            this.progressBarPainter = t.progressBarPainter;
            this.dropdownButtonPainter = t.dropdownButtonPainter;
            this.dropdownMenuPainter = t.dropdownMenuPainter;
            this.dropdownOptionPainter = t.dropdownOptionPainter;
            this.tabPainter = t.tabPainter;
            this.tabArrowPainter = t.tabArrowPainter;
            this.tabGap = t.tabGap;
            this.dropdownArrowWidth = t.dropdownArrowWidth;
            this.dropdownArrowPainter = t.dropdownArrowPainter;
            this.cycleIndicatorWidth = t.cycleIndicatorWidth;
            this.cycleIndicatorPainter = t.cycleIndicatorPainter;
            this.tabPaddingVertical = t.tabPaddingVertical;
            this.tabPaddingHorizontal = t.tabPaddingHorizontal;
            this.tabContentGap = t.tabContentGap;
            this.tabIconSize = t.tabIconSize;
            this.tabIconGap = t.tabIconGap;
            this.tabArrowWidth = t.tabArrowWidth;
            this.panelPainter = t.panelPainter;
            this.scrollbarPainter = t.scrollbarPainter;
        }

        public Builder textColor(int argb) { this.textColor = argb; return this; }
        /** Sets the editor default below explicit text styles. Pass null to follow the theme text color. */
        public Builder inputTextColor(Integer argb) { this.inputTextColor = argb; return this; }
        public Builder textShadow(boolean shadow) { this.textShadow = shadow; return this; }
        public Builder disabledTextColor(int argb) { this.disabledTextColor = argb; return this; }
        public Builder focusOutlineColor(int argb) { this.focusOutlineColor = argb; return this; }
        public Builder buttonBackground(int argb) { this.buttonBackground = argb; return this; }
        public Builder buttonHoverBackground(int argb) { this.buttonHoverBackground = argb; return this; }
        public Builder buttonPressedBackground(int argb) { this.buttonPressedBackground = argb; return this; }
        public Builder buttonDisabledBackground(int argb) { this.buttonDisabledBackground = argb; return this; }
        public Builder accentColor(int argb) { this.accentColor = argb; return this; }
        public Builder controlBackground(int argb) { this.controlBackground = argb; return this; }
        public Builder controlBorder(int argb) { this.controlBorder = argb; return this; }
        public Builder controlFocusedBorder(int argb) { this.controlFocusedBorder = argb; return this; }
        public Builder placeholderColor(int argb) { this.placeholderColor = argb; return this; }
        public Builder invalidBorderColor(int argb) { this.invalidBorderColor = argb; return this; }
        public Builder scrollbarTrack(int argb) { this.scrollbarTrack = argb; return this; }
        public Builder scrollbarThumb(int argb) { this.scrollbarThumb = argb; return this; }
        /** Sets a positive thickness (default 4). Use {@link ScrollView#showScrollbar} to hide tracks. */
        public Builder scrollbarThickness(int pixels) {
            if (pixels <= 0) throw new IllegalArgumentException("scrollbarThickness must be positive");
            this.scrollbarThickness = pixels;
            return this;
        }
        public Builder buttonPainter(CustomPainter painter) { this.buttonPainter = painter; return this; }
        public Builder checkboxPainter(CustomPainter painter) { this.checkboxPainter = painter; return this; }
        public Builder sliderPainter(CustomPainter painter) { this.sliderPainter = painter; return this; }
        public Builder textFieldPainter(CustomPainter painter) { this.textFieldPainter = painter; return this; }
        /** Replaces the field background and border when neither the field nor the theme supplies a full painter. */
        public Builder textFieldSurfacePainter(CustomPainter painter) { this.textFieldSurfacePainter = painter; return this; }
        public Builder textAreaPainter(CustomPainter painter) { this.textAreaPainter = painter; return this; }
        public Builder progressBarPainter(CustomPainter painter) { this.progressBarPainter = painter; return this; }
        public Builder dropdownButtonPainter(CustomPainter painter) { this.dropdownButtonPainter = painter; return this; }
        public Builder dropdownMenuPainter(CustomPainter painter) { this.dropdownMenuPainter = painter; return this; }
        public Builder dropdownOptionPainter(Dropdown.OptionPainter painter) { this.dropdownOptionPainter = painter; return this; }
        public Builder tabPainter(Tabs.TabPainter painter) { this.tabPainter = painter; return this; }
        /** Pass {@code null} to restore the built-in chevrons and button backgrounds. */
        public Builder tabArrowPainter(Tabs.ArrowPainter painter) { this.tabArrowPainter = painter; return this; }
        public Builder tabGap(int pixels) {
            if (pixels < 0) throw new IllegalArgumentException("tabGap must be non-negative");
            this.tabGap = pixels;
            return this;
        }
        /** The slot width in logical pixels. Use -1 for natural width (default) or 0 to hide. */
        public Builder dropdownArrowWidth(int pixels) {
            if (pixels < -1) throw new IllegalArgumentException("dropdownArrowWidth must be -1 or non-negative");
            this.dropdownArrowWidth = pixels;
            return this;
        }
        /** Replaces the default glyph. The clipped context describes the slot and its owning button. */
        public Builder dropdownArrowPainter(CustomPainter painter) {
            this.dropdownArrowPainter = painter;
            return this;
        }
        /** The slot width in logical pixels. Use -1 for natural width (default) or 0 to hide. */
        public Builder cycleIndicatorWidth(int pixels) {
            if (pixels < -1) throw new IllegalArgumentException("cycleIndicatorWidth must be -1 or non-negative");
            this.cycleIndicatorWidth = pixels;
            return this;
        }
        /** Replaces the default glyph. The clipped context describes the slot and its owning button. */
        public Builder cycleIndicatorPainter(CustomPainter painter) {
            this.cycleIndicatorPainter = painter;
            return this;
        }
        /** Padding around each label and its optional icon, in logical pixels. */
        public Builder tabPadding(int vertical, int horizontal) {
            if (vertical < 0 || horizontal < 0) throw new IllegalArgumentException("tabPadding must be non-negative");
            tabPaddingVertical = vertical;
            tabPaddingHorizontal = horizontal;
            return this;
        }
        public Builder tabContentGap(int pixels) {
            if (pixels < 0) throw new IllegalArgumentException("tabContentGap must be non-negative");
            this.tabContentGap = pixels;
            return this;
        }
        public Builder tabIconSize(int pixels) {
            if (pixels < 0) throw new IllegalArgumentException("tabIconSize must be non-negative");
            this.tabIconSize = pixels;
            return this;
        }
        public Builder tabIconGap(int pixels) {
            if (pixels < 0) throw new IllegalArgumentException("tabIconGap must be non-negative");
            this.tabIconGap = pixels;
            return this;
        }
        /** Defaults to 16 logical pixels. Each button occupies at most a quarter of the strip. */
        public Builder tabArrowWidth(int pixels) {
            if (pixels <= 0) throw new IllegalArgumentException("tabArrowWidth must be positive");
            this.tabArrowWidth = pixels;
            return this;
        }
        public Builder panelPainter(CustomPainter painter) { this.panelPainter = painter; return this; }
        public Builder scrollbarPainter(ScrollbarPainter painter) { this.scrollbarPainter = painter; return this; }

        public UiTheme build() { return new UiTheme(this); }
    }
}
