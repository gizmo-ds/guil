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
    private boolean showScrollbar = true;
    private boolean reserveHorizontalScrollbar;
    private int horizontalGutter;
    private int draggingScrollbar;
    private float scrollbarDragOffset;
    private final Bar verticalBar, horizontalBar;
    private final int[] pointerBar = new int[10];

    private final class Bar {
        final StylePart track = createPart("track");
        final StylePart thumb = createPart("thumb");
        final boolean vertical;

        Bar(boolean vertical) {
            this.vertical = vertical;
            track.hitTest((x, y) -> hit(x, y, 0));
            thumb.hitTest((x, y) -> hit(x, y, 4));
        }

        boolean hit(double x, double y, int offset) {
            if (vertical && horizontalBar != null && fillScrollbar(false, pointerBar) > 0 && rectContains(pointerBar, 0, x, y)) return false;
            return fillScrollbar(vertical, pointerBar) > 0 && rectContains(pointerBar, offset, x, y);
        }

        void prepare() {
            UiNode previous = track.host;
            track.host = thumb.host = CssStyleResolver.virtual(ScrollView.this, ScrollView.this, "scrollbar",
                java.util.Map.of("orientation", vertical ? "vertical" : "horizontal"));
            if (!previous.style.layoutStyle().equals(track.host.style.layoutStyle())) markDirty();
        }
    }

    private Bar bar(boolean vertical) { return vertical ? verticalBar : horizontalBar; }

    public StylePart scrollbarThumb(boolean vertical) { return bar(vertical).thumb; }
    public StylePart scrollbarTrack(boolean vertical) { return bar(vertical).track; }

    @Override void preparePartHosts() {
        if (verticalBar != null) verticalBar.prepare();
        if (horizontalBar != null) horizontalBar.prepare();
    }

    @Override boolean activatesPart(StylePart part) {
        return draggingScrollbar != 0 && bar(draggingScrollbar == 1).thumb == part;
    }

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
        verticalBar = scrollVertical ? new Bar(true) : null;
        horizontalBar = scrollHorizontal ? new Bar(false) : null;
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
        return scrollHorizontal ? Math.max(0, contentWidth - innerViewportWidth()) : 0f;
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
        if (showScrollbar == show) return this;
        this.showScrollbar = show;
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
    private UiRect childBounds(UiNode descendant) {
        UiRect rect = descendant.bounds;
        for (UiNode node = descendant; node != this; node = node.parent) {
            rect = node.localGeometry.screenRect(rect);
            if (node.parent != this) rect = node.parent.clipChildrenTo(rect);
        }
        return rect;
    }

    boolean containsVisiblePart(UiNode descendant) {
        return !clipChildrenTo(childBounds(descendant)).isEmpty();
    }

    // Follow fixed clips down from the requested boundary. Each outer scroller can expose
    // its whole scroll range, even when the inner view is currently entirely off screen.
    private static UiRect reachableClip(UiNode node, ScrollView boundary) {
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

    boolean revealChild(UiNode descendant, ScrollView boundary) {
        UiRect target = childBounds(descendant);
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
        draggingScrollbar = 0;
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
        return showScrollbar && maxScrollX() > 0 ? trackThickness(false, contentHeight) : 0;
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
        if (!showScrollbar) return false;
        int[] sb = new int[10];
        return (fillScrollbar(true, sb) > 0f && rectContains(sb, 0, x, y))
            || (fillScrollbar(false, sb) > 0f && rectContains(sb, 0, x, y));
    }

    @Override
    boolean onMouseDown(double x, double y, int button) {
        if (button != 0 || !showScrollbar) return false;
        int[] sel = new int[10];
        // The horizontal track is painted last, so it owns the overlapping corner.
        float maxScroll = fillScrollbar(false, sel);
        boolean pickV = maxScroll <= 0f || !rectContains(sel, 0, x, y);
        if (pickV) {
            maxScroll = fillScrollbar(true, sel);
            if (maxScroll <= 0f || !rectContains(sel, 0, x, y)) return false;
        }
        draggingScrollbar = pickV ? 1 : 2;
        if (rectContains(sel, 4, x, y)) {
            scrollbarDragOffset = (float) (pickV ? y - sel[5] : x - sel[4]);
        } else {
            scrollbarDragOffset = (pickV ? sel[7] - sel[5] : sel[6] - sel[4]) / 2f;
            scrollFromPointer(pickV, sel, maxScroll, x, y);
        }
        return true;
    }

    @Override
    boolean onMouseUp(double x, double y, int button, boolean inside) {
        if (button != 0 || draggingScrollbar == 0) return false;
        draggingScrollbar = 0;
        return true;
    }

    @Override
    boolean onMouseDrag(double x, double y, int button, double deltaX, double deltaY) {
        if (button != 0 || draggingScrollbar == 0 || !showScrollbar) return false;
        boolean vert = draggingScrollbar == 1;
        int[] sb = new int[10];
        float maxScroll = fillScrollbar(vert, sb);
        if (maxScroll > 0f) scrollFromPointer(vert, sb, maxScroll, x, y);
        return true;
    }

    private void scrollFromPointer(boolean vertical, int[] sb, float maxScroll, double x, double y) {
        int thumbLen = vertical ? sb[7] - sb[5] : sb[6] - sb[4];
        int travel = Math.max(0, sb[9] - thumbLen);
        if (travel == 0) return;
        float offset = Math.max(0f, Math.min(travel, (float) ((vertical ? y : x) - sb[8] - scrollbarDragOffset)));
        float scroll = maxScroll * offset / travel;
        if (vertical) scrollTo(scrollX, scroll);
        else scrollTo(isRtl() ? maxScroll - scroll : scroll, scrollY);
    }

    @Override
    void paintOverlay(PaintContext context) {
        if (!showScrollbar || context.visibleBounds().isEmpty()) return;
        UiRect visible = context.visibleBounds();
        UiTheme theme = context.theme();
        PaintCanvas canvas = context.canvas();
        ScrollbarPainter painter = theme.scrollbarPainter();
        int[] sb = new int[10];
        for (int pass = 0; pass < 2; pass++) {
            boolean vertical = pass == 0;
            if (fillScrollbar(vertical, sb) <= 0f) continue;
            Bar bar = bar(vertical);
            UiStyle trackStyle = bar.track.style();
            UiStyle thumbStyle = bar.thumb.style();
            if (painter == null && trackStyle == UiStyle.DEFAULT && thumbStyle == UiStyle.DEFAULT
                    && ((theme.scrollbarTrack() | theme.scrollbarThumb()) >>> 24) == 0) continue;
            UiRect track = new UiRect(sb[0], sb[1], sb[2], sb[3]);
            UiRect thumb = new UiRect(sb[4], sb[5], sb[6], sb[7]);
            if (painter == null) {
                ControlPart.paint(context, bar.track.owner(), bar.track.key, trackStyle, track, theme.scrollbarTrack());
                ControlPart.paint(context, bar.thumb.owner(), bar.thumb.key, thumbStyle, thumb, theme.scrollbarThumb());
                continue;
            }
            UiRect clip = track.intersect(visible);
            if (clip.isEmpty()) continue;
            canvas.pushClip(clip.left(), clip.top(), clip.right(), clip.bottom());
            try {
                painter.paint(context, vertical, track, thumb);
            } finally {
                canvas.popClip();
            }
        }
    }

    private int trackThickness(boolean vertical, int available) {
        UiTheme theme = runtime != null ? runtime.themeFor(this) : UiTheme.DEFAULT;
        Bar bar = bar(vertical);
        int natural = theme.metrics().scrollbarThickness();
        if (bar == null) return natural;
        if (bar.track.host != this) natural = ControlPart.size(bar.track.host.style, vertical, available, natural);
        return ControlPart.size(bar.track.style(), vertical, available, natural);
    }

    private float physicalScrollX() {
        return isRtl() ? maxScrollX() - scrollX : scrollX;
    }

    private float fillScrollbar(boolean vertical, int[] out) {
        float maxScroll = vertical ? maxScrollY() : maxScrollX();
        if (!showScrollbar || !(vertical ? scrollVertical : scrollHorizontal) || maxScroll <= 0f) return 0f;
        int il = bounds.left(), it = bounds.top(), ir = bounds.right(), ib = bounds.bottom();
        if (layout.hasLayout()) {
            Layout box = layout.layout();
            il += Math.round(box.border().left());
            it += Math.round(box.border().top());
            ir = Math.max(il, ir - Math.round(box.border().right()));
            ib = Math.max(it, ib - Math.round(box.border().bottom()));
        }
        int iw = Math.max(0, ir - il), ih = Math.max(0, ib - it);
        if (iw == 0 || ih == 0) return 0f;
        int span = vertical ? ih : iw;
        int length = ControlPart.size(bar(vertical).track.style(), !vertical, span, span);
        int thickness = !vertical && reserveHorizontalScrollbar ? Math.min(horizontalGutter, ih)
            : trackThickness(vertical, vertical ? iw : ih);
        if (length == 0 || thickness == 0) return 0f;
        int content = vertical ? contentHeight : contentWidth;
        int natural = Math.max(12, Math.round(length * (float) span / Math.max(1, content)));
        UiStyle thumbStyle = bar(vertical).thumb.style();
        int thumb = ControlPart.size(thumbStyle, !vertical, length, natural);
        int breadth = ControlPart.size(thumbStyle, vertical, thickness, thickness);
        int inset = (thickness - breadth) / 2;
        int trackStart = (vertical ? it : il) + (span - length) / 2;
        int start = trackStart + Math.round((vertical ? scrollY : physicalScrollX()) / maxScroll * (length - thumb));
        if (vertical) {
            out[0] = isRtl() ? il : ir - thickness; out[1] = trackStart; out[2] = out[0] + thickness; out[3] = trackStart + length;
            out[4] = out[0] + inset; out[5] = start; out[6] = out[4] + breadth; out[7] = start + thumb;
        } else {
            out[0] = trackStart; out[1] = ib - thickness; out[2] = trackStart + length; out[3] = ib;
            out[4] = start; out[5] = out[1] + inset; out[6] = start + thumb; out[7] = out[5] + breadth;
        }
        out[8] = trackStart;
        out[9] = length;
        return maxScroll;
    }

    private int innerViewportWidth() {
        int b = layout.hasLayout()
            ? Math.round(layout.layout().border().left()) + Math.round(layout.layout().border().right()) : 0;
        return Math.max(0, bounds.right() - bounds.left() - b);
    }

    private int innerViewportHeight() {
        int b = layout.hasLayout()
            ? Math.round(layout.layout().border().top()) + Math.round(layout.layout().border().bottom()) : 0;
        return Math.max(0, bounds.bottom() - bounds.top() - b);
    }

    private static boolean rectContains(int[] r, int off, double x, double y) {
        return r[off + 2] > r[off] && r[off + 3] > r[off + 1]
            && x >= r[off] && x < r[off + 2] && y >= r[off + 1] && y < r[off + 3];
    }

    private static float clamp(float value, float min, float max) {
        if (!Float.isFinite(value)) return min;
        return Math.max(min, Math.min(max, value));
    }
}
