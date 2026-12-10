package dev.aika.guil;

import dev.aika.guil.internal.LayoutEngine;
import dev.aika.guil.internal.LayoutTransaction;
import dev.aika.guil.internal.MutableStyle;
import dev.aika.guil.internal.NodeState;
import dev.aika.guil.internal.StyleValidator;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/** Persistent single-threaded layout tree node with incremental caching and transactional {@link Layout} snapshots. */
public final class Node {

    private final NodeState state;
    private Object userData;

    private Node() {
        this.state = new NodeState(this);
    }

    private Node(Measure measure) {
        this.state = new NodeState(this);
        this.state.measure = StyleValidator.nonNull(measure, "measure");
    }

    public static Node leaf() {
        return new Node();
    }

    /** Measurable leaf node; cannot hold children or use {@link Display#GRID}. */
    public static Node leaf(Measure measure) {
        return new Node(measure);
    }

    /** Flexbox row container ({@code alignItems = STRETCH}). */
    public static Node row(Node... children) {
        return flexContainer(FlexDirection.ROW, children);
    }

    /** Flexbox column container ({@code alignItems = STRETCH}). */
    public static Node column(Node... children) {
        return flexContainer(FlexDirection.COLUMN, children);
    }

    private static Node flexContainer(FlexDirection dir, Node[] children) {
        Node node = new Node();
        MutableStyle s = node.state.style;
        s.display = Display.FLEX;
        s.flexDirection = dir;
        s.alignItems = Align.STRETCH;
        return node.add(children);
    }

    /** Alias for {@link #row(Node...)}. */
    public static Node flex(Node... children) {
        return row(children);
    }

    public static Node grid(Node... children) {
        Node node = new Node();
        node.state.style.display = Display.GRID;
        return node.add(children);
    }

    public static Node block(Node... children) {
        Node node = new Node();
        node.state.style.display = Display.BLOCK;
        return node.add(children);
    }

    // ---- Tree structure ----

    /** Appends unattached children atomically. Use {@link #moveTo(Node)} to reparent an attached node. */
    public Node add(Node... nodes) {
        StyleValidator.nonNull(nodes, "nodes");
        if (nodes.length == 0) return this;
        ensureMutable();
        if (state.measure != null) {
            throw new IllegalArgumentException("Cannot add children to a measurable leaf node");
        }
        validateChildren(nodes, false);
        for (Node child : nodes) {
            child.state.parent = this.state;
            child.state.rootClean = false;
            this.state.children.add(child.state);
        }
        state.invalidateAncestors();
        return this;
    }

    /** Replaces children in order, detaching omitted existing children. */
    public Node setChildren(Node... nodes) {
        StyleValidator.nonNull(nodes, "nodes");
        ensureMutable();
        if (state.measure != null && nodes.length > 0) {
            throw new IllegalArgumentException("Cannot add children to a measurable leaf node");
        }
        Set<Node> seen = validateChildren(nodes, true);
        for (NodeState oldChild : state.children) {
            if (!seen.contains(oldChild.owner)) {
                oldChild.parent = null;
            }
        }
        state.children.clear();
        for (Node child : nodes) {
            child.state.parent = this.state;
            child.state.rootClean = false;
            state.children.add(child.state);
        }
        state.invalidateAncestors();
        return this;
    }

    private Set<Node> validateChildren(Node[] nodes, boolean allowOwnChild) {
        Set<Node> seen = new HashSet<>(nodes.length * 2);
        for (Node child : nodes) {
            StyleValidator.nonNull(child, "child");
            if (!seen.add(child)) {
                throw new IllegalArgumentException(allowOwnChild ? "Duplicate child node in setChildren()" : "Duplicate child node in add()");
            }
            if (child == this) {
                throw new IllegalArgumentException("A node cannot be its own child");
            }
            if (child.state.parent != null && !(allowOwnChild && child.state.parent == this.state)) {
                throw new IllegalArgumentException("Node already has a parent; use moveTo() to reparent");
            }
            if (this.isDescendantOf(child)) {
                throw new IllegalArgumentException("Cannot create a cycle in the layout tree");
            }
            if (child.state.inLayout) {
                throw new IllegalStateException("Cannot modify a node while layout is in progress");
            }
        }
        return seen;
    }

