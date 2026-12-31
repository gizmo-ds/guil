package dev.aika.guil.ui;

import dev.aika.guil.Align;
import dev.aika.guil.Layout;
import dev.aika.guil.Length;
import dev.aika.guil.Node;
import dev.aika.guil.Overflow;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * A retained tab strip with one content area per tab.
 *
 * <p>Every tab's content node stays mounted inside a dedicated body node. Only the selected body
 * participates in layout, hit testing and focus traversal; the other bodies keep their children
 * and state while hidden. The body wrapper is what gets hidden, so a caller-authored
 * {@link UiNode#visible(boolean)} or bound visibility on the tab content is preserved.</p>
 *
 * <p>Pointer clicks on a tab label select it only when the pointer is released over the same
 * label it pressed. When the labels overflow, the arrows scroll without changing the selection.
 * Selecting a different tab brings its label into view. When the strip has focus,
 * {@link UiKey#LEFT} and {@link UiKey#RIGHT} move visually left and right with wraparound, while
 * {@link UiKey#HOME} and {@link UiKey#END} jump to the first and last tab. The default selection
 * is the first tab.</p>
 *
 * <p>The {@code indicator} part paints over the selected tab. Give it a negative GCSS {@code z-index}
 * to paint it beneath every tab instead, for example as the filled surface of a segmented control.</p>
 */
public final class Tabs extends FluentNode<Tabs> {
    @Override
    Tabs self() { return this; }

    @Override String defaultStyleType() { return "tabs"; }

    /** Paints one tab's surface beneath its label. Draw within the context's visible bounds. */
    @FunctionalInterface
    public interface TabPainter {
        /** The context's node is the tab strip, and its bounds and interaction flags describe this tab. */
        void paint(PaintContext context, int index, boolean selected);
    }

    /** Paints an entire overflow button, clipped to its visible bounds. */
    @FunctionalInterface
    public interface ArrowPainter {
        /** The node is the Tabs control. The button is disabled at its scroll limit or when Tabs is disabled. */
        void paint(PaintContext context, boolean left);
    }

    /** A retained page with an optional leading icon, painted in a clipped slot with the tab's state. */
    public record Tab(TextContent label, UiNode content, CustomPainter iconPainter) {
        public Tab(String label, UiNode content) { this(RichText.plain(label), content); }
        public Tab(TextContent label, UiNode content) { this(label, content, null); }
        public Tab(String label, UiNode content, CustomPainter iconPainter) {
            this(RichText.plain(label), content, iconPainter);
        }

        public Tab {
            Objects.requireNonNull(label, "label must not be null");
            Objects.requireNonNull(content, "content must not be null");
        }
    }

    private record Parts(Tab[] tabs, HeaderRow headerRow, UiNode contentArea, UiNode[] headers, UiNode[] bodies) { }

    private static final int NONE = -1;
    private static final int SCROLL_LEFT = -2;
    private static final int SCROLL_RIGHT = -3;

    private static final class Header extends UiNode {
        private final int index;

        Header(Node row, List<UiNode> content, int index) {
            super(row.alignItems(Align.CENTER).flexShrink(0), content, false);
            attribute("role", "tab");
            this.index = index;
        }

        @Override Integer backgroundColor(UiTheme theme, UiState state) {
            if (style.backgroundColor() != null) return style.backgroundColor();
            Tabs tabs = (Tabs) partOwner;
            if (tabs.selection == index) return tabs.disabled ? theme.buttonDisabledBackground() : theme.controlBackground();
            return !tabs.disabled && (gcssStates() & GcssData.HOVER) != 0 ? theme.buttonHoverBackground() : null;
        }

        @Override void paintSelf(PaintContext context) {
            if (context.visibleBounds().isEmpty()) return;
            TabPainter painter = context.theme().painter(TabPainter.class);
            if (painter == null) {
                super.paintSelf(context);
                return;
            }
            Tabs tabs = (Tabs) partOwner;
            tabs.tabContext(context, index, context.visibleBounds()).paintClipped(paintClip(), null,
                ctx -> painter.paint(ctx, index, index == tabs.selection), ignored -> super.paintSelf(context));
        }

        @Override void paintOverlay(PaintContext context) {
            Tabs tabs = (Tabs) partOwner;
            if (index != tabs.selection || context.visibleBounds().isEmpty()) return;
            boolean beneath = tabs.indicatorBeneathTabs();
            // While it slides over other tabs, the row paints the indicator and then this outline.
            if (!beneath && tabs.isAnimating()) return;
            if (!beneath) tabs.paintIndicator(context, context.visibleBounds());
            paintFocus(context);
        }

        void paintFocus(PaintContext context) {
            Tabs tabs = (Tabs) partOwner;
            UiTheme theme = context.theme();
            if (runtime.focused() != tabs || tabs.disabled || !tabs.showsIndicator(theme)) return;
            Integer outline = style.focusOutlineColor() != null ? style.focusOutlineColor() : tabs.style.focusOutlineColor();
            int color = outline != null ? outline : theme.focusOutlineColor();
            if ((color >>> 24) != 0) drawOutline(context.canvas(), bounds, visibleBounds, color);
        }
    }

    private static final class Icon extends UiNode {
        Icon() { super(Node.leaf().flexShrink(0), List.of(), false); }

        @Override void paintSelf(PaintContext context) {
            super.paintSelf(context);
            UiRect clip = context.visibleBounds().intersect(parent.visibleBounds);
            if (clip.isEmpty()) return;
            Tabs tabs = (Tabs) partOwner;
            int index = ((Header) parent).index;
            PaintCanvas canvas = context.canvas();
            canvas.pushClip(clip.left(), clip.top(), clip.right(), clip.bottom());
            try {
                tabs.tabs[index].iconPainter().paint(tabs.tabContext(context, index, clip));
            } finally {
                canvas.popClip();
            }
        }
    }

    /** Keep the labels in their original row so both text and hit testing use the same viewport. */
    private static final class HeaderRow extends UiNode {
        private UiRect viewport = UiRect.EMPTY;
        private UiNode active;
        private Layout lastActiveLayout;
        // Distance from inline start, so an oversized selected tab reveals its leading edge.
        private int scroll;
        private int maxScroll;
        private int contentLeft;
        private boolean rtl;

        HeaderRow(Node[] layouts, UiNode[] headers) {
            super(Node.row(layouts).overflowX(Overflow.HIDDEN), Arrays.asList(headers), false);
        }

        @Override
        void beforeChildBounds() {
            Layout row = layoutSnapshot();
            int overflow = Math.round(row.scrollWidth());
            int inset = overflow > 0 ? Math.min(ControlPart.size(parent.partStyle("arrow"), true, bounds.width(),
                runtime.themeFor(parent).metrics().tabArrowWidth()), bounds.width() / 4) : 0;
            int width = bounds.width() - 2 * inset;
            int limit = overflow + 2 * inset;
            contentLeft = Math.round(row.scrollableOverflow().left());
            Layout selected = active.layoutSnapshot();
            boolean rightToLeft = isRtl();
            // Re-evaluate on resize, but don't undo a manual scroll on the next bounds pass.
            if (rtl != rightToLeft || width != viewport.width() || limit != maxScroll || !selected.equals(lastActiveLayout)) {
                rtl = rightToLeft;
                int left = Math.round(selected.x()) - contentLeft;
                int tabWidth = Math.round(selected.width());
                int start = rtl ? width + limit - left - tabWidth : left;
                scroll = Math.min(start, Math.max(scroll, start + tabWidth - width));
                scroll = Math.max(0, Math.min(limit, scroll));
                lastActiveLayout = selected;
            }
            maxScroll = limit;
            viewport = new UiRect(bounds.left() + inset, bounds.top(), bounds.right() - inset, bounds.bottom());
        }

        @Override
        int childOriginOffsetX() {
            int offset = rtl ? maxScroll - scroll : scroll;
            return viewport.left() - bounds.left() - contentLeft - offset;
        }

        @Override
        UiRect clipChildrenTo(UiRect inheritedClip) {
            return maxScroll == 0 ? inheritedClip : inheritedClip.intersect(viewport);
        }

        @Override
        void paintUnderlay(PaintContext context) {
            Tabs tabs = (Tabs) partOwner;
            if (tabs.indicatorBeneathTabs()) tabs.paintIndicator(context, clipChildrenTo(context.visibleBounds()));
        }

        @Override
        void paintOverlay(PaintContext context) {
            Tabs tabs = (Tabs) partOwner;
            if (!tabs.isAnimating() || tabs.indicatorBeneathTabs()) return;
            tabs.paintIndicator(context, clipChildrenTo(context.visibleBounds()));
            ((Header) active).paintFocus(context);
        }

        private boolean towardStart(int arrow) { return rtl ? arrow == SCROLL_RIGHT : arrow == SCROLL_LEFT; }

        boolean canScroll(int arrow) { return towardStart(arrow) ? scroll > 0 : scroll < maxScroll; }

        void scroll(int arrow) {
            if (!canScroll(arrow)) return;
            // Reveal the next clipped tab, moving at most one page for an oversized label.
            boolean left = arrow == SCROLL_LEFT;
            int step = viewport.width();
            for (UiNode header : children) {
                int distance = left ? viewport.left() - header.bounds.left() : header.bounds.right() - viewport.right();
                if (distance > 0) step = Math.min(step, distance);
            }
            scroll = towardStart(arrow) ? Math.max(0, scroll - step) : Math.min(maxScroll, scroll + step);
            runtime.markBoundsDirty();
        }
    }

    private final Tab[] tabs;
    private final HeaderRow headerRow;
    private final UiNode[] headers;
    private final UiNode[] bodies;
    private final UiNode contentArea;
    private UiMetrics appliedMetrics;
    private int selection;
    private int pressedTarget = NONE;
    private State<Integer> boundState;
    private Consumer<Integer> onChange;
    private Motion indicatorMotion;
    // Runs from 0 at the captured start edges, in row layout coordinates, to 1 at the selected tab.
    private MotionTrack indicatorProgress;
    private double indicatorFromLeft;
    private double indicatorFromRight;
    private boolean laidOut;

    Tabs(Tab... tabs) {
        this(createParts(tabs));
    }

    private Tabs(Parts parts) {
        super(Node.column(parts.headerRow.layout, parts.contentArea.layout).minWidth(0).maxWidth(Length.percent(100)),
            List.of(parts.headerRow, parts.contentArea), false);
        this.tabs = parts.tabs;
        this.headerRow = parts.headerRow;
        this.headers = parts.headers;
        this.contentArea = parts.contentArea;
        this.bodies = parts.bodies;
        registerParts("indicator", "arrow");
        declareChildPart("icon");
        headerRow.partOf(this, "list");
        contentArea.partOf(this, "content");
        for (int i = 0; i < headers.length; i++) {
            UiNode header = headers[i].partOf(this, "tab");
            if (tabs[i].iconPainter() != null) header.children.get(0).partOf(this, "icon");
            header.children.get(header.children.size() - 1).partOf(this, "label");
        }
        this.selection = -1;
        select(0, false);
    }

    private static Parts createParts(Tab[] tabs) {
        Objects.requireNonNull(tabs, "tabs must not be null");
        if (tabs.length == 0) throw new IllegalArgumentException("Tabs requires at least one tab");
        Tab[] copy = tabs.clone();
        UiNode[] headers = new UiNode[copy.length];
        UiNode[] contents = new UiNode[copy.length];
        UiNode[] bodies = new UiNode[copy.length];
        for (int i = 0; i < copy.length; i++) {
            Tab tab = Objects.requireNonNull(copy[i], "tab must not be null");
            UiNode label = Labels.create(tab.label());
            UiNode icon = tab.iconPainter() == null ? null : new Icon();
            Node row = icon == null ? Node.row(label.layout) : Node.row(icon.layout, label.layout);
            headers[i] = new Header(row, icon == null ? List.of(label) : List.of(icon, label), i);
            contents[i] = tab.content();
        }
        UiNode.validateDetachedChildren(contents);
        for (int i = 0; i < contents.length; i++) {
            bodies[i] = new UiNode(Node.column(contents[i].layout), List.of(contents[i]), false);
        }
        Node[] headerLayouts = new Node[headers.length];
        Node[] bodyLayouts = new Node[bodies.length];
        for (int i = 0; i < headers.length; i++) {
            headerLayouts[i] = headers[i].layout;
            bodyLayouts[i] = bodies[i].layout;
        }
        HeaderRow headerRow = new HeaderRow(headerLayouts, headers);
        UiNode contentArea = new UiNode(Node.column(bodyLayouts), Arrays.asList(bodies), false);
        return new Parts(copy, headerRow, contentArea, headers, bodies);
    }

    @Override void onMount(UiRuntime owner) { owner.trackThemeLayout(this); }

    @Override void onAfterLayout() { laidOut = true; }

    @Override void onUnmount() {
        appliedMetrics = null;
        laidOut = false;
        stopIndicator();
        indicatorProgress = null;
    }

    @Override void applyMetrics(UiMetrics metrics) {
        UiMetrics prior = appliedMetrics;
        if (metrics.equals(prior)) return;
        if (prior == null || metrics.tabGap() != prior.tabGap()) {
            UiStyle base = headerRow.baseStyle();
            headerRow.applyStyle(base.toBuilder().gap(metrics.tabGap()).restoreDeclarations(base).build());
        }
        if (prior == null || metrics.tabContentGap() != prior.tabContentGap()) {
            UiStyle base = contentArea.baseStyle();
            contentArea.applyStyle(base.toBuilder().paddingTop(metrics.tabContentGap()).restoreDeclarations(base).build());
        }
        boolean padding = prior == null || metrics.tabPaddingVertical() != prior.tabPaddingVertical()
            || metrics.tabPaddingHorizontal() != prior.tabPaddingHorizontal();
        int size = metrics.tabIconSize();
        boolean icons = prior == null || size != prior.tabIconSize() || metrics.tabIconGap() != prior.tabIconGap();
        for (int i = 0; i < headers.length; i++) {
            boolean hasIcon = tabs[i].iconPainter() != null;
            if (!padding && !(icons && hasIcon)) continue;
            UiNode header = headers[i];
            UiStyle base = header.baseStyle();
            UiStyle.Builder style = base.toBuilder().padding(metrics.tabPaddingVertical(), metrics.tabPaddingHorizontal());
            if (hasIcon) {
                UiNode icon = header.children.get(0);
                UiStyle iconBase = icon.baseStyle();
                icon.applyStyle(iconBase.toBuilder().size(size, size).restoreDeclarations(iconBase).build());
                style.gap(size == 0 ? 0 : metrics.tabIconGap());
            }
            header.applyStyle(style.restoreDeclarations(base).build());
        }
        appliedMetrics = metrics;
    }

    public Tabs label(int index, String label) { return label(index, RichText.plain(label)); }

    public Tabs label(int index, TextContent label) {
        Objects.checkIndex(index, tabs.length);
        UiNode header = headers[index];
        Labels.update(header, header.children.get(header.children.size() - 1), label);
        Tab tab = tabs[index];
        tabs[index] = new Tab(label, tab.content(), tab.iconPainter());
        return this;
    }

    public <T> Tabs label(int index, ReadOnlyState<T> state, Function<? super T, String> formatter) {
        return labelContent(index, state, Labels.plain(formatter));
    }

    /** Binds a rich or native label, replacing the previous binding for this label. */
    public <T> Tabs labelContent(int index, ReadOnlyState<T> state, Function<? super T, ? extends TextContent> formatter) {
        Objects.checkIndex(index, tabs.length);
        Objects.requireNonNull(formatter, "formatter must not be null");
        bindReplacing("label:" + index, state, value -> label(index, formatter.apply(value)));
        return this;
    }

    /** Currently selected tab index, starting at {@code 0}. */
    public int selectedIndex() { return selection; }

    /** Selects {@code index} without notifying {@link #onChange(Consumer)}. */
    public Tabs selectedIndex(int index) {
        select(index, false);
        return this;
    }

    /** Two-way binding to the selected index. Out-of-range values are ignored. */
    public Tabs selectedIndex(State<Integer> state) {
        Objects.requireNonNull(state, "state must not be null");
        bindReplacing("selectedIndex", state, value -> {
            if (value == null) return;
            int index = value;
            if (index < 0 || index >= tabs.length) return;
            selectedIndex(index);
        });
        this.boundState = state;
        return this;
    }

    /** Called only when the user changes the selection by pointer or keyboard. */
    public Tabs onChange(Consumer<Integer> listener) {
        Objects.requireNonNull(listener, "listener must not be null");
        checkMutation();
        this.onChange = listener;
        return this;
    }

    /** Slides the indicator to each newly selected tab. Pass null to move it immediately (the default). */
    public Tabs indicatorMotion(Motion motion) {
        checkMutation();
        indicatorMotion = motion;
        if (motion == null) stopIndicator();
        return this;
    }

    /** Whether the indicator needs another frame from {@link UiRuntime#render(PaintCanvas)}. */
    public boolean isAnimating() { return indicatorProgress != null && indicatorProgress.active(); }

    public Tabs disabled(boolean disabled) { setDisabled(disabled); return this; }

    public Tabs disabled(ReadOnlyState<Boolean> state) { bindDisabled(state); return this; }

    public boolean disabled() { return disabled; }

    private void select(int index, boolean notify) {
        checkMutation();
        Objects.checkIndex(index, tabs.length);
        if (selection == index) return;
        if (selection == -1) {
            for (int i = 0; i < bodies.length; i++) {
                if (i != index) bodies[i].visible(false);
            }
        } else {
            moveIndicator();
            headers[selection].attribute("aria-selected", null);
            bodies[selection].visible(false);
        }
        selection = index;
        headerRow.active = headers[index];
        headers[index].attribute("aria-selected", "true");
        bodies[index].visible(true);
        if (!notify) return;
        if (runtime != null) runtime.feedback(UiHost.Feedback.TAB_SELECT, this);
        if (boundState != null) boundState.set(index);
        if (onChange != null) onChange.accept(index);
    }

    /** Starts from the indicator's rendered position, before {@link #selection} changes. */
    private void moveIndicator() {
        // State bindings first run during mount, before there is a position to move from.
        if (indicatorMotion == null || !laidOut || motionPreference() != MotionPreference.FULL
                || runtime.isRebinding(this) || headers[selection].bounds.isEmpty()) {
            stopIndicator();
            return;
        }
        Layout from = headers[selection].layoutSnapshot();
        double left = from.x();
        double right = left + from.width();
        if (isAnimating()) {
            double[] offsets = indicatorOffsets(from);
            left += offsets[0];
            right += offsets[1];
        }
        indicatorFromLeft = left;
        indicatorFromRight = right;
        if (indicatorProgress == null) indicatorProgress = new MotionTrack(0);
        else indicatorProgress.snapTo(0);
        indicatorProgress.retarget(1, indicatorMotion, runtime.nanoTime());
        runtime.trackPartMotion(indicatorProgress);
    }

    private void stopIndicator() {
        if (!isAnimating()) return;
        indicatorProgress.snapTo(1);
        runtime.trackPartMotion(indicatorProgress);
    }

    private boolean indicatorBeneathTabs() {
        Integer z = partStyle("indicator").property("z-index", Integer.class);
        return z != null && z < 0;
    }

    /** A theme's tab painter draws the whole tab, so the built-in indicator and outline are left out. */
    private boolean showsIndicator(UiTheme theme) {
        return theme.painter(TabPainter.class) == null || hasPartPainter(theme, "indicator");
    }

    /** Left and right edge offsets from {@code target} at the current animation frame. */
    private double[] indicatorOffsets(Layout target) {
        double left = indicatorFromLeft - target.x();
        double right = indicatorFromRight - target.x() - target.width();
        double narrowest = Math.min(target.width(), indicatorFromRight - indicatorFromLeft);
        boolean holdRight = Math.abs(right) < Math.abs(left);
        double remaining = 1 - indicatorProgress.value();
        left *= remaining;
        right *= remaining;
        // Overshoot can pull the edges past each other. Hold the edge that travels less.
        double missing = narrowest - (target.width() + (right - left));
        if (missing > 0) {
            if (holdRight) left -= missing;
            else right += missing;
        }
        return new double[]{left, right};
    }

    /** The indicator at the current animation frame. */
    UiRect indicatorBounds() {
        UiRect tab = headers[selection].bounds;
        if (tab.isEmpty()) return UiRect.EMPTY;
        int start = tab.left();
        int end = tab.right();
        if (isAnimating()) {
            // Offsets from the live target keep the motion attached through scrolling and resizing.
            double[] offsets = indicatorOffsets(headers[selection].layoutSnapshot());
            start = (int) Math.round(start + offsets[0]);
            end = (int) Math.round(end + offsets[1]);
        }
        UiStyle indicator = partStyle("indicator");
        int width = ControlPart.size(indicator, true, end - start, end - start);
        int height = ControlPart.size(indicator, false, tab.height(), 2);
        int left = start + (end - start - width) / 2;
        return new UiRect(left, tab.bottom() - height, left + width, tab.bottom());
    }

    private void paintIndicator(PaintContext context, UiRect clip) {
        UiTheme theme = context.theme();
        if (clip.isEmpty() || !showsIndicator(theme)) return;
        int accent = theme.accentColor();
        ControlPart.paint(tabContext(context, selection, clip), this, "indicator", partStyle("indicator"), indicatorBounds(),
            disabled && (accent >>> 24) != 0 ? theme.disabledTextColor() : accent);
    }

    private int targetAt(double x, double y) {
        if (!headerRow.bounds.contains(x, y)) return NONE;
        if (x < headerRow.viewport.left()) return SCROLL_LEFT;
        if (x >= headerRow.viewport.right()) return SCROLL_RIGHT;
        for (int i = 0; i < headers.length; i++) {
            UiNode header = headers[i];
            if (header.isEffectivelyVisible() && !"none".equals(header.style.property("pointer-events", String.class))
                    && header.containsPointer(hostX(x), hostY(y))) return i;
        }
        return NONE;
    }

    @Override
    CursorShape defaultCursor(double x, double y) {
        int target = targetAt(x, y);
        return target >= 0 || (target != NONE && headerRow.canScroll(target))
            ? CursorShape.POINTER : CursorShape.DEFAULT;
    }

    @Override
    boolean isFocusableNode() { return true; }

    @Override
    boolean onMouseDown(double x, double y, int button) {
        pressedTarget = button == 0 && !disabled ? targetAt(x, y) : NONE;
        return pressedTarget != NONE;
    }

    @Override
    boolean onMouseUp(double x, double y, int button, boolean inside) {
        int pressed = pressedTarget;
        pressedTarget = NONE;
        if (!inside || button != 0 || disabled || pressed == NONE) return false;
        if (targetAt(x, y) != pressed) return false;
        if (pressed >= 0) select(pressed, true);
        else headerRow.scroll(pressed);
        return true;
    }

    @Override
    boolean onKeyDown(UiKey key, int modifiers) {
        if (disabled) return false;
        int rightStep = headerRow.isRtl() ? -1 : 1;
        int target = switch (key) {
            case LEFT -> Math.floorMod(selection - rightStep, tabs.length);
            case RIGHT -> Math.floorMod(selection + rightStep, tabs.length);
            case HOME -> 0;
            case END -> tabs.length - 1;
            default -> NONE;
        };
        if (target == NONE) return false;
        if (target == selection && headerRow.maxScroll > 0) {
            // Manual scrolling can hide the current selection without changing its layout.
            headerRow.lastActiveLayout = null;
            runtime.markBoundsDirty();
        }
        select(target, true);
        return true;
    }

    @Override
    void paintOverlay(PaintContext context) {
        UiRect row = headerRow.bounds;
        UiRect viewport = headerRow.viewport;
        if (viewport.left() > row.left()) {
            paintArrow(context, SCROLL_LEFT, new UiRect(row.left(), row.top(), viewport.left(), row.bottom()));
            paintArrow(context, SCROLL_RIGHT, new UiRect(viewport.right(), row.top(), row.right(), row.bottom()));
        }
    }

    private PaintContext tabContext(PaintContext context, int index, UiRect clip) {
        boolean hovered = !disabled && (headers[index].gcssStates() & GcssData.HOVER) != 0;
        boolean focused = index == selection && runtime.focused() == this;
        return new PaintContext(context.canvas(), this, context.bounds(), clip, hovered, focused,
            index == pressedTarget && hovered && (gcssStates() & GcssData.ACTIVE) != 0, disabled,
            context.mouseX(), context.mouseY(), context.textColor(), context.textShadow(), context.nanoTime(),
            context.theme(), context.opacity(), focused && runtime.focusVisible());
    }

    private void paintArrow(PaintContext context, int arrow, UiRect button) {
        UiRect clip = context.visibleBounds().intersect(button);
        if (clip.isEmpty()) return;
        UiTheme theme = context.theme();
        PaintCanvas canvas = context.canvas();
        boolean enabled = !disabled && headerRow.canScroll(arrow);
        boolean hovered = enabled && context.hovered() && clip.contains(context.mouseX(), context.mouseY());
        boolean pressed = hovered && context.pressed() && pressedTarget == arrow;
        boolean left = arrow == SCROLL_LEFT;
        UiStyle arrowStyle = partStyle("arrow");
        if ("hidden".equals(arrowStyle.property("visibility", String.class))) return;
        int color = arrowStyle.textColor() != null ? arrowStyle.textColor()
            : enabled || context.disabled() || style.textColor() != null ? context.textColor() : theme.disabledTextColor();
        PaintContext part = new PaintContext(canvas, this, button, clip, hovered, false, pressed,
            !enabled, context.mouseX(), context.mouseY(), color, context.textShadow(),
            context.nanoTime(), theme, context.opacity(), false, partHandle("arrow"));
        int background = pressed ? theme.buttonPressedBackground()
            : hovered ? theme.buttonHoverBackground() : theme.controlBackground();
        ArrowPainter painter = theme.painter(ArrowPainter.class);
        ControlPart.paint(part, this, "arrow", arrowStyle, button, background, 0,
            painter == null ? null : ctx -> painter.paint(ctx, left), ctx -> paintChevron(ctx, left));
    }

    private static void paintChevron(PaintContext context, boolean left) {
        UiRect button = context.bounds();
        int radius = Math.min(4, Math.min(button.width() - 2, (button.height() - 2) / 2));
        if (radius < 1) return;
        int x = button.left() + button.width() / 2;
        int y = button.top() + button.height() / 2;
        double dx = (left ? -0.5 : 0.5) * radius;
        context.canvas().strokePolyline(new double[]{x - dx, y - radius, x + dx, y, x - dx, y + radius},
            3, 1, context.textColor());
    }
}
