package dev.aika.guil;

import dev.aika.guil.internal.LayoutTransaction;
import dev.aika.guil.internal.MutableStyle;
import dev.aika.guil.internal.NodeState;
import dev.aika.guil.internal.StyleValidator;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Persistent layout tree node with fluent style setters and incremental layout computation.
 * <p>
 * Node identity is object reference identity. Nodes are single-threaded; independent trees
 * may be laid out independently.
 */
public final class Node {

    private final NodeState state;

    private Node() {
        this.state = new NodeState(this);
    }

    private Node(Measure measure) {
        this.state = new NodeState(this);
        this.state.measure = Objects.requireNonNull(measure, "measure must not be null");
    }

    /**
     * Creates a leaf node with default style and no children.
     *
     * @return new leaf node
     */
    public static Node leaf() {
        return new Node();
    }

    /**
     * Creates a measurable leaf node. Measurable leaves cannot have children or use {@link Display#GRID}.
     *
     * @param measure measurement callback
     * @return new measurable leaf node
     */
    public static Node leaf(Measure measure) {
        return new Node(measure);
    }

    /**
     * Creates a Flexbox row container with {@code alignItems = Align.CENTER}.
     *
     * @param children initial child nodes
     * @return new row container
     */
    public static Node row(Node... children) {
        Node node = new Node();
        node.state.style.display = Display.FLEX;
        node.state.style.flexDirection = FlexDirection.ROW;
        node.state.style.alignItems = Align.CENTER;
        return node.add(children);
    }

    /**
     * Creates a Flexbox column container with {@code alignItems = Align.STRETCH}.
     *
     * @param children initial child nodes
     * @return new column container
     */
    public static Node column(Node... children) {
        Node node = new Node();
        node.state.style.display = Display.FLEX;
        node.state.style.flexDirection = FlexDirection.COLUMN;
        node.state.style.alignItems = Align.STRETCH;
        return node.add(children);
    }

    /**
     * Creates a Flexbox row container with {@code alignItems = Align.STRETCH}.
     *
     * @param children initial child nodes
     * @return new flex container
     */
    public static Node flex(Node... children) {
        Node node = new Node();
        node.state.style.display = Display.FLEX;
        node.state.style.flexDirection = FlexDirection.ROW;
        node.state.style.alignItems = Align.STRETCH;
        return node.add(children);
    }

    /**
     * Creates a CSS Grid container with Taffy default alignment.
     *
     * @param children initial child nodes
     * @return new grid container
     */
    public static Node grid(Node... children) {
        Node node = new Node();
        node.state.style.display = Display.GRID;
        return node.add(children);
    }

    /**
     * Creates a Block container with Taffy defaults.
     *
     * @param children initial child nodes
     * @return new block container
     */
    public static Node block(Node... children) {
        Node node = new Node();
        node.state.style.display = Display.BLOCK;
        return node.add(children);
    }

    // ---- Tree structure ----

    /**
     * Appends unattached child nodes to this node after validating the entire batch.
     *
     * @param nodes child nodes to append
     * @return {@code this}
     */
    public Node add(Node... nodes) {
        Objects.requireNonNull(nodes, "nodes must not be null");
        if (nodes.length == 0) {
            return this;
        }
        ensureMutable();
        if (state.measure != null) {
            throw new IllegalArgumentException("Cannot add children to a measurable leaf node");
        }
        Set<Node> seen = new HashSet<>(nodes.length * 2);
        for (Node child : nodes) {
            Objects.requireNonNull(child, "child must not be null");
            if (!seen.add(child)) {
                throw new IllegalArgumentException("Duplicate child node in add()");
            }
            validateNewChild(child, false);
        }
        for (Node child : nodes) {
            child.state.parent = this.state;
            child.state.rootClean = false;
            this.state.children.add(child.state);
        }
        state.invalidateAncestors();
        return this;
    }

