package dev.aika.guil.ui;

import dev.aika.guil.Node;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * A retained header button with a collapsible content area.
 *
 * <p>The content node stays mounted in both states. While collapsed the content area is excluded
 * from layout, hit testing and focus traversal, so its state survives toggling. The header is a
 * regular {@link Button}, so it inherits primary-pointer activation, keyboard
 * {@link UiKey#ENTER}/{@link UiKey#SPACE}, focus handling, feedback and themed painting. A textual
 * indicator, when styled, points toward the inline end when collapsed and down when expanded. The default state
 * is collapsed.</p>
 */
public final class Collapsible extends FluentNode<Collapsible> {
    @Override
    Collapsible self() { return this; }

    @Override String defaultStyleType() { return "collapsible"; }

    private record Parts(Button header, UiNode contentArea, IndicatorButton.Slot indicator) { }

    private final Button header;
    private final UiNode contentArea;
    private final TextNode indicator;
    private boolean expanded;
    private State<Boolean> boundState;
    private Consumer<Boolean> onChange;

    Collapsible(String label, UiNode content) {
        this(RichText.plain(label), content);
    }

    Collapsible(TextContent label, UiNode content) {
        this(createParts(label, content));
    }

    private Collapsible(Parts parts) {
        super(Node.column(parts.header.layout, parts.contentArea.layout),
            List.of(parts.header, parts.contentArea), false);
        this.header = parts.header;
        this.contentArea = parts.contentArea;
        this.indicator = parts.indicator.glyph;
        header.partOf(this, "header");
        parts.indicator.partOf(this, "indicator");
        contentArea.partOf(this, "content");
        header.internalAction(this::toggle);
        applyExpanded(false);
    }

    private static Parts createParts(TextContent label, UiNode content) {
        Objects.requireNonNull(content, "content must not be null");
        IndicatorButton.Slot indicator = new IndicatorButton.Slot("▸");
        UiNode title = Labels.create(label);
        Button header = new Button(new Node[]{indicator.layout, title.layout}, List.of(indicator, title), title, false);
        UiNode contentArea = new UiNode(Node.column(content.layout), List.of(content), false);
        return new Parts(header, contentArea, indicator);
    }

    public Collapsible label(String label) { return label(RichText.plain(label)); }

    public Collapsible label(TextContent label) {
        header.label(label);
        return this;
    }

    public <T> Collapsible label(ReadOnlyState<T> state, Function<? super T, String> formatter) {
        return labelContent(state, Labels.plain(formatter));
    }

    /** Binds a rich or native label, replacing the previous binding for this label. */
    public <T> Collapsible labelContent(ReadOnlyState<T> state, Function<? super T, ? extends TextContent> formatter) {
        Objects.requireNonNull(formatter, "formatter must not be null");
        bindReplacing("label", state, value -> label(formatter.apply(value)));
        return this;
    }

    /** Whether the content area is currently shown. Defaults to {@code false}. */
    public boolean expanded() { return expanded; }

    /** Shows or hides the content area without notifying {@link #onChange(Consumer)}. */
    public Collapsible expanded(boolean expanded) {
        checkMutation();
        if (this.expanded == expanded) return this;
        applyExpanded(expanded);
        return this;
    }

    /** Two-way binding to the expanded state. */
    public Collapsible expanded(State<Boolean> state) {
        Objects.requireNonNull(state, "state must not be null");
        bindReplacing("expanded", state, value -> expanded(Boolean.TRUE.equals(value)));
        this.boundState = state;
        return this;
    }

    /** Called only when the user expands or collapses the panel by pointer or keyboard. */
    public Collapsible onChange(Consumer<Boolean> listener) {
        Objects.requireNonNull(listener, "listener must not be null");
        checkMutation();
        this.onChange = listener;
        return this;
    }

    public Collapsible disabled(boolean disabled) {
        setDisabled(disabled);
        header.disabled(disabled);
        return this;
    }

    public Collapsible disabled(ReadOnlyState<Boolean> state) {
        bindDisabled(state);
        header.disabled(state);
        return this;
    }

    public boolean disabled() { return disabled; }

    private String indicatorText() { return expanded ? "▾" : header.isRtl() ? "◂" : "▸"; }

    @Override void onMount(UiRuntime owner) { indicator.text(indicatorText()); }

    @Override void onAfterLayout() {
        // An ancestor can change direction while the header remains mounted.
        if (!indicator.text().equals(indicatorText())) runtime.afterGeometry(this);
    }

    @Override void onGeometryReady() { indicator.text(indicatorText()); }

    private void applyExpanded(boolean value) {
        expanded = value;
        attribute("open", value ? "" : null);
        attribute("aria-expanded", Boolean.toString(value));
        indicator.text(indicatorText());
        contentArea.visible(value);
    }

    private void toggle() {
        if (disabled) return;
        boolean next = !expanded;
        applyExpanded(next);
        if (boundState != null) boundState.set(next);
        if (onChange != null) onChange.accept(next);
    }

    @Override
    public Collapsible style(Consumer<UiStyle.Builder> editor) {
        super.style(editor);
        applyHeaderFocusStyle();
        return this;
    }

    @Override
    public Collapsible style(UiStyle style) {
        super.style(style);
        applyHeaderFocusStyle();
        return this;
    }

    private void applyHeaderFocusStyle() {
        Integer focus = style.focusOutlineColor();
        if (!Objects.equals(header.style().focusOutlineColor(), focus)) {
            header.defaultStyle(builder -> builder.focusOutlineColor(focus));
        }
    }
}