    public Node remove(Node child) {
        StyleValidator.nonNull(child, "child");
        ensureMutable();
        if (child.state.parent != this.state) {
            throw new IllegalArgumentException("Node is not a direct child of this parent");
        }
        state.children.remove(child.state);
        child.state.parent = null;
        state.invalidateAncestors();
        return this;
    }

    public Node detach() {
        ensureMutable();
        detachUnchecked();
        return this;
    }

    private void detachUnchecked() {
        if (state.parent != null) {
            NodeState oldParent = state.parent;
            oldParent.children.remove(this.state);
            state.parent = null;
            oldParent.invalidateAncestors();
        }
    }

    /** Detaches this node from any current parent and appends it to {@code newParent}. */
    public Node moveTo(Node newParent) {
        StyleValidator.nonNull(newParent, "newParent");
        ensureMutable();
        newParent.ensureMutable();
        if (newParent.state.measure != null) {
            throw new IllegalArgumentException("Cannot move node into a measurable leaf node");
        }
        if (newParent == this || newParent.isDescendantOf(this)) {
            throw new IllegalArgumentException("Cannot create a cycle in the layout tree");
        }
        detachUnchecked();
        state.parent = newParent.state;
        state.rootClean = false;
        newParent.state.children.add(this.state);
        newParent.state.invalidateAncestors();
        return this;
    }

    public Node parent() {
        return state.parent == null ? null : (Node) state.parent.owner;
    }

    public List<Node> children() {
        int n = state.children.size();
        if (n == 0) return List.of();
        Node[] result = new Node[n];
        for (int i = 0; i < n; i++) {
            result[i] = (Node) state.children.get(i).owner;
        }
        return List.of(result);
    }

    /** Returns application metadata attached to this node, or {@code null} when unset. */
    public Object userData() { return userData; }

    /** Sets application metadata without invalidating layout or changing the node's style. */
    public Node userData(Object userData) {
        this.userData = userData;
        return this;
    }

    private boolean isDescendantOf(Node potentialAncestor) {
        NodeState cur = this.state.parent;
        while (cur != null) {
            if (cur == potentialAncestor.state) return true;
            cur = cur.parent;
        }
        return false;
    }

    private void ensureMutable() {
        if (state.isAnyAncestorInLayout()) {
            throw new IllegalStateException("Cannot mutate node or tree while layout is in progress");
        }
    }

    private MutableStyle mut() {
        ensureMutable();
        return state.style;
    }

    private Node finish(boolean changed) {
        if (changed) state.invalidateAncestors();
        return this;
    }

    // ---- Style inspection & editing ----

    /** Returns an immutable snapshot of this node's style. */
    public LayoutStyle style() {
        return LayoutStyle.fromMutable(state.style);
    }

    public Node style(LayoutStyle style) {
        StyleValidator.nonNull(style, "style");
        ensureMutable();
        if (state.measure != null && style.data.display == Display.GRID) {
            throw new IllegalArgumentException("Measurable leaf node cannot use Display.GRID");
        }
        if (!state.style.equalsStyle(style.data)) {
            state.style = style.data.copy();
            state.invalidateAncestors();
        }
        return this;
    }

    public Node editStyle(Consumer<LayoutStyle.Builder> editor) {
        StyleValidator.nonNull(editor, "editor");
        ensureMutable();
        LayoutStyle.Builder builder = style().toBuilder();
        editor.accept(builder);
        return style(builder.build());
    }

    // ---- Fluent style setters ----

    public Node display(Display display) {
        ensureMutable();
        StyleValidator.nonNull(display, "display");
        if (state.measure != null && display == Display.GRID) {
            throw new IllegalArgumentException("Measurable leaf node cannot use Display.GRID");
        }
        return finish(state.style.setDisplay(display));
    }

    public Node direction(Direction direction) { return finish(mut().setDirection(direction)); }
    public Node position(Position position) { return finish(mut().setPosition(position)); }
    public Node boxSizing(BoxSizing boxSizing) { return finish(mut().setBoxSizing(boxSizing)); }
    public Node flexDirection(FlexDirection flexDirection) { return finish(mut().setFlexDirection(flexDirection)); }
    public Node flexWrap(FlexWrap flexWrap) { return finish(mut().setFlexWrap(flexWrap)); }
    /** Minimum number of lines a {@link FlexWrap#BALANCE} container is divided into. */
    public Node flexLineCount(int flexLineCount) { return finish(mut().setFlexLineCount(flexLineCount)); }

