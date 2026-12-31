package dev.aika.guil.ui;

import dev.aika.guil.Display;
import dev.aika.guil.FlexDirection;
import dev.aika.guil.Layout;
import dev.aika.guil.LayoutStyle;
import dev.aika.guil.Node;
import dev.aika.guil.Overflow;

import java.util.Arrays;

/** Clipped scrollable viewport supporting vertical and/or horizontal scrolling without relayout on scroll. */
public class ScrollView extends FluentNode<ScrollView> {
    @Override
    ScrollView self() { return this; }

    @Override String defaultStyleType() { return "scroll"; }

    private static final float DEFAULT_SCROLL_STEP = 20.0f;

    private final Node contentLayout;
    private final boolean scrollHorizontal;
    private final boolean scrollVertical;
    private float scrollX;
    private float scrollY;
    private boolean geometryReady;
    private int contentWidth;
    private int contentHeight;
    private float scrollStep = DEFAULT_SCROLL_STEP;
    private boolean verticalWheelAsHorizontal = true;
    private boolean reserveHorizontalScrollbar;
    private int horizontalGutter;
    private final Scrollbars scrollbars;

    public StylePart scrollbarThumb(boolean vertical) { return scrollbars.thumb(vertical); }
    public StylePart scrollbarTrack(boolean vertical) { return scrollbars.track(vertical); }

    @Override void preparePartHosts() { scrollbars.preparePartHosts(); }
    @Override boolean activatesPart(StylePart part) { return scrollbars.activates(part); }

    ScrollView(boolean scrollHorizontal, boolean scrollVertical, UiNode... children) {
        this(scrollHorizontal, scrollVertical, createContentNode(scrollHorizontal, scrollVertical, children), children);
    }

    private ScrollView(boolean scrollHorizontal, boolean scrollVertical, Node contentLayout, UiNode[] children) {
        super(createViewportNode(scrollHorizontal, scrollVertical, contentLayout), Arrays.asList(children), true);
        this.contentLayout = contentLayout;
        this.scrollHorizontal = scrollHorizontal;
        this.scrollVertical = scrollVertical;
        UiStyle.Builder init = UiStyle.builder()
            .flexDirection(scrollHorizontal && !scrollVertical ? FlexDirection.ROW : FlexDirection.COLUMN)
            .clip();
        applyStyle(init.clearDeclarations().build());
        scrollbars = new Scrollbars(this, scrollHorizontal, scrollVertical) {
            @Override float maxScroll(boolean vertical) { return vertical ? maxScrollY() : maxScrollX(); }
            @Override float offset(boolean vertical) { return vertical ? scrollY : scrollX; }
            @Override void scrollTo(boolean vertical, float offset) {
                ScrollView.this.scrollTo(vertical ? scrollX : offset, vertical ? offset : scrollY);
            }
            @Override int horizontalThickness() {
                return reserveHorizontalScrollbar ? Math.min(horizontalGutter, innerViewportHeight()) : super.horizontalThickness();
            }
        };
    }

    private static Node createContentNode(boolean horizontal, boolean vertical, UiNode[] children) {
        Node[] childLayouts = validateDetachedChildren(children);
        return (horizontal && !vertical ? Node.row(childLayouts) : Node.column(childLayouts)).flexShrink(0);
    }

    private static Node createViewportNode(boolean horizontal, boolean vertical, Node contentLayout) {
        return Node.column(contentLayout)
            .overflow(
                horizontal ? Overflow.SCROLL : Overflow.HIDDEN,
                vertical ? Overflow.SCROLL : Overflow.HIDDEN
            );
    }

    /** Distance from the inline start edge (right in RTL). */
    public float scrollX() { return scrollX; }
    public float scrollY() { return scrollY; }
    public int contentWidth() { return contentWidth; }
    public int contentHeight() { return contentHeight; }

    public float maxScrollX() {
        return scrollHorizontal ? Math.max(0, contentWidth - scrollbars.viewportSpan(false)) : 0f;
    }

    public float maxScrollY() {
        return scrollVertical ? Math.max(0, contentHeight - innerViewportHeight()) : 0f;
    }

