package dev.aika.guil.ui;

/** Immutable theme providing default colors and optional control painters. */
public final class UiTheme {
    public static final UiTheme DEFAULT = builder().build();

    private final int textColor;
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
    private final int scrollbarTrack;
    private final int scrollbarThumb;
    private final CustomPainter buttonPainter;
    private final CustomPainter checkboxPainter;
    private final CustomPainter sliderPainter;
    private final CustomPainter textFieldPainter;
    private final CustomPainter panelPainter;
    private final ScrollbarPainter scrollbarPainter;

    private UiTheme(Builder b) {
        this.textColor = b.textColor;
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
        this.scrollbarTrack = b.scrollbarTrack;
        this.scrollbarThumb = b.scrollbarThumb;
        this.buttonPainter = b.buttonPainter;
        this.checkboxPainter = b.checkboxPainter;
        this.sliderPainter = b.sliderPainter;
        this.textFieldPainter = b.textFieldPainter;
        this.panelPainter = b.panelPainter;
        this.scrollbarPainter = b.scrollbarPainter;
    }

    public static Builder builder() { return new Builder(); }
    public Builder toBuilder() { return new Builder(this); }

    public int textColor() { return textColor; }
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
    public int scrollbarTrack() { return scrollbarTrack; }
    public int scrollbarThumb() { return scrollbarThumb; }
    public CustomPainter buttonPainter() { return buttonPainter; }
    public CustomPainter checkboxPainter() { return checkboxPainter; }
    public CustomPainter sliderPainter() { return sliderPainter; }
    public CustomPainter textFieldPainter() { return textFieldPainter; }
    /** Optional painter for opt-in panel backgrounds. A {@code null} value keeps style backgrounds and borders. */
    public CustomPainter panelPainter() { return panelPainter; }
    /** Optional painter for {@link ScrollView} scrollbars. A {@code null} value uses track and thumb colors. */
    public ScrollbarPainter scrollbarPainter() { return scrollbarPainter; }

    public static final class Builder {
        private int textColor = 0xFFFFFFFF;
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
        private int scrollbarTrack = 0x441A2029;
        private int scrollbarThumb = 0xAA6A7A8E;
        private CustomPainter buttonPainter;
        private CustomPainter checkboxPainter;
        private CustomPainter sliderPainter;
        private CustomPainter textFieldPainter;
        private CustomPainter panelPainter;
        private ScrollbarPainter scrollbarPainter;

        public Builder() { }

        private Builder(UiTheme t) {
            this.textColor = t.textColor;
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
            this.scrollbarTrack = t.scrollbarTrack;
            this.scrollbarThumb = t.scrollbarThumb;
            this.buttonPainter = t.buttonPainter;
            this.checkboxPainter = t.checkboxPainter;
            this.sliderPainter = t.sliderPainter;
            this.textFieldPainter = t.textFieldPainter;
            this.panelPainter = t.panelPainter;
            this.scrollbarPainter = t.scrollbarPainter;
        }

        public Builder textColor(int argb) { this.textColor = argb; return this; }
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
        public Builder scrollbarTrack(int argb) { this.scrollbarTrack = argb; return this; }
        public Builder scrollbarThumb(int argb) { this.scrollbarThumb = argb; return this; }
        public Builder buttonPainter(CustomPainter painter) { this.buttonPainter = painter; return this; }
        public Builder checkboxPainter(CustomPainter painter) { this.checkboxPainter = painter; return this; }
        public Builder sliderPainter(CustomPainter painter) { this.sliderPainter = painter; return this; }
        public Builder textFieldPainter(CustomPainter painter) { this.textFieldPainter = painter; return this; }
        public Builder panelPainter(CustomPainter painter) { this.panelPainter = painter; return this; }
        public Builder scrollbarPainter(ScrollbarPainter painter) { this.scrollbarPainter = painter; return this; }

        public UiTheme build() { return new UiTheme(this); }
    }
}