    public Node overflow(Overflow overflow) {
        StyleValidator.nonNull(overflow, "overflow");
        return overflow(overflow, overflow);
    }
    public Node overflow(Overflow x, Overflow y) { return finish(mut().setOverflow(x, y)); }
    public Node overflowX(Overflow x) { return finish(mut().setOverflowX(x)); }
    public Node overflowY(Overflow y) { return finish(mut().setOverflowY(y)); }
    public Node scrollbarWidth(float scrollbarWidth) { return finish(mut().setScrollbarWidth(scrollbarWidth)); }

    public Node size(float width, float height) { return width(width).height(height); }
    public Node size(Length width, Length height) { return width(width).height(height); }
    public Node size(Length width, float height) { return width(width).height(height); }
    public Node size(float width, Length height) { return width(width).height(height); }
    public Node width(float width) { return width(Length.px(width)); }
    public Node width(Length width) { return finish(mut().setWidth(width)); }
    public Node height(float height) { return height(Length.px(height)); }
    public Node height(Length height) { return finish(mut().setHeight(height)); }
    public Node widthPercent(float percent) { return width(Length.percent(percent)); }
    public Node heightPercent(float percent) { return height(Length.percent(percent)); }

    public Node minSize(float width, float height) { return minWidth(width).minHeight(height); }
    public Node minSize(Length width, Length height) { return minWidth(width).minHeight(height); }
    public Node minSize(Length width, float height) { return minWidth(width).minHeight(height); }
    public Node minSize(float width, Length height) { return minWidth(width).minHeight(height); }
    public Node minWidth(float minWidth) { return minWidth(Length.px(minWidth)); }
    public Node minWidth(Length minWidth) { return finish(mut().setMinWidth(minWidth)); }
    public Node minHeight(float minHeight) { return minHeight(Length.px(minHeight)); }
    public Node minHeight(Length minHeight) { return finish(mut().setMinHeight(minHeight)); }

    public Node maxSize(float width, float height) { return maxWidth(width).maxHeight(height); }
    public Node maxSize(Length width, Length height) { return maxWidth(width).maxHeight(height); }
    public Node maxSize(Length width, float height) { return maxWidth(width).maxHeight(height); }
    public Node maxSize(float width, Length height) { return maxWidth(width).maxHeight(height); }
    public Node maxWidth(float maxWidth) { return maxWidth(Length.px(maxWidth)); }
    public Node maxWidth(Length maxWidth) { return finish(mut().setMaxWidth(maxWidth)); }
    public Node maxHeight(float maxHeight) { return maxHeight(Length.px(maxHeight)); }
    public Node maxHeight(Length maxHeight) { return finish(mut().setMaxHeight(maxHeight)); }

    public Node fill() { return fillWidth().fillHeight(); }
    public Node fillWidth() { return widthPercent(100.0f); }
    public Node fillHeight() { return heightPercent(100.0f); }

    public Node aspectRatio(float ratio) { return finish(mut().setAspectRatio(ratio)); }
    public Node aspectRatio(Float ratio) { return ratio == null ? clearAspectRatio() : aspectRatio(ratio.floatValue()); }
    public Node clearAspectRatio() { return finish(mut().clearAspectRatio()); }

    public Node gap(float all) { return gap(Length.px(all)); }
    public Node gap(Length all) { return gap(all, all); }
    public Node gap(float x, float y) { return gapX(x).gapY(y); }
    public Node gap(Length x, Length y) { return gapX(x).gapY(y); }
    public Node gapX(float x) { return gapX(Length.px(x)); }
    public Node gapX(Length x) { return finish(mut().setGapX(x)); }
    public Node gapY(float y) { return gapY(Length.px(y)); }
    public Node gapY(Length y) { return finish(mut().setGapY(y)); }