    public ScrollView scrollStep(float pixelsPerWheelUnit) {
        if (!Float.isFinite(pixelsPerWheelUnit) || pixelsPerWheelUnit <= 0f) {
            throw new IllegalArgumentException("scrollStep must be positive and finite");
        }
        this.scrollStep = pixelsPerWheelUnit;
        return this;
    }

    /**
     * Horizontal-only views map vertical wheel input to horizontal scrolling by default.
     * Disable this to let an enclosing view handle vertical wheel events.
     */
    public ScrollView verticalWheelAsHorizontal(boolean enabled) {
        checkMutation();
        verticalWheelAsHorizontal = enabled;
        return this;
    }

    public ScrollView showScrollbar(boolean show) {
        checkMutation();
        if (scrollbars.shown == show) return this;
        scrollbars.shown = show;
        if (reserveHorizontalScrollbar && runtime != null) runtime.markBoundsDirty();
        notifyAvailability();
        return this;
    }

    /**
     * For horizontal-only views, reserve the styled track thickness below overflowing content.
     * This overrides the style's fixed scrollbar width while enabled. Defaults to false.
     */
    public ScrollView reserveHorizontalScrollbar(boolean enabled) {
        checkMutation();
        if (!scrollHorizontal || scrollVertical || reserveHorizontalScrollbar == enabled) return this;
        reserveHorizontalScrollbar = enabled;
        horizontalGutter = 0;
        syncLayoutStyle();
        markDirty();
        return this;
    }

    /** Sets the scroll offset, clamped to {@code [0, maxScroll]}. */
    public ScrollView scrollTo(float x, float y) {
        checkMutation();
        // Before the first geometry pass the content extent is unknown. Keep the requested
        // non-negative offset and let beforeChildBounds clamp it once the viewport is measured.
        float nextX = scrollHorizontal
            ? clamp(x, 0f, geometryReady ? maxScrollX() : Float.MAX_VALUE) : 0f;
        float nextY = scrollVertical
            ? clamp(y, 0f, geometryReady ? maxScrollY() : Float.MAX_VALUE) : 0f;
        if (Float.floatToIntBits(nextX) == Float.floatToIntBits(scrollX)
            && Float.floatToIntBits(nextY) == Float.floatToIntBits(scrollY)) {
            return this;
        }
        scrollX = nextX;
        scrollY = nextY;
        if (runtime != null) runtime.markBoundsDirty();
        return this;
    }

    /** Adjusts the scroll offset by {@code (dx, dy)} pixels, clamped to {@code [0, maxScroll]}. */
    public ScrollView scrollBy(float dx, float dy) {
        return scrollTo(scrollX + dx, scrollY + dy);
    }

    /**
     * Reveals a mounted descendant in this view, scrolling any nested views first, without requesting focus.
     * Returns true if at least part of the descendant is visible within this view, including when no scroll
     * was needed. A target larger than the viewport aligns to its leading edge where possible.
     */
    public boolean scrollIntoView(UiNode descendant) {
        return runtime != null && runtime.reveal(descendant, this);
    }

    // Apply only clips below this view. An outer view may still hide the entire subtree.
    private UiRect childBounds(UiNode descendant, UiRect rect) {
        for (UiNode node = descendant; node != this; node = node.parent) {
            rect = node.localGeometry.screenRect(rect);
            if (node.parent != this) rect = node.parent.clipChildrenTo(rect);
        }
        return rect;
    }

    @Override
    boolean revealDescendant(UiNode target, UiNode boundary) {
        UiRuntime owner = runtime;
        if (!revealChild(target, target.bounds, boundary)) return false;
        owner.ensureGeometryReady();
        // Geometry callbacks may recycle a virtual row or close an anchored layer.
        if (target.runtime != owner || !UiRuntime.isSameOrDescendant(target, this)) return false;
        return this != boundary || !clipChildrenTo(childBounds(target, target.bounds)).isEmpty();
    }