    /**
     * Replaces this node's children with the given sequence, detaching omitted children
     * and preserving or reordering existing children.
     *
     * @param nodes new child sequence
     * @return {@code this}
     */
    public Node setChildren(Node... nodes) {
        Objects.requireNonNull(nodes, "nodes must not be null");
        ensureMutable();
        if (state.measure != null && nodes.length > 0) {
            throw new IllegalArgumentException("Cannot add children to a measurable leaf node");
        }
        Set<Node> seen = new HashSet<>(nodes.length * 2);
        for (Node child : nodes) {
            Objects.requireNonNull(child, "child must not be null");
            if (!seen.add(child)) {
                throw new IllegalArgumentException("Duplicate child node in setChildren()");
            }
            validateNewChild(child, true);
        }
        for (int i = 0; i < state.children.size(); i++) {
            NodeState oldChild = state.children.get(i);
            Node oldNode = (Node) oldChild.owner;
            if (!seen.contains(oldNode)) {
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

    /**
     * Removes a direct child from this node.
     *
     * @param child direct child to remove
     * @return {@code this}
     */
    public Node remove(Node child) {
        Objects.requireNonNull(child, "child must not be null");
        ensureMutable();
        if (child.state.parent != this.state) {
            throw new IllegalArgumentException("Node is not a direct child of this parent");
        }
        state.children.remove(child.state);
        child.state.parent = null;
        state.invalidateAncestors();
        return this;
    }

    /**
     * Detaches this node from its parent, if attached.
     *
     * @return {@code this}
     */
    public Node detach() {
        ensureMutable();
        if (state.parent != null) {
            NodeState oldParent = state.parent;
            oldParent.children.remove(this.state);
            state.parent = null;
            oldParent.invalidateAncestors();
        }
        return this;
    }

    /**
     * Moves this node from its current parent (if any) to the end of {@code newParent}'s children.
     *
     * @param newParent target parent node
     * @return {@code this}
     */
    public Node moveTo(Node newParent) {
        Objects.requireNonNull(newParent, "newParent must not be null");
        ensureMutable();
        newParent.ensureMutable();
        if (newParent.state.measure != null) {
            throw new IllegalArgumentException("Cannot move node into a measurable leaf node");
        }
        if (newParent == this || newParent.isDescendantOf(this)) {
            throw new IllegalArgumentException("Cannot create a cycle in the layout tree");
        }
        if (state.parent != null) {
            NodeState oldParent = state.parent;
            oldParent.children.remove(this.state);
            state.parent = null;
            oldParent.invalidateAncestors();
        }
        state.parent = newParent.state;
        state.rootClean = false;
        newParent.state.children.add(this.state);
        newParent.state.invalidateAncestors();
        return this;
    }

    /**
     * Returns the parent node, or {@code null} if this node is a root.
     *
     * @return parent node or {@code null}
     */
    public Node parent() {
        return state.parent == null ? null : (Node) state.parent.owner;
    }

    /**
     * Returns an immutable snapshot of this node's children in order.
     *
     * @return immutable child list
     */
    public List<Node> children() {
        if (state.children.isEmpty()) {
            return List.of();
        }
        Node[] result = new Node[state.children.size()];
        for (int i = 0; i < result.length; i++) {
            result[i] = (Node) state.children.get(i).owner;
        }
        return List.of(result);
    }

    private void validateNewChild(Node child, boolean allowAlreadyOwnChild) {
        if (child == this) {
            throw new IllegalArgumentException("A node cannot be its own child");
        }
        if (child.state.parent != null) {
            if (!(allowAlreadyOwnChild && child.state.parent == this.state)) {
                throw new IllegalArgumentException("Node already has a parent; use moveTo() to reparent");
            }
        }
        if (this.isDescendantOf(child)) {
            throw new IllegalArgumentException("Cannot create a cycle in the layout tree");
        }
        if (child.state.inLayout) {
            throw new IllegalStateException("Cannot modify a node while layout is in progress");
        }
    }

    private boolean isDescendantOf(Node potentialAncestor) {
        NodeState cur = this.state.parent;
        while (cur != null) {
            if (cur == potentialAncestor.state) {
                return true;
            }
            cur = cur.parent;
        }
        return false;
    }

    private void ensureMutable() {
        if (state.isAnyAncestorInLayout()) {
            throw new IllegalStateException("Cannot mutate node or tree while layout is in progress");
        }
    }

    // ---- Style inspection & editing ----

    /**
     * Returns a deeply immutable snapshot of this node's current style.
     *
     * @return immutable style snapshot
     */
    public LayoutStyle style() {
        return LayoutStyle.fromMutable(state.style);
    }

    /**
     * Replaces this node's style with the given immutable style.
     *
     * @param style new style
     * @return {@code this}
     */
    public Node style(LayoutStyle style) {
        Objects.requireNonNull(style, "style must not be null");
        ensureMutable();
        if (state.measure != null && style.display() == Display.GRID) {
            throw new IllegalArgumentException("Measurable leaf node cannot use Display.GRID");
        }
        MutableStyle before = new MutableStyle(state.style);
        style.copyTo(state.style);
        if (!before.equalsStyle(state.style)) {
            state.invalidateAncestors();
        }
        return this;
    }

    /**
     * Edits this node's style atomically via a {@link LayoutStyle.Builder}.
     *
     * @param editor consumer mutating the style builder
     * @return {@code this}
     */
    public Node editStyle(Consumer<LayoutStyle.Builder> editor) {
        Objects.requireNonNull(editor, "editor must not be null");
        ensureMutable();
        LayoutStyle.Builder builder = style().toBuilder();
        editor.accept(builder);
        return style(builder.build());
    }

    // ---- Fluent style setters ----

    public Node display(Display display) {
        ensureMutable();
        Objects.requireNonNull(display, "display must not be null");
        if (state.measure != null && display == Display.GRID) {
            throw new IllegalArgumentException("Measurable leaf node cannot use Display.GRID");
        }
        if (state.style.display != display) {
            state.style.display = display;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node direction(Direction direction) {
        ensureMutable();
        Objects.requireNonNull(direction, "direction must not be null");
        if (state.style.direction != direction) {
            state.style.direction = direction;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node position(Position position) {
        ensureMutable();
        Objects.requireNonNull(position, "position must not be null");
        if (state.style.position != position) {
            state.style.position = position;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node boxSizing(BoxSizing boxSizing) {
        ensureMutable();
        Objects.requireNonNull(boxSizing, "boxSizing must not be null");
        if (state.style.boxSizing != boxSizing) {
            state.style.boxSizing = boxSizing;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node flexDirection(FlexDirection flexDirection) {
        ensureMutable();
        Objects.requireNonNull(flexDirection, "flexDirection must not be null");
        if (state.style.flexDirection != flexDirection) {
            state.style.flexDirection = flexDirection;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node flexWrap(FlexWrap flexWrap) {
        ensureMutable();
        Objects.requireNonNull(flexWrap, "flexWrap must not be null");
        if (state.style.flexWrap != flexWrap) {
            state.style.flexWrap = flexWrap;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node overflow(Overflow overflow) {
        Objects.requireNonNull(overflow, "overflow must not be null");
        return overflow(overflow, overflow);
    }

    public Node overflow(Overflow x, Overflow y) {
        ensureMutable();
        Objects.requireNonNull(x, "overflowX must not be null");
        Objects.requireNonNull(y, "overflowY must not be null");
        if (state.style.overflowX != x || state.style.overflowY != y) {
            state.style.overflowX = x;
            state.style.overflowY = y;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node overflowX(Overflow x) {
        ensureMutable();
        Objects.requireNonNull(x, "overflowX must not be null");
        if (state.style.overflowX != x) {
            state.style.overflowX = x;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node overflowY(Overflow y) {
        ensureMutable();
        Objects.requireNonNull(y, "overflowY must not be null");
        if (state.style.overflowY != y) {
            state.style.overflowY = y;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node scrollbarWidth(float scrollbarWidth) {
        ensureMutable();
        float v = StyleValidator.requireNonNegativeFinite(scrollbarWidth, "scrollbarWidth");
        if (Float.floatToIntBits(state.style.scrollbarWidth) != Float.floatToIntBits(v)) {
            state.style.scrollbarWidth = v;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node size(float width, float height) {
        return width(width).height(height);
    }

    public Node size(Length width, Length height) {
        return width(width).height(height);
    }

    public Node size(Length width, float height) {
        return width(width).height(height);
    }

    public Node size(float width, Length height) {
        return width(width).height(height);
    }

    public Node width(float width) {
        return width(Length.px(StyleValidator.requireNonNegativeFinite(width, "width")));
    }

    public Node width(Length width) {
        ensureMutable();
        Length v = StyleValidator.requireLengthAllowAutoNonNegative(width, "width");
        if (!state.style.width.equals(v)) {
            state.style.width = v;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node height(float height) {
        return height(Length.px(StyleValidator.requireNonNegativeFinite(height, "height")));
    }

    public Node height(Length height) {
        ensureMutable();
        Length v = StyleValidator.requireLengthAllowAutoNonNegative(height, "height");
        if (!state.style.height.equals(v)) {
            state.style.height = v;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node widthPercent(float percent) {
        return width(Length.percent(StyleValidator.requireNonNegativeFinite(percent, "widthPercent")));
    }

    public Node heightPercent(float percent) {
        return height(Length.percent(StyleValidator.requireNonNegativeFinite(percent, "heightPercent")));
    }

    public Node minSize(float width, float height) {
        return minWidth(width).minHeight(height);
    }

    public Node minSize(Length width, Length height) {
        return minWidth(width).minHeight(height);
    }

    public Node minSize(Length width, float height) {
        return minWidth(width).minHeight(height);
    }

    public Node minSize(float width, Length height) {
        return minWidth(width).minHeight(height);
    }

    public Node minWidth(float minWidth) {
        return minWidth(Length.px(StyleValidator.requireNonNegativeFinite(minWidth, "minWidth")));
    }

    public Node minWidth(Length minWidth) {
        ensureMutable();
        Length v = StyleValidator.requireLengthAllowAutoNonNegative(minWidth, "minWidth");
        if (!state.style.minWidth.equals(v)) {
            state.style.minWidth = v;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node minHeight(float minHeight) {
        return minHeight(Length.px(StyleValidator.requireNonNegativeFinite(minHeight, "minHeight")));
    }

    public Node minHeight(Length minHeight) {
        ensureMutable();
        Length v = StyleValidator.requireLengthAllowAutoNonNegative(minHeight, "minHeight");
        if (!state.style.minHeight.equals(v)) {
            state.style.minHeight = v;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node maxSize(float width, float height) {
        return maxWidth(width).maxHeight(height);
    }

    public Node maxSize(Length width, Length height) {
        return maxWidth(width).maxHeight(height);
    }

    public Node maxSize(Length width, float height) {
        return maxWidth(width).maxHeight(height);
    }

    public Node maxSize(float width, Length height) {
        return maxWidth(width).maxHeight(height);
    }

    public Node maxWidth(float maxWidth) {
        return maxWidth(Length.px(StyleValidator.requireNonNegativeFinite(maxWidth, "maxWidth")));
    }

    public Node maxWidth(Length maxWidth) {
        ensureMutable();
        Length v = StyleValidator.requireLengthAllowAutoNonNegative(maxWidth, "maxWidth");
        if (!state.style.maxWidth.equals(v)) {
            state.style.maxWidth = v;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node maxHeight(float maxHeight) {
        return maxHeight(Length.px(StyleValidator.requireNonNegativeFinite(maxHeight, "maxHeight")));
    }

    public Node maxHeight(Length maxHeight) {
        ensureMutable();
        Length v = StyleValidator.requireLengthAllowAutoNonNegative(maxHeight, "maxHeight");
        if (!state.style.maxHeight.equals(v)) {
            state.style.maxHeight = v;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node fill() {
        return fillWidth().fillHeight();
    }

    public Node fillWidth() {
        return widthPercent(100.0f);
    }

    public Node fillHeight() {
        return heightPercent(100.0f);
    }

    public Node aspectRatio(float ratio) {
        ensureMutable();
        float v = StyleValidator.requirePositiveFinite(ratio, "aspectRatio");
        if (Float.isNaN(state.style.aspectRatio) || Float.floatToIntBits(state.style.aspectRatio) != Float.floatToIntBits(v)) {
            state.style.aspectRatio = v;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node aspectRatio(Float ratio) {
        return ratio == null ? clearAspectRatio() : aspectRatio(ratio.floatValue());
    }

    public Node clearAspectRatio() {
        ensureMutable();
        if (!Float.isNaN(state.style.aspectRatio)) {
            state.style.aspectRatio = Float.NaN;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node gap(float all) {
        Length v = Length.px(StyleValidator.requireNonNegativeFinite(all, "gap"));
        return gap(v, v);
    }

    public Node gap(Length all) {
        StyleValidator.requireLengthNoAutoNonNegative(all, "gap");
        return gap(all, all);
    }

    public Node gap(float x, float y) {
        return gapX(x).gapY(y);
    }

    public Node gap(Length x, Length y) {
        return gapX(x).gapY(y);
    }

    public Node gapX(float x) {
        return gapX(Length.px(StyleValidator.requireNonNegativeFinite(x, "gapX")));
    }

    public Node gapX(Length x) {
        ensureMutable();
        Length v = StyleValidator.requireLengthNoAutoNonNegative(x, "gapX");
        if (!state.style.gapX.equals(v)) {
            state.style.gapX = v;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node gapY(float y) {
        return gapY(Length.px(StyleValidator.requireNonNegativeFinite(y, "gapY")));
    }

    public Node gapY(Length y) {
        ensureMutable();
        Length v = StyleValidator.requireLengthNoAutoNonNegative(y, "gapY");
        if (!state.style.gapY.equals(v)) {
            state.style.gapY = v;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node padding(float all) {
        Length v = Length.px(StyleValidator.requireNonNegativeFinite(all, "padding"));
        return padding(v, v, v, v);
    }

    public Node padding(Length all) {
        StyleValidator.requireLengthNoAutoNonNegative(all, "padding");
        return padding(all, all, all, all);
    }

    public Node padding(float vertical, float horizontal) {
        Length v = Length.px(StyleValidator.requireNonNegativeFinite(vertical, "paddingVertical"));
        Length h = Length.px(StyleValidator.requireNonNegativeFinite(horizontal, "paddingHorizontal"));
        return padding(v, h, v, h);
    }

    public Node padding(Length vertical, Length horizontal) {
        StyleValidator.requireLengthNoAutoNonNegative(vertical, "paddingVertical");
        StyleValidator.requireLengthNoAutoNonNegative(horizontal, "paddingHorizontal");
        return padding(vertical, horizontal, vertical, horizontal);
    }

    public Node padding(float top, float right, float bottom, float left) {
        return padding(
            Length.px(StyleValidator.requireNonNegativeFinite(top, "paddingTop")),
            Length.px(StyleValidator.requireNonNegativeFinite(right, "paddingRight")),
            Length.px(StyleValidator.requireNonNegativeFinite(bottom, "paddingBottom")),
            Length.px(StyleValidator.requireNonNegativeFinite(left, "paddingLeft"))
        );
    }

    public Node padding(Length top, Length right, Length bottom, Length left) {
        ensureMutable();
        StyleValidator.requireLengthNoAutoNonNegative(top, "paddingTop");
        StyleValidator.requireLengthNoAutoNonNegative(right, "paddingRight");
        StyleValidator.requireLengthNoAutoNonNegative(bottom, "paddingBottom");
        StyleValidator.requireLengthNoAutoNonNegative(left, "paddingLeft");
        if (!state.style.paddingTop.equals(top)
            || !state.style.paddingRight.equals(right)
            || !state.style.paddingBottom.equals(bottom)
            || !state.style.paddingLeft.equals(left)) {
            state.style.paddingTop = top;
            state.style.paddingRight = right;
            state.style.paddingBottom = bottom;
            state.style.paddingLeft = left;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node paddingTop(float v) {
        return paddingTop(Length.px(StyleValidator.requireNonNegativeFinite(v, "paddingTop")));
    }

    public Node paddingTop(Length v) {
        ensureMutable();
        Length checked = StyleValidator.requireLengthNoAutoNonNegative(v, "paddingTop");
        if (!state.style.paddingTop.equals(checked)) {
            state.style.paddingTop = checked;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node paddingRight(float v) {
        return paddingRight(Length.px(StyleValidator.requireNonNegativeFinite(v, "paddingRight")));
    }

    public Node paddingRight(Length v) {
        ensureMutable();
        Length checked = StyleValidator.requireLengthNoAutoNonNegative(v, "paddingRight");
        if (!state.style.paddingRight.equals(checked)) {
            state.style.paddingRight = checked;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node paddingBottom(float v) {
        return paddingBottom(Length.px(StyleValidator.requireNonNegativeFinite(v, "paddingBottom")));
    }

    public Node paddingBottom(Length v) {
        ensureMutable();
        Length checked = StyleValidator.requireLengthNoAutoNonNegative(v, "paddingBottom");
        if (!state.style.paddingBottom.equals(checked)) {
            state.style.paddingBottom = checked;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node paddingLeft(float v) {
        return paddingLeft(Length.px(StyleValidator.requireNonNegativeFinite(v, "paddingLeft")));
    }

    public Node paddingLeft(Length v) {
        ensureMutable();
        Length checked = StyleValidator.requireLengthNoAutoNonNegative(v, "paddingLeft");
        if (!state.style.paddingLeft.equals(checked)) {
            state.style.paddingLeft = checked;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node border(float all) {
        Length v = Length.px(StyleValidator.requireNonNegativeFinite(all, "border"));
        return border(v, v, v, v);
    }

    public Node border(Length all) {
        StyleValidator.requireLengthNoAutoNonNegative(all, "border");
        return border(all, all, all, all);
    }

    public Node border(float vertical, float horizontal) {
        Length v = Length.px(StyleValidator.requireNonNegativeFinite(vertical, "borderVertical"));
        Length h = Length.px(StyleValidator.requireNonNegativeFinite(horizontal, "borderHorizontal"));
        return border(v, h, v, h);
    }

    public Node border(Length vertical, Length horizontal) {
        StyleValidator.requireLengthNoAutoNonNegative(vertical, "borderVertical");
        StyleValidator.requireLengthNoAutoNonNegative(horizontal, "borderHorizontal");
        return border(vertical, horizontal, vertical, horizontal);
    }

    public Node border(float top, float right, float bottom, float left) {
        return border(
            Length.px(StyleValidator.requireNonNegativeFinite(top, "borderTop")),
            Length.px(StyleValidator.requireNonNegativeFinite(right, "borderRight")),
            Length.px(StyleValidator.requireNonNegativeFinite(bottom, "borderBottom")),
            Length.px(StyleValidator.requireNonNegativeFinite(left, "borderLeft"))
        );
    }

    public Node border(Length top, Length right, Length bottom, Length left) {
        ensureMutable();
        StyleValidator.requireLengthNoAutoNonNegative(top, "borderTop");
        StyleValidator.requireLengthNoAutoNonNegative(right, "borderRight");
        StyleValidator.requireLengthNoAutoNonNegative(bottom, "borderBottom");
        StyleValidator.requireLengthNoAutoNonNegative(left, "borderLeft");
        if (!state.style.borderTop.equals(top)
            || !state.style.borderRight.equals(right)
            || !state.style.borderBottom.equals(bottom)
            || !state.style.borderLeft.equals(left)) {
            state.style.borderTop = top;
            state.style.borderRight = right;
            state.style.borderBottom = bottom;
            state.style.borderLeft = left;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node borderTop(float v) {
        return borderTop(Length.px(StyleValidator.requireNonNegativeFinite(v, "borderTop")));
    }

    public Node borderTop(Length v) {
        ensureMutable();
        Length checked = StyleValidator.requireLengthNoAutoNonNegative(v, "borderTop");
        if (!state.style.borderTop.equals(checked)) {
            state.style.borderTop = checked;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node borderRight(float v) {
        return borderRight(Length.px(StyleValidator.requireNonNegativeFinite(v, "borderRight")));
    }

    public Node borderRight(Length v) {
        ensureMutable();
        Length checked = StyleValidator.requireLengthNoAutoNonNegative(v, "borderRight");
        if (!state.style.borderRight.equals(checked)) {
            state.style.borderRight = checked;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node borderBottom(float v) {
        return borderBottom(Length.px(StyleValidator.requireNonNegativeFinite(v, "borderBottom")));
    }

    public Node borderBottom(Length v) {
        ensureMutable();
        Length checked = StyleValidator.requireLengthNoAutoNonNegative(v, "borderBottom");
        if (!state.style.borderBottom.equals(checked)) {
            state.style.borderBottom = checked;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node borderLeft(float v) {
        return borderLeft(Length.px(StyleValidator.requireNonNegativeFinite(v, "borderLeft")));
    }

    public Node borderLeft(Length v) {
        ensureMutable();
        Length checked = StyleValidator.requireLengthNoAutoNonNegative(v, "borderLeft");
        if (!state.style.borderLeft.equals(checked)) {
            state.style.borderLeft = checked;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node margin(float all) {
        Length v = Length.px(StyleValidator.requireFinite(all, "margin"));
        return margin(v, v, v, v);
    }

    public Node margin(Length all) {
        StyleValidator.requireLengthAllowAutoAllowNegative(all, "margin");
        return margin(all, all, all, all);
    }

    public Node margin(float vertical, float horizontal) {
        Length v = Length.px(StyleValidator.requireFinite(vertical, "marginVertical"));
        Length h = Length.px(StyleValidator.requireFinite(horizontal, "marginHorizontal"));
        return margin(v, h, v, h);
    }

    public Node margin(Length vertical, Length horizontal) {
        StyleValidator.requireLengthAllowAutoAllowNegative(vertical, "marginVertical");
        StyleValidator.requireLengthAllowAutoAllowNegative(horizontal, "marginHorizontal");
        return margin(vertical, horizontal, vertical, horizontal);
    }

    public Node margin(float top, float right, float bottom, float left) {
        return margin(
            Length.px(StyleValidator.requireFinite(top, "marginTop")),
            Length.px(StyleValidator.requireFinite(right, "marginRight")),
            Length.px(StyleValidator.requireFinite(bottom, "marginBottom")),
            Length.px(StyleValidator.requireFinite(left, "marginLeft"))
        );
    }

    public Node margin(Length top, Length right, Length bottom, Length left) {
        ensureMutable();
        StyleValidator.requireLengthAllowAutoAllowNegative(top, "marginTop");
        StyleValidator.requireLengthAllowAutoAllowNegative(right, "marginRight");
        StyleValidator.requireLengthAllowAutoAllowNegative(bottom, "marginBottom");
        StyleValidator.requireLengthAllowAutoAllowNegative(left, "marginLeft");
        if (!state.style.marginTop.equals(top)
            || !state.style.marginRight.equals(right)
            || !state.style.marginBottom.equals(bottom)
            || !state.style.marginLeft.equals(left)) {
            state.style.marginTop = top;
            state.style.marginRight = right;
            state.style.marginBottom = bottom;
            state.style.marginLeft = left;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node marginTop(float v) {
        return marginTop(Length.px(StyleValidator.requireFinite(v, "marginTop")));
    }

    public Node marginTop(Length v) {
        ensureMutable();
        Length checked = StyleValidator.requireLengthAllowAutoAllowNegative(v, "marginTop");
        if (!state.style.marginTop.equals(checked)) {
            state.style.marginTop = checked;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node marginRight(float v) {
        return marginRight(Length.px(StyleValidator.requireFinite(v, "marginRight")));
    }

    public Node marginRight(Length v) {
        ensureMutable();
        Length checked = StyleValidator.requireLengthAllowAutoAllowNegative(v, "marginRight");
        if (!state.style.marginRight.equals(checked)) {
            state.style.marginRight = checked;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node marginBottom(float v) {
        return marginBottom(Length.px(StyleValidator.requireFinite(v, "marginBottom")));
    }

    public Node marginBottom(Length v) {
        ensureMutable();
        Length checked = StyleValidator.requireLengthAllowAutoAllowNegative(v, "marginBottom");
        if (!state.style.marginBottom.equals(checked)) {
            state.style.marginBottom = checked;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node marginLeft(float v) {
        return marginLeft(Length.px(StyleValidator.requireFinite(v, "marginLeft")));
    }

    public Node marginLeft(Length v) {
        ensureMutable();
        Length checked = StyleValidator.requireLengthAllowAutoAllowNegative(v, "marginLeft");
        if (!state.style.marginLeft.equals(checked)) {
            state.style.marginLeft = checked;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node center() {
        ensureMutable();
        if (state.style.display == Display.GRID) {
            if (state.style.justifyItems != Align.CENTER || state.style.alignItems != Align.CENTER) {
                state.style.justifyItems = Align.CENTER;
                state.style.alignItems = Align.CENTER;
                state.invalidateAncestors();
            }
        } else {
            if (state.style.justifyContent != Justify.CENTER || state.style.alignItems != Align.CENTER) {
                state.style.justifyContent = Justify.CENTER;
                state.style.alignItems = Align.CENTER;
                state.invalidateAncestors();
            }
        }
        return this;
    }

    public Node justifyContent(Justify justify) {
        ensureMutable();
        Objects.requireNonNull(justify, "justifyContent must not be null");
        if (state.style.justifyContent != justify) {
            state.style.justifyContent = justify;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node alignItems(Align align) {
        ensureMutable();
        Objects.requireNonNull(align, "alignItems must not be null");
        if (state.style.alignItems != align) {
            state.style.alignItems = align;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node alignSelf(Align align) {
        ensureMutable();
        Objects.requireNonNull(align, "alignSelf must not be null");
        if (state.style.alignSelf != align) {
            state.style.alignSelf = align;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node alignContent(Justify justify) {
        ensureMutable();
        Objects.requireNonNull(justify, "alignContent must not be null");
        if (state.style.alignContent != justify) {
            state.style.alignContent = justify;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node justifyItems(Align align) {
        ensureMutable();
        Objects.requireNonNull(align, "justifyItems must not be null");
        if (state.style.justifyItems != align) {
            state.style.justifyItems = align;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node justifySelf(Align align) {
        ensureMutable();
        Objects.requireNonNull(align, "justifySelf must not be null");
        if (state.style.justifySelf != align) {
            state.style.justifySelf = align;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node textAlign(TextAlign textAlign) {
        ensureMutable();
        Objects.requireNonNull(textAlign, "textAlign must not be null");
        if (state.style.textAlign != textAlign) {
            state.style.textAlign = textAlign;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node grow(float factor) {
        ensureMutable();
        float v = StyleValidator.requireNonNegativeFinite(factor, "grow");
        Length nextBasis = state.style.flexBasis.isAuto() ? Length.percent(0.0f) : state.style.flexBasis;
        if (Float.floatToIntBits(state.style.flexGrow) != Float.floatToIntBits(v)
            || !state.style.flexBasis.equals(nextBasis)) {
            state.style.flexGrow = v;
            state.style.flexBasis = nextBasis;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node flexGrow(float flexGrow) {
        ensureMutable();
        float v = StyleValidator.requireNonNegativeFinite(flexGrow, "flexGrow");
        if (Float.floatToIntBits(state.style.flexGrow) != Float.floatToIntBits(v)) {
            state.style.flexGrow = v;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node flexShrink(float flexShrink) {
        ensureMutable();
        float v = StyleValidator.requireNonNegativeFinite(flexShrink, "flexShrink");
        if (Float.floatToIntBits(state.style.flexShrink) != Float.floatToIntBits(v)) {
            state.style.flexShrink = v;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node flexBasis(float px) {
        return flexBasis(Length.px(StyleValidator.requireNonNegativeFinite(px, "flexBasis")));
    }

    public Node flexBasis(Length flexBasis) {
        ensureMutable();
        Length v = StyleValidator.requireLengthAllowAutoNonNegative(flexBasis, "flexBasis");
        if (!state.style.flexBasis.equals(v)) {
            state.style.flexBasis = v;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node absolute() {
        ensureMutable();
        if (state.style.position != Position.ABSOLUTE) {
            state.style.position = Position.ABSOLUTE;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node relative() {
        ensureMutable();
        if (state.style.position != Position.RELATIVE) {
            state.style.position = Position.RELATIVE;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node inset(float all) {
        Length v = Length.px(StyleValidator.requireFinite(all, "inset"));
        return inset(v, v, v, v);
    }

    public Node inset(Length all) {
        StyleValidator.requireLengthAllowAutoAllowNegative(all, "inset");
        return inset(all, all, all, all);
    }

    public Node inset(float vertical, float horizontal) {
        Length v = Length.px(StyleValidator.requireFinite(vertical, "insetVertical"));
        Length h = Length.px(StyleValidator.requireFinite(horizontal, "insetHorizontal"));
        return inset(v, h, v, h);
    }

    public Node inset(Length vertical, Length horizontal) {
        StyleValidator.requireLengthAllowAutoAllowNegative(vertical, "insetVertical");
        StyleValidator.requireLengthAllowAutoAllowNegative(horizontal, "insetHorizontal");
        return inset(vertical, horizontal, vertical, horizontal);
    }

    public Node inset(float top, float right, float bottom, float left) {
        return inset(
            Length.px(StyleValidator.requireFinite(top, "top")),
            Length.px(StyleValidator.requireFinite(right, "right")),
            Length.px(StyleValidator.requireFinite(bottom, "bottom")),
            Length.px(StyleValidator.requireFinite(left, "left"))
        );
    }

    public Node inset(Length top, Length right, Length bottom, Length left) {
        ensureMutable();
        StyleValidator.requireLengthAllowAutoAllowNegative(top, "top");
        StyleValidator.requireLengthAllowAutoAllowNegative(right, "right");
        StyleValidator.requireLengthAllowAutoAllowNegative(bottom, "bottom");
        StyleValidator.requireLengthAllowAutoAllowNegative(left, "left");
        if (!state.style.insetTop.equals(top)
            || !state.style.insetRight.equals(right)
            || !state.style.insetBottom.equals(bottom)
            || !state.style.insetLeft.equals(left)) {
            state.style.insetTop = top;
            state.style.insetRight = right;
            state.style.insetBottom = bottom;
            state.style.insetLeft = left;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node top(float top) {
        return top(Length.px(StyleValidator.requireFinite(top, "top")));
    }

    public Node top(Length top) {
        ensureMutable();
        Length v = StyleValidator.requireLengthAllowAutoAllowNegative(top, "top");
        if (!state.style.insetTop.equals(v)) {
            state.style.insetTop = v;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node right(float right) {
        return right(Length.px(StyleValidator.requireFinite(right, "right")));
    }

    public Node right(Length right) {
        ensureMutable();
        Length v = StyleValidator.requireLengthAllowAutoAllowNegative(right, "right");
        if (!state.style.insetRight.equals(v)) {
            state.style.insetRight = v;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node bottom(float bottom) {
        return bottom(Length.px(StyleValidator.requireFinite(bottom, "bottom")));
    }

    public Node bottom(Length bottom) {
        ensureMutable();
        Length v = StyleValidator.requireLengthAllowAutoAllowNegative(bottom, "bottom");
        if (!state.style.insetBottom.equals(v)) {
            state.style.insetBottom = v;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node left(float left) {
        return left(Length.px(StyleValidator.requireFinite(left, "left")));
    }

    public Node left(Length left) {
        ensureMutable();
        Length v = StyleValidator.requireLengthAllowAutoAllowNegative(left, "left");
        if (!state.style.insetLeft.equals(v)) {
            state.style.insetLeft = v;
            state.invalidateAncestors();
        }
        return this;
    }

    public Node columnTracks(Track... tracks) {
        return editStyle(b -> b.columnTracks(tracks));
    }

    public Node rowTracks(Track... tracks) {
        return editStyle(b -> b.rowTracks(tracks));
    }

    public Node columns(int count) {
        return editStyle(b -> b.columns(count));
    }

    public Node gridColumnSpan(int count) {
        return editStyle(b -> b.gridColumnSpan(count));
    }

    public Node gridRowSpan(int count) {
        return editStyle(b -> b.gridRowSpan(count));
    }

    // ---- Measurement & Layout Computation ----

    /**
     * Returns this node's current {@link Measure} callback, or {@code null} if none is set.
     *
     * @return current measure callback or {@code null}
     */
    public Measure measure() {
        return state.measure;
    }

    /**
     * Sets or clears this node's {@link Measure} callback.
     * <p>
     * A non-null {@code measure} is only permitted when {@link #children()} is empty and
     * {@code style().display() != Display.GRID}. Changing the callback automatically invalidates
     * measurement and ancestor caches.
     *
     * @param measure measurement callback, or {@code null} to clear
     * @return {@code this}
     */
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

    /**
     * Marks this node's measurement as stale and invalidates caches along its ancestor chain.
     *
     * @return {@code this}
     */
    public Node invalidateMeasure() {
        ensureMutable();
        state.invalidateMeasureAndAncestors();
        return this;
    }

    /**
     * Computes layout using {@link AvailableSpace#maxContent()} on both axes.
     *
     * @return published root layout snapshot
     */
    public Layout computeLayout() {
        return computeLayout(AvailableSpace.maxContent(), AvailableSpace.maxContent(), LayoutOptions.DEFAULT);
    }

    /**
     * Computes layout with finite available dimensions and default rounding.
     *
     * @param availableWidth  non-negative finite available width
     * @param availableHeight non-negative finite available height
     * @return published root layout snapshot
     */
    public Layout computeLayout(float availableWidth, float availableHeight) {
        return computeLayout(
            AvailableSpace.available(availableWidth),
            AvailableSpace.available(availableHeight),
            LayoutOptions.DEFAULT
        );
    }

    /**
     * Computes layout with the given available space constraints and default rounding.
     *
     * @param width  available width constraint
     * @param height available height constraint
     * @return published root layout snapshot
     */
    public Layout computeLayout(AvailableSpace width, AvailableSpace height) {
        return computeLayout(width, height, LayoutOptions.DEFAULT);
    }

    /**
     * Computes layout with the given available space constraints and options.
     *
     * @param width   available width constraint
     * @param height  available height constraint
     * @param options per-invocation layout options
     * @return published root layout snapshot
     */
    public Layout computeLayout(AvailableSpace width, AvailableSpace height, LayoutOptions options) {
        Objects.requireNonNull(width, "width must not be null");
        Objects.requireNonNull(height, "height must not be null");
        Objects.requireNonNull(options, "options must not be null");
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

        if (state.rootClean
            && width.equals(state.lastRootAvailableWidth)
            && height.equals(state.lastRootAvailableHeight)) {
            if (options.round() == state.lastRootRound && state.publishedFinal != null) {
                return state.publishedFinal;
            }
            if (state.publishedUnrounded != null) {
                LayoutTransaction tx = new LayoutTransaction(state);
                try {
                    tx.begin();
                    publishFromUnrounded(tx, state, options.round());
                    tx.commit();
                    state.lastRootRound = options.round();
                    return state.publishedFinal;
                } catch (RuntimeException | Error ex) {
                    tx.rollback();
                    throw ex;
                }
            }
        }

        LayoutTransaction tx = new LayoutTransaction(state);
        try {
            tx.begin();
            computeLayoutInternal(tx, state, width, height, options.round());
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

    /**
     * Returns whether this node has a published layout snapshot.
     *
     * @return {@code true} if {@link #layout()} and {@link #unroundedLayout()} are available
     */
    public boolean hasLayout() {
        return state.publishedFinal != null;
    }

    /**
     * Returns the most recently published layout snapshot.
     *
     * @return published layout
     * @throws IllegalStateException if layout has not yet been computed for this node
     */
    public Layout layout() {
        if (state.publishedFinal == null) {
            throw new IllegalStateException("Node has no published layout yet");
        }
        return state.publishedFinal;
    }

    /**
     * Returns the unrounded layout snapshot from the most recent successful layout.
     *
     * @return published unrounded layout
     * @throws IllegalStateException if layout has not yet been computed for this node
     */
    public Layout unroundedLayout() {
        if (state.publishedUnrounded == null) {
            throw new IllegalStateException("Node has no published layout yet");
        }
        return state.publishedUnrounded;
    }

    /**
     * Returns this node's absolute x-coordinate relative to its root by summing {@link Layout#x()}
     * along its ancestor chain.
     *
     * @return absolute x-coordinate in pixels
     * @throws IllegalStateException if this node or any ancestor has no published layout
     */
    public float absoluteX() {
        float x = 0.0f;
        NodeState cur = state;
        while (cur != null) {
            if (cur.publishedFinal == null) {
                throw new IllegalStateException("Node or ancestor has no published layout yet");
            }
            x += cur.publishedFinal.x();
            cur = cur.parent;
        }
        return x;
    }

    /**
     * Returns this node's absolute y-coordinate relative to its root by summing {@link Layout#y()}
     * along its ancestor chain.
     *
     * @return absolute y-coordinate in pixels
     * @throws IllegalStateException if this node or any ancestor has no published layout
     */
    public float absoluteY() {
        float y = 0.0f;
        NodeState cur = state;
        while (cur != null) {
            if (cur.publishedFinal == null) {
                throw new IllegalStateException("Node or ancestor has no published layout yet");
            }
            y += cur.publishedFinal.y();
            cur = cur.parent;
        }
        return y;
    }

    /**
     * Returns this node's absolute border-box bounds relative to its root using published
     * {@link #layout()} snapshots.
     *
     * @return absolute border-box rectangle
     * @throws IllegalStateException if this node or any ancestor has no published layout
     */
    public Rect absoluteBounds() {
        if (state.publishedFinal == null) {
            throw new IllegalStateException("Node has no published layout yet");
        }
        float x = 0.0f;
        float y = 0.0f;
        NodeState cur = state;
        while (cur != null) {
            if (cur.publishedFinal == null) {
                throw new IllegalStateException("Node or ancestor has no published layout yet");
            }
            x += cur.publishedFinal.x();
            y += cur.publishedFinal.y();
            cur = cur.parent;
        }
        return new Rect(x, y, state.publishedFinal.width(), state.publishedFinal.height());
    }

    /**
     * Returns this node's absolute border-box bounds relative to its root using published
     * {@link #unroundedLayout()} snapshots.
     *
     * @return unrounded absolute border-box rectangle
     * @throws IllegalStateException if this node or any ancestor has no published layout
     */
    public Rect unroundedAbsoluteBounds() {
        if (state.publishedUnrounded == null) {
            throw new IllegalStateException("Node has no published layout yet");
        }
        float x = 0.0f;
        float y = 0.0f;
        NodeState cur = state;
        while (cur != null) {
            if (cur.publishedUnrounded == null) {
                throw new IllegalStateException("Node or ancestor has no published layout yet");
            }
            x += cur.publishedUnrounded.x();
            y += cur.publishedUnrounded.y();
            cur = cur.parent;
        }
        return new Rect(x, y, state.publishedUnrounded.width(), state.publishedUnrounded.height());
    }

    /**
     * Returns this node's layout revision counter, starting at {@code 0} and incrementing
     * only when its published {@link #layout()} changes.
     *
     * @return layout revision
     */
    public long layoutRevision() {
        return state.layoutRevision;
    }

    private static void computeLayoutInternal(
        LayoutTransaction tx,
        NodeState root,
        AvailableSpace width,
        AvailableSpace height,
        boolean round
    ) {
        dev.aika.guil.internal.LayoutEngine.computeRootLayout(tx, root, width, height, round);
    }

    private static void publishFromUnrounded(LayoutTransaction tx, NodeState root, boolean round) {
        dev.aika.guil.internal.Rounding.publish(tx, root, round);
    }
}