    public Node padding(float all) { return padding(Length.px(all)); }
    public Node padding(Length all) { return padding(all, all, all, all); }
    public Node padding(float vertical, float horizontal) { return padding(Length.px(vertical), Length.px(horizontal)); }
    public Node padding(Length vertical, Length horizontal) { return padding(vertical, horizontal, vertical, horizontal); }
    public Node padding(float top, float right, float bottom, float left) {
        return padding(Length.px(top), Length.px(right), Length.px(bottom), Length.px(left));
    }
    public Node padding(Length top, Length right, Length bottom, Length left) { return finish(mut().setPadding(top, right, bottom, left)); }
    public Node paddingTop(float v) { return paddingTop(Length.px(v)); }
    public Node paddingTop(Length v) { return finish(mut().setPadding(0, v)); }
    public Node paddingRight(float v) { return paddingRight(Length.px(v)); }
    public Node paddingRight(Length v) { return finish(mut().setPadding(1, v)); }
    public Node paddingBottom(float v) { return paddingBottom(Length.px(v)); }
    public Node paddingBottom(Length v) { return finish(mut().setPadding(2, v)); }
    public Node paddingLeft(float v) { return paddingLeft(Length.px(v)); }
    public Node paddingLeft(Length v) { return finish(mut().setPadding(3, v)); }

    public Node border(float all) { return border(Length.px(all)); }
    public Node border(Length all) { return border(all, all, all, all); }
    public Node border(float vertical, float horizontal) { return border(Length.px(vertical), Length.px(horizontal)); }
    public Node border(Length vertical, Length horizontal) { return border(vertical, horizontal, vertical, horizontal); }
    public Node border(float top, float right, float bottom, float left) {
        return border(Length.px(top), Length.px(right), Length.px(bottom), Length.px(left));
    }
    public Node border(Length top, Length right, Length bottom, Length left) { return finish(mut().setBorder(top, right, bottom, left)); }
    public Node borderTop(float v) { return borderTop(Length.px(v)); }
    public Node borderTop(Length v) { return finish(mut().setBorder(0, v)); }
    public Node borderRight(float v) { return borderRight(Length.px(v)); }
    public Node borderRight(Length v) { return finish(mut().setBorder(1, v)); }
    public Node borderBottom(float v) { return borderBottom(Length.px(v)); }
    public Node borderBottom(Length v) { return finish(mut().setBorder(2, v)); }
    public Node borderLeft(float v) { return borderLeft(Length.px(v)); }
    public Node borderLeft(Length v) { return finish(mut().setBorder(3, v)); }

    public Node margin(float all) { return margin(Length.px(all)); }
    public Node margin(Length all) { return margin(all, all, all, all); }
    public Node margin(float vertical, float horizontal) { return margin(Length.px(vertical), Length.px(horizontal)); }
    public Node margin(Length vertical, Length horizontal) { return margin(vertical, horizontal, vertical, horizontal); }
    public Node margin(float top, float right, float bottom, float left) {
        return margin(Length.px(top), Length.px(right), Length.px(bottom), Length.px(left));
    }
    public Node margin(Length top, Length right, Length bottom, Length left) { return finish(mut().setMargin(top, right, bottom, left)); }
    public Node marginTop(float v) { return marginTop(Length.px(v)); }
    public Node marginTop(Length v) { return finish(mut().setMargin(0, v)); }
    public Node marginRight(float v) { return marginRight(Length.px(v)); }
    public Node marginRight(Length v) { return finish(mut().setMargin(1, v)); }
    public Node marginBottom(float v) { return marginBottom(Length.px(v)); }
    public Node marginBottom(Length v) { return finish(mut().setMargin(2, v)); }
    public Node marginLeft(float v) { return marginLeft(Length.px(v)); }
    public Node marginLeft(Length v) { return finish(mut().setMargin(3, v)); }

    public Node center() { return finish(mut().center()); }
    public Node justifyContent(Justify justify) { return finish(mut().setJustifyContent(justify)); }
    public Node alignItems(Align align) { return finish(mut().setAlignItems(align)); }
    public Node alignSelf(Align align) { return finish(mut().setAlignSelf(align)); }
    public Node alignContent(Justify justify) { return finish(mut().setAlignContent(justify)); }
    public Node justifyItems(Align align) { return finish(mut().setJustifyItems(align)); }
    public Node justifySelf(Align align) { return finish(mut().setJustifySelf(align)); }
    public Node textAlign(TextAlign textAlign) { return finish(mut().setTextAlign(textAlign)); }