    // Follow fixed clips down from the requested boundary. Each outer scroller can expose
    // its whole scroll range, even when the inner view is currently entirely off screen.
    private static UiRect reachableClip(UiNode node, UiNode boundary) {
        if (node == boundary) return node.bounds;
        UiNode parent = node.parent;
        if (parent == null) return node.localGeometry.localClip(node.runtime.viewport());
        UiRect clip = parent.clipChildrenTo(reachableClip(parent, boundary));
        if (clip.isEmpty()) return UiRect.EMPTY;
        if (parent instanceof ScrollView outer) {
            clip = clip.translate(-Math.round(outer.physicalScrollX()), -Math.round(outer.scrollY));
            clip = new UiRect(clip.left(), clip.top(), clip.right() + Math.round(outer.maxScrollX()),
                clip.bottom() + Math.round(outer.maxScrollY()));
        }
        return node.localGeometry.localClip(clip);
    }

    boolean revealChild(UiNode descendant, UiNode boundary) {
        return revealChild(descendant, descendant.bounds, boundary);
    }

    boolean revealChild(UiNode descendant, UiRect rect, UiNode boundary) {
        UiRect target = childBounds(descendant, rect);
        UiRect window = clipChildrenTo(reachableClip(this, boundary));
        if (target.isEmpty() || window.isEmpty()) return false;
        int dx = isRtl()
            ? revealDelta(-target.right(), -target.left(), -window.right(), -window.left())
            : revealDelta(target.left(), target.right(), window.left(), window.right());
        int dy = revealDelta(target.top(), target.bottom(), window.top(), window.bottom());
        scrollBy(dx, dy);
        return true;
    }

    private static int revealDelta(int start, int end, int low, int high) {
        if (start < low || end - start > high - low) return start - low;
        return Math.max(0, end - high);
    }

    @Override
    Node childContainerLayout() {
        return contentLayout;
    }

    @Override
    boolean isScrollable() {
        return scrollHorizontal || scrollVertical;
    }

    @Override
    void onUnmount() {
        geometryReady = false;
        scrollbars.reset();
    }

    @Override
    void syncLayoutStyle() {
        LayoutStyle s = style.layoutStyle();
        // Outer viewport receives box/positioning/sizing/margin/border/overflow
        LayoutStyle.Builder outer = s.toBuilder()
            .display(visible && s.display() != Display.NONE ? Display.FLEX : Display.NONE)
            .flexDirection(FlexDirection.COLUMN)
            .padding(0)
            .gap(0)
            .overflow(
                scrollHorizontal ? Overflow.SCROLL : Overflow.HIDDEN,
                scrollVertical ? Overflow.SCROLL : Overflow.HIDDEN
            );
        if (reserveHorizontalScrollbar) outer.scrollbarWidth(horizontalGutter);
        layout.style(outer.build());

        // Inner content container receives flow, padding, and gap without shrinking.
        // Grid configuration belongs to this inner container rather than the viewport.
        boolean grid = s.display() == Display.GRID;
        LayoutStyle.Builder inner = LayoutStyle.builder()
            .display(grid ? Display.GRID : Display.FLEX)
            .flexDirection(s.flexDirection())
            .flexWrap(s.flexWrap())
            .flexLineCount(s.flexLineCount())
            .flexShrink(0)
            .alignItems(s.alignItems())
            .justifyItems(s.justifyItems())
            .justifyContent(s.justifyContent())
            .alignContent(s.alignContent())
            .gap(s.gapX(), s.gapY())
            .padding(s.paddingTop(), s.paddingRight(), s.paddingBottom(), s.paddingLeft());
        if (grid) {
            inner.columnTemplate(s.columnTemplate())
                .rowTemplate(s.rowTemplate())
                .autoColumns(s.autoColumns().toArray(new dev.aika.guil.Track[0]))
                .autoRows(s.autoRows().toArray(new dev.aika.guil.Track[0]))
                .gridAutoFlow(s.gridAutoFlow())
                .gridTemplateAreaSize(s.gridTemplateAreaRowCount(), s.gridTemplateAreaColumnCount())
                .gridAreas(s.gridAreas().toArray(new dev.aika.guil.GridArea[0]));
        }
        if (scrollVertical && !scrollHorizontal) {
            inner.widthPercent(100);
        } else if (scrollHorizontal && !scrollVertical) {
            inner.heightPercent(100);
        }
        contentLayout.style(inner.build());
    }