    public Node grow(float factor) { return finish(mut().grow(factor)); }
    public Node flexGrow(float flexGrow) { return finish(mut().setFlexGrow(flexGrow)); }
    public Node flexShrink(float flexShrink) { return finish(mut().setFlexShrink(flexShrink)); }
    public Node flexBasis(float px) { return flexBasis(Length.px(px)); }
    public Node flexBasis(Length flexBasis) { return finish(mut().setFlexBasis(flexBasis)); }

    public Node absolute() { return finish(mut().setPosition(Position.ABSOLUTE)); }
    public Node relative() { return finish(mut().setPosition(Position.RELATIVE)); }

    public Node inset(float all) { return inset(Length.px(all)); }
    public Node inset(Length all) { return inset(all, all, all, all); }
    public Node inset(float vertical, float horizontal) { return inset(Length.px(vertical), Length.px(horizontal)); }
    public Node inset(Length vertical, Length horizontal) { return inset(vertical, horizontal, vertical, horizontal); }
    public Node inset(float top, float right, float bottom, float left) {
        return inset(Length.px(top), Length.px(right), Length.px(bottom), Length.px(left));
    }
    public Node inset(Length top, Length right, Length bottom, Length left) { return finish(mut().setInset(top, right, bottom, left)); }
    public Node top(float top) { return top(Length.px(top)); }
    public Node top(Length top) { return finish(mut().setInset(0, top)); }
    public Node right(float right) { return right(Length.px(right)); }
    public Node right(Length right) { return finish(mut().setInset(1, right)); }
    public Node bottom(float bottom) { return bottom(Length.px(bottom)); }
    public Node bottom(Length bottom) { return finish(mut().setInset(2, bottom)); }
    public Node left(float left) { return left(Length.px(left)); }
    public Node left(Length left) { return finish(mut().setInset(3, left)); }

    public Node columnTracks(Track... tracks) { return finish(mut().setColumnTracks(tracks)); }
    public Node rowTracks(Track... tracks) { return finish(mut().setRowTracks(tracks)); }
    public Node columns(int count) { return finish(mut().setColumns(count)); }
    public Node gridColumnSpan(int count) { return finish(mut().setGridColumnSpan(count)); }
    public Node gridRowSpan(int count) { return finish(mut().setGridRowSpan(count)); }

    // ---- Measurement & Layout Computation ----

    public Measure measure() { return state.measure; }

    /** Sets or clears the leaf measurement callback (requires no children and {@code display != GRID}). */
    public Node measure(Measure measure) {
        ensureMutable();
        if (measure != null) {
            if (!state.children.isEmpty()) {
                throw new IllegalArgumentException("Cannot set a Measure on a node that has children");
            }
            if (state.style.display == Display.GRID) {
                throw new IllegalArgumentException("Measurable leaf node cannot use Display.GRID");
            }
        }
        if (state.measure != measure) {
            state.measure = measure;
            state.invalidateMeasureAndAncestors();
        }
        return this;
    }

    /** Marks external leaf measurement stale without mutating style. */
    public Node invalidateMeasure() {
        ensureMutable();
        state.invalidateMeasureAndAncestors();
        return this;
    }

    /** Computes layout with {@link AvailableSpace#maxContent()} on both axes. */
    public Layout computeLayout() {
        return computeLayout(AvailableSpace.maxContent(), AvailableSpace.maxContent(), LayoutOptions.DEFAULT);
    }

    public Layout computeLayout(float availableWidth, float availableHeight) {
        return computeLayout(AvailableSpace.available(availableWidth), AvailableSpace.available(availableHeight), LayoutOptions.DEFAULT);
    }

    public Layout computeLayout(AvailableSpace width, AvailableSpace height) {
        return computeLayout(width, height, LayoutOptions.DEFAULT);
    }

    /** Computes and commits layout snapshots from a root node ({@code parent() == null}); rolls back on failure. */
    public Layout computeLayout(AvailableSpace width, AvailableSpace height, LayoutOptions options) {
        StyleValidator.nonNull(width, "width");
        StyleValidator.nonNull(height, "height");
        StyleValidator.nonNull(options, "options");
        if (state.parent != null) {
            throw new IllegalStateException("computeLayout() can only be called on a root node (parent() == null)");
        }
        if (width instanceof AvailableSpace.Definite dw && dw.value() < 0.0f) {
            throw new IllegalArgumentException("Root availableWidth must be non-negative: " + dw.value());
        }
        if (height instanceof AvailableSpace.Definite dh && dh.value() < 0.0f) {
            throw new IllegalArgumentException("Root availableHeight must be non-negative: " + dh.value());
        }
        if (state.inLayout) {
            throw new IllegalStateException("Re-entrant computeLayout() is not allowed");
        }

        boolean cleanInputs = state.rootClean
            && width.equals(state.lastRootAvailableWidth)
            && height.equals(state.lastRootAvailableHeight);
        if (cleanInputs && options.round() == state.lastRootRound && state.publishedFinal != null) {
            return state.publishedFinal;
        }

        LayoutTransaction tx = new LayoutTransaction(state);
        try {
            tx.begin();
            if (cleanInputs && state.publishedUnrounded != null) {
                LayoutEngine.publish(tx, state, options.round());
            } else {
                LayoutEngine.computeRootLayout(tx, state, width, height, options.round());
            }
            tx.commit();
            state.rootClean = true;
            state.lastRootAvailableWidth = width;
            state.lastRootAvailableHeight = height;
            state.lastRootRound = options.round();
            return state.publishedFinal;
        } catch (RuntimeException | Error ex) {
            tx.rollback();
            throw ex;
        }
    }

    public boolean hasLayout() { return state.publishedFinal != null; }

    /** Last committed parent-relative layout snapshot; throws {@link IllegalStateException} before first layout. */
    public Layout layout() {
        if (state.publishedFinal == null) {
            throw new IllegalStateException("Node has no published layout yet");
        }
        return state.publishedFinal;
    }

    /** Unrounded counterpart of {@link #layout()} from the last committed layout pass. */
    public Layout unroundedLayout() {
        if (state.publishedUnrounded == null) {
            throw new IllegalStateException("Node has no published layout yet");
        }
        return state.publishedUnrounded;
    }

    public float absoluteX() { return absoluteBounds(true).x(); }
    public float absoluteY() { return absoluteBounds(true).y(); }

    /** Root-relative border-box bounds computed from committed {@link #layout()} snapshots. */
    public Rect absoluteBounds() { return absoluteBounds(true); }

    /** Root-relative border-box bounds computed from committed {@link #unroundedLayout()} snapshots. */
    public Rect unroundedAbsoluteBounds() { return absoluteBounds(false); }

    private Rect absoluteBounds(boolean rounded) {
        Layout self = rounded ? state.publishedFinal : state.publishedUnrounded;
        if (self == null) {
            throw new IllegalStateException("Node has no published layout yet");
        }
        float x = self.x();
        float y = self.y();
        for (NodeState cur = state.parent; cur != null; cur = cur.parent) {
            Layout l = rounded ? cur.publishedFinal : cur.publishedUnrounded;
            if (l == null) {
                throw new IllegalStateException("Node or ancestor has no published layout yet");
            }
            x += l.x();
            y += l.y();
        }
        return new Rect(x, y, self.width(), self.height());
    }

    /**
     * Detailed Grid snapshot published with the last committed {@link #layout()}, or {@code null}.
     *
     * <p>Like {@link #layout()}, this reflects the last committed layout: mutating styles does not
     * change it until the next successful {@code computeLayout}. It is {@code null} before the first
     * layout, for childless Grids (measured as leaves, as upstream does), and for any node whose
     * last committed pass did not run the Grid algorithm (non-Grid display types and hidden
     * subtrees clear it). Cache hits keep the previously published snapshot.
     */
    public DetailedGridInfo detailedGridInfo() {
        return state.publishedDetailedGridInfo;
    }

    /** Monotonic counter starting at {@code 0}, incremented only when published {@link #layout()} changes. */
    public long layoutRevision() { return state.layoutRevision; }

}