    @Override
    void beforeChildBounds() {
        scrollbars.updateBounds();
        if (contentLayout.hasLayout()) {
            Layout cl = contentLayout.layout();
            contentWidth = Math.round(Math.max(cl.width(), cl.contentWidth()));
            contentHeight = measuredContentHeight(cl);
        } else {
            contentWidth = 0;
            contentHeight = 0;
        }
        geometryReady = true;
        scrollX = scrollHorizontal ? clamp(scrollX, 0f, maxScrollX()) : 0f;
        scrollY = scrollVertical ? clamp(scrollY, 0f, maxScrollY()) : 0f;
    }

    int measuredContentHeight(Layout content) {
        return Math.round(Math.max(content.height(), content.contentHeight()));
    }

    private int requiredHorizontalGutter() {
        // The viewport height includes this gutter. Resolve percentages against the content
        // instead so a percentage track cannot grow its own containing block on each layout.
        return scrollbars.shown && maxScrollX() > 0 ? scrollbars.trackThickness(false, contentHeight) : 0;
    }

    @Override
    void onAfterLayout() {
        if (reserveHorizontalScrollbar && horizontalGutter != requiredHorizontalGutter()) {
            runtime.afterGeometry(this);
        }
    }

    @Override
    void onGeometryReady() {
        horizontalGutter = requiredHorizontalGutter();
        layout.scrollbarWidth(horizontalGutter);
        markDirty();
    }

    @Override
    UiRect clipChildrenTo(UiRect inheritedClip) {
        // The outer layout forces SCROLL/HIDDEN on both axes, independent of the content style.
        UiRect clip = clipPaddingBox(inheritedClip, true, true);
        if (horizontalGutter == 0) return clip;
        int bottom = bounds.bottom() - Math.round(layout.layout().border().bottom()) - horizontalGutter;
        return new UiRect(clip.left(), clip.top(), clip.right(), Math.max(clip.top(), Math.min(clip.bottom(), bottom)));
    }

    @Override
    int childOriginOffsetX() {
        int innerX = contentLayout.hasLayout() ? Math.round(contentLayout.layout().x()) : 0;
        return innerX + (isRtl() ? Math.round(scrollX) : -Math.round(scrollX));
    }

    @Override
    int childOriginOffsetY() {
        int innerY = contentLayout.hasLayout() ? Math.round(contentLayout.layout().y()) : 0;
        return innerY - Math.round(scrollY);
    }

    @Override
    boolean onMouseScroll(double x, double y, double deltaX, double deltaY) {
        if (!isEnabled()) return false;
        float prevX = scrollX;
        float prevY = scrollY;
        float dx = scrollHorizontal ? (float) ((isRtl() ? deltaX : -deltaX) * scrollStep) : 0f;
        float dy = scrollVertical ? (float) (-deltaY * scrollStep) : 0f;
        if (verticalWheelAsHorizontal && scrollHorizontal && !scrollVertical && dx == 0f && deltaY != 0.0) {
            dx = (float) (-deltaY * scrollStep);
        }
        scrollBy(dx, dy);
        return Float.floatToIntBits(scrollX) != Float.floatToIntBits(prevX)
            || Float.floatToIntBits(scrollY) != Float.floatToIntBits(prevY);
    }

    /** Scrollbar tracks alone intercept presses; the rest of the viewport stays transparent to children. */
    @Override
    boolean interceptsPointer(double x, double y) {
        return scrollbars.contains(x, y);
    }

    @Override
    boolean onMouseDown(double x, double y, int button) {
        return button == 0 && scrollbars.press(x, y);
    }

    @Override
    boolean onMouseUp(double x, double y, int button, boolean inside) {
        return button == 0 && scrollbars.release();
    }

    @Override void onMouseCapture(int button) { if (button == 0) scrollbars.capture(); }
    @Override void onMouseCancel(int button) { scrollbars.release(); }

    @Override
    boolean onMouseDrag(double x, double y, int button, double deltaX, double deltaY) {
        return button == 0 && scrollbars.drag(x, y);
    }

    @Override void paintOverlay(PaintContext context) { scrollbars.paint(context); }

    private float physicalScrollX() {
        return isRtl() ? maxScrollX() - scrollX : scrollX;
    }

    final int innerViewportHeight() { return scrollbars.viewportSpan(true); }

    private static float clamp(float value, float min, float max) {
        if (!Float.isFinite(value)) return min;
        return Math.max(min, Math.min(max, value));
    }
}
