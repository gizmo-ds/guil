package dev.aika.guil.ui;

import dev.aika.guil.Align;
import dev.aika.guil.Layout;
import dev.aika.guil.Node;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Single-selection tree. Indices count every item in preorder, including hidden descendants.
 * Collapsing a branch preserves both selection and descendant expansion. The indicator toggles
 * the branch independently of the row's selection. For large trees, enable {@link #virtualize(int)}
 * before mounting and set a bounded height. Virtual rows are recreated when they reenter the window;
 * bind stateful factory content to external state.
 */
public final class Tree extends FluentNode<Tree> {
    /** Immutable description. Use factories returning fresh nodes when repeating an item. */
    public record Item(TextContent label, List<Item> children,
                       Supplier<? extends UiNode> prefix, Supplier<? extends UiNode> suffix) {
        public Item(TextContent label, List<Item> children) { this(label, children, null, null); }
        public Item(String label, Item... children) { this(RichText.plain(label), children); }
        public Item(TextContent label, Item... children) { this(label, List.of(children)); }

        public Item {
            Objects.requireNonNull(label, "label must not be null");
            children = List.copyOf(children);
        }

        /** Places a detached component between the disclosure indicator and the label. */
        public Item prefix(UiNode node) { return prefix(single(node)); }

        /** Creates the leading component when its row enters the mounted window. */
        public Item prefix(Supplier<? extends UiNode> factory) {
            return new Item(label, children, Objects.requireNonNull(factory), suffix);
        }

        /** Aligns a detached component to the row's inline end. */
        public Item suffix(UiNode node) { return suffix(single(node)); }

        /** Creates the trailing component when its row enters the mounted window. */
        public Item suffix(Supplier<? extends UiNode> factory) {
            return new Item(label, children, prefix, Objects.requireNonNull(factory));
        }

        private static Supplier<UiNode> single(UiNode node) {
            Objects.requireNonNull(node, "node must not be null");
            return () -> node;
        }
    }

    /** Paints a full row beneath its indicator and label. */
    @FunctionalInterface
    public interface RowPainter {
        void paint(PaintContext context, int index, boolean selected);
    }

    /** Paints the leading slot of a branch. Use {@code context.node().isRtl()} for direction. */
    @FunctionalInterface
    public interface IndicatorPainter {
        void paint(PaintContext context, boolean expanded);
    }

    /** One connector in tree coordinates. Index identifies the parent for a trunk or the child for an arm. */
    public record Line(int index, UiRect bounds, boolean vertical, int color) { }

    /** Replaces the default fill for a connector, clipped to the visible tree. */
    @FunctionalInterface
    public interface LinePainter {
        void paint(PaintContext context, Line line);
    }

    private final TreeIndex model;
    private final Map<Integer, TextContent> labels = new HashMap<>();
    private final Map<Integer, State<Boolean>> expansionBindings = new HashMap<>();
    private Viewport viewport;
    private FixedRows fixed;
    private int overscan = FixedRows.DEFAULT_OVERSCAN;
    // Sparse in virtual mode: entries are cleared as soon as their row leaves the window.
    private final Row[] rows;
    private int selection = -1;
    private boolean showLines;
    private int indent = -1;
    private int leafIndent = -1;
    private Row pressed;
    private boolean pressedIndicator;
    private State<Integer> boundState;
    private Consumer<Integer> onChange;
    private BiConsumer<Integer, Boolean> onExpand;

    Tree(Item... roots) {
        super(Node.column().minWidth(0), List.of(), false);
        model = new TreeIndex(roots);
        rows = new Row[model.size()];
        styleType("tree");
        registerParts("line");
        attribute("role", "tree");
    }

    /** Enables a built-in fixed-height viewport. Choose the mode before mounting the tree. */
    public Tree virtualize(int rowHeight) {
        checkMutation();
        if (fixed != null && fixed.height() == rowHeight) return this;
        if (viewport == null && (runtime != null || !children.isEmpty())) {
            throw new IllegalStateException("Choose virtual scrolling before mounting Tree");
        }
        fixed = new FixedRows(rowHeight);
        if (viewport == null) {
            viewport = new Viewport();
            viewport.inputEnabled(!disabled);
        } else {
            for (UiNode row : viewport.children) row.syncLayoutStyle();
            viewport.invalidateWindow();
        }
        return this;
    }

    public int rowHeight() { return fixed == null ? 0 : fixed.height(); }

    /** Extra rows mounted above and below the visible window. */
    public Tree overscan(int count) {
        checkMutation();
        if (count < 0) throw new IllegalArgumentException("overscan must be non-negative");
        if (overscan != count) {
            overscan = count;
            if (viewport != null) viewport.invalidateWindow();
        }
        return this;
    }

    public int overscan() { return overscan; }

    // Defer slot factories until the fluent configuration has selected a rendering mode.
    private void prepareChildren() {
        if (!children.isEmpty()) return;
        if (viewport != null) replaceChildrenInternal(List.of(viewport));
        else if (rows.length > 0) {
            for (int i = 0; i < rows.length; i++) rows[i] = createRow(i);
            replaceChildrenInternal(Arrays.asList(rows));
        }
    }

    @Override void bind(UiRuntime owner) {
        prepareChildren();
        super.bind(owner);
    }

    private Row createRow(int index) {
        Item item = model.item(index);
        int depth = model.depth(index);
        Node spacerLayout = Node.leaf().flexShrink(0);
        Node indicatorLayout = Node.leaf().alignSelf(Align.STRETCH).flexShrink(0);
        // Virtual rows enter after metrics are resolved; include widths in the initial style snapshot.
        if (indent >= 0) {
            spacerLayout.width(depth * indent);
            indicatorLayout.width(indicatorWidth(model.branch(index)));
        }
        UiNode spacer = new UiNode(spacerLayout, List.of(), false);
        Indicator indicator = new Indicator(indicatorLayout);
        UiNode label = Labels.create(labels.isEmpty() ? item.label() : labels.getOrDefault(index, item.label()));
        UiNode prefix = slot(item.prefix());
        UiNode suffix = slot(item.suffix());
        if (suffix != null) label.defaultStyle(s -> s.flexGrow(1).minWidth(0).clip());
        List<UiNode> content = new ArrayList<>(5);
        content.add(spacer);
        content.add(indicator);
        if (prefix != null) content.add(prefix);
        content.add(label);
        if (suffix != null) content.add(suffix);
        Row row = new Row(index, depth, model.end(index), indicator, prefix, label, suffix, content);
        row.expanded = model.expanded(index);
        row.partOf(this, "row");
        indicator.partOf(this, "indicator");
        if (prefix != null) prefix.partOf(this, "prefix").inputEnabled(!disabled);
        label.partOf(this, "label");
        if (suffix != null) suffix.partOf(this, "suffix").inputEnabled(!disabled);
        if (row.branch()) row.attribute("aria-expanded", Boolean.toString(row.expanded));
        if (selection == index) row.attribute("aria-selected", "true");
        if (viewport == null) {
            int parent = model.parent(index);
            if (parent >= 0 && (!rows[parent].visible || !rows[parent].expanded)) row.visible(false);
        }
        return row;
    }

    private static UiNode slot(Supplier<? extends UiNode> factory) {
        if (factory == null) return null;
        UiNode child = Objects.requireNonNull(factory.get(), "Tree slot must not return null");
        if (child.parent != null || child.runtime != null) {
            throw new IllegalArgumentException("Tree slots require a fresh, detached node per item");
        }
        return new Slot(child);
    }

    private static final class Slot extends UiNode {
        Slot(UiNode child) {
            super(Node.row(child.layout).flexShrink(0), List.of(child), false);
        }

        Row row() { return (Row) parent; }

        @Override UiNode navigationTargetFor(UiNode child) {
            return child instanceof Checkbox && row().primaryCheckbox() == child && runtime.isFocusable(partOwner)
                ? partOwner : child;
        }
    }

    @Override Tree self() { return this; }
    @Override void onMount(UiRuntime owner) { owner.trackThemeLayout(this); }

    @Override void applyMetrics(UiMetrics metrics) {
        if (indent == metrics.treeIndent()) return;
        indent = metrics.treeIndent();
        for (UiNode node : mountedRows()) applyIndent((Row) node);
    }

    private List<UiNode> mountedRows() { return viewport == null ? children : viewport.children; }

    private int indicatorWidth(boolean branch) { return branch || leafIndent < 0 ? indent : leafIndent; }

    private void applyIndent(Row row) {
        applyWidth(row.children.get(0), row.depth * indent);
        applyWidth(row.indicator, indicatorWidth(row.branch()));
    }

    private static void applyWidth(UiNode node, int width) {
        UiStyle base = node.baseStyle();
        node.applyStyle(base.toBuilder().width(width).restoreDeclarations(base).build());
    }

    public Tree label(int index, String label) { return label(index, RichText.plain(label)); }

    public Tree label(int index, TextContent label) {
        Row row = rows[Objects.checkIndex(index, rows.length)];
        checkMutation();
        labels.put(index, Objects.requireNonNull(label, "label must not be null"));
        if (row != null) row.label = Labels.update(row, row.label, label);
        return this;
    }

    public <T> Tree label(int index, ReadOnlyState<T> state, Function<? super T, String> formatter) {
        return labelContent(index, state, Labels.plain(formatter));
    }

    public <T> Tree labelContent(int index, ReadOnlyState<T> state, Function<? super T, ? extends TextContent> formatter) {
        Objects.checkIndex(index, rows.length);
        Objects.requireNonNull(formatter, "formatter must not be null");
        bindReplacing("label:" + index, state, value -> label(index, formatter.apply(value)));
        return this;
    }

    /** Width reserved before a leaf's prefix or label, in logical pixels. -1 follows the theme's tree indent. */
    public int leafIndent() { return leafIndent; }

    /** Sets the empty disclosure slot on leaves without moving branch arrows or changing the depth step. */
    public Tree leafIndent(int pixels) {
        checkMutation();
        if (pixels < -1) throw new IllegalArgumentException("leafIndent must be at least -1");
        if (leafIndent == pixels) return this;
        leafIndent = pixels;
        if (indent >= 0) {
            for (UiNode node : mountedRows()) {
                Row row = (Row) node;
                if (!row.branch()) applyWidth(row.indicator, indicatorWidth(false));
            }
        }
        return this;
    }

    public Tree leafIndent(ReadOnlyState<Integer> state) {
        bindReplacing("leafIndent", state, value -> leafIndent(value == null ? -1 : value));
        return this;
    }

    /** Whether to draw parent-child connectors. Off by default. */
    public boolean showLines() { return showLines; }

    public Tree showLines(boolean show) {
        checkMutation();
        showLines = show;
        return this;
    }

    public Tree showLines(ReadOnlyState<Boolean> state) {
        bindReplacing("showLines", state, value -> showLines(Boolean.TRUE.equals(value)));
        return this;
    }

    /** The selected preorder index, or -1 for no selection. */
    public int selectedIndex() { return selection; }

    /** Selects or clears (-1) without notifying the user listener. */
    public Tree selectedIndex(int index) {
        checkMutation();
        if (index != -1) Objects.checkIndex(index, rows.length);
        if (index == selection) return this;
        if (selection >= 0 && rows[selection] != null) rows[selection].attribute("aria-selected", null);
        selection = index;
        if (index >= 0 && rows[index] != null) rows[index].attribute("aria-selected", "true");
        return this;
    }

    public Tree selectedIndex(State<Integer> state) {
        bindReplacing("selectedIndex", state, index -> {
            if (index != null && index >= -1 && index < rows.length) selectedIndex(index);
        });
        boundState = state;
        return this;
    }

    /** Called only for user selection changes. */
    public Tree onChange(Consumer<Integer> listener) {
        checkMutation();
        onChange = Objects.requireNonNull(listener, "listener must not be null");
        return this;
    }

    public boolean expanded(int index) { return model.expanded(Objects.checkIndex(index, rows.length)); }

    /** Changes a branch without notifying the user listener. Leaves always remain collapsed. */
    public Tree expanded(int index, boolean expanded) {
        checkMutation();
        Row row = rows[Objects.checkIndex(index, rows.length)];
        if (!model.branch(index) || model.expanded(index) == expanded) return this;
        model.expanded(index, expanded);
        if (viewport != null) viewport.invalidateWindow();
        if (row == null) return this;
        row.expanded = expanded;
        row.attribute("aria-expanded", Boolean.toString(expanded));
        if (viewport == null && row.visible) {
            // Descendants of a collapsed child are already hidden.
            for (int i = index + 1; i < row.end;) {
                Row child = rows[i];
                child.visible(expanded);
                i = child.expanded ? i + 1 : child.end;
            }
        }
        return this;
    }

    public Tree expanded(int index, State<Boolean> state) {
        Objects.checkIndex(index, rows.length);
        bindReplacing("expanded:" + index, state, value -> expanded(index, Boolean.TRUE.equals(value)));
        expansionBindings.put(index, state);
        return this;
    }

    /** Called with the index and new expansion state after a user toggle. */
    public Tree onExpand(BiConsumer<Integer, Boolean> listener) {
        checkMutation();
        onExpand = Objects.requireNonNull(listener, "listener must not be null");
        return this;
    }

    public Tree disabled(boolean disabled) {
        if (this.disabled == disabled) return this;
        setDisabled(disabled);
        if (viewport != null) viewport.inputEnabled(!disabled);
        for (UiNode node : mountedRows()) {
            Row row = (Row) node;
            if (row.prefix != null) row.prefix.inputEnabled(!disabled);
            if (row.suffix != null) row.suffix.inputEnabled(!disabled);
        }
        return this;
    }

    public Tree disabled(ReadOnlyState<Boolean> state) {
        bindReplacing("disabled", state, value -> disabled(Boolean.TRUE.equals(value)));
        return this;
    }

    public boolean disabled() { return disabled; }

    private void toggle(int index) {
        boolean next = !model.expanded(index);
        expanded(index, next);
        State<Boolean> binding = expansionBindings.get(index);
        if (binding != null) binding.set(next);
        if (onExpand != null) onExpand.accept(index, next);
    }

    private void select(int index) {
        if (selection == index) return;
        selectedIndex(index);
        if (boundState != null) boundState.set(index);
        if (onChange != null) onChange.accept(index);
    }

    private Row targetAt(double x, double y) {
        double hx = hostX(x), hy = hostY(y);
        List<UiNode> mounted = mountedRows();
        for (int i = 0; i < mounted.size();) {
            Row row = (Row) mounted.get(i);
            if (row.isEffectivelyVisible() && row.containsPointer(hx, hy)
                    && !"none".equals(row.style.property("pointer-events", String.class))) return row;
            i = viewport != null || row.expanded ? i + 1 : row.end;
        }
        return null;
    }

    @Override CursorShape defaultCursor(double x, double y) {
        return targetAt(x, y) == null ? CursorShape.DEFAULT : CursorShape.POINTER;
    }

    @Override boolean isFocusableNode() { return rows.length > 0; }

    // Use the runtime's topmost hit path, including transforms, overlays and scrollbar interception.
    private Row hoveredRow() {
        UiNode child = runtime.interactionChild(viewport == null ? this : viewport, CssData.HOVER);
        return child instanceof Row row && !"none".equals(row.style.property("pointer-events", String.class)) ? row : null;
    }

    private boolean overIndicator(Row row) {
        return row.branch() && runtime.interactionChild(row, CssData.HOVER) == row.indicator;
    }

    @Override boolean onMouseDown(double x, double y, int button) {
        return !disabled && button == 0 && hoveredRow() != null;
    }

    @Override void onMouseCapture(int button) {
        if (button != 0) return;
        pressed = hoveredRow();
        pressedIndicator = pressed != null && overIndicator(pressed);
    }

    @Override void onMouseCancel(int button) { pressed = null; }

    @Override boolean onMouseUp(double x, double y, int button, boolean inside) {
        Row row = pressed;
        pressed = null;
        if (!inside || disabled || button != 0 || row == null || hoveredRow() != row) return false;
        if (pressedIndicator != overIndicator(row)) return false;
        runtime.feedback(UiHost.Feedback.BUTTON_CLICK, this);
        if (pressedIndicator) toggle(row.index);
        else select(row.index);
        return true;
    }

    private int activeIndex() {
        if (selection < 0) return 0;
        if (viewport == null && rows[selection].visible) return selection;
        return model.at(model.rank(selection));
    }

    @Override boolean onKeyDown(UiKey key, int modifiers) {
        if (disabled || rows.length == 0) return false;
        // After a pointer click, resume navigation at the checkbox's own row, not the old selection.
        UiNode focus = runtime.focused();
        Row source = focus instanceof Checkbox && focus.parent instanceof Slot slot ? slot.row() : null;
        int index = source == null ? activeIndex() : source.index;
        boolean initial = source == null && selection < 0;
        int target = index;
        switch (key) {
            case HOME -> target = 0;
            case END -> target = model.at(model.visibleCount() - 1);
            case UP -> target = model.at(initial ? model.visibleCount() - 1 : Math.max(0, model.rank(index) - 1));
            case DOWN -> {
                int next = model.expanded(index) ? index + 1 : model.end(index);
                if (!initial && next < rows.length) target = next;
            }
            case LEFT, RIGHT -> {
                boolean forward = (key == UiKey.RIGHT) != isRtl();
                if (model.branch(index) && forward != model.expanded(index)) {
                    if (source != null) {
                        runtime.focus(this, true);
                        select(index);
                        if (runtime == null || disabled) return true;
                    }
                    toggle(index);
                    return true;
                }
                if (forward && model.expanded(index)) target++;
                if (!forward && model.parent(index) >= 0) target = model.parent(index);
            }
            case ENTER, SPACE -> { }
            default -> { return false; }
        }
        if (source != null) runtime.focus(this, true);
        if (viewport != null) {
            viewport.revealRank(model.rank(target));
            if (runtime == null || disabled) return true;
        } else {
            for (UiNode p = parent; p != null; p = p.parent) {
                if (p instanceof ScrollView scroll) { scroll.scrollIntoView(rows[target]); break; }
            }
        }
        if (key == UiKey.SPACE && rows[target] != null) {
            Checkbox box = rows[target].primaryCheckbox();
            if (box != null) return box.onKeyDown(key, modifiers);
        }
        select(target);
        return true;
    }

    /** The layout tree holds just the current slice; the scroll range represents the entire visible index. */
    private final class Viewport extends ScrollView {
        private int first;
        private float pitch;
        private boolean invalid = true;

        Viewport() {
            super(false, true);
            style(s -> s.fillWidth().flexGrow(1).flexBasis(0).minHeight(0));
        }

        void invalidateWindow() {
            invalid = true;
            markDirty();
        }

        @Override void syncLayoutStyle() {
            super.syncLayoutStyle();
            FixedRows.configureContent(childContainerLayout(), Math.max(0, pitch - fixed.height()));
        }

        @Override int measuredContentHeight(Layout content) {
            pitch = fixed.pitch(Tree.this.style.layoutStyle().gapY(), content);
            return fixed.contentHeight(model.visibleCount(), pitch, content);
        }

        @Override int childOriginOffsetY() {
            return super.childOriginOffsetY() + Math.round(first * pitch);
        }

        @Override void onAfterLayout() { runtime.afterGeometry(this); }

        @Override void onGeometryReady() {
            if (runtime == null) return;
            int count = model.visibleCount();
            float gap = pitch - fixed.height();
            if (childContainerLayout().style().gapY().pixels() != gap) {
                FixedRows.configureContent(childContainerLayout(), gap);
                markDirty();
            }
            int start = 0, end = 0;
            if (!visibleBounds.isEmpty() && count > 0) {
                long origin = (long) bounds.top() + super.childOriginOffsetY() + paddingTop();
                start = fixed.first(count, pitch, visibleBounds.top() - origin, overscan);
                end = fixed.end(count, pitch, visibleBounds.bottom() - origin, overscan);
            }
            if (!invalid && start == first && end - start == children.size()) return;
            invalid = false;
            first = start;
            List<Row> window = new ArrayList<>(end - start);
            int index = start < end ? model.at(start) : -1;
            for (int rank = start; rank < end; rank++) {
                Row row = rows[index];
                if (row == null) row = rows[index] = createRow(index);
                window.add(row);
                index = row.expanded ? index + 1 : row.end;
            }
            List<UiNode> old = children();
            replaceChildrenInternal(window);
            for (UiNode node : old) {
                if (node.parent == this) continue;
                Row row = (Row) node;
                rows[row.index] = null;
                if (pressed == row) pressed = null;
                // Release caller-owned nodes after unmount, so a direct slot can be attached again.
                if (row.prefix != null) row.prefix.replaceChildrenInternal(List.of());
                if (row.suffix != null) row.suffix.replaceChildrenInternal(List.of());
            }
        }

        private int paddingTop() { return Math.round(childContainerLayout().layout().padding().top()); }

        void revealRank(int rank) {
            // The row may not mount until every enclosing scroll view has revealed its slice.
            for (UiNode p = this; p != null; p = p.parent) {
                if (!(p instanceof ScrollView scroll)) continue;
                int top = bounds.top() + super.childOriginOffsetY() + paddingTop() + Math.round(rank * pitch);
                UiRect row = new UiRect(bounds.left(), top, bounds.right(), top + fixed.height());
                if (scroll != this) row = clipChildrenTo(row);
                if (!scroll.revealChild(this, row, null)) return;
                runtime.ensureGeometryReady();
                if (runtime == null || Tree.this.disabled) return;
            }
        }

        // Trunks crossing the window start belong to ancestors that may not have a mounted row.
        void paintWindow(PaintContext context, int width, int color) {
            if (children.isEmpty()) return;
            Row head = (Row) children.get(0);
            boolean rtl = isRtl();
            int start = rtl ? head.indicator.bounds.right() : head.indicator.bounds.left();
            for (int ancestor = model.parent(head.index); ancestor >= 0; ancestor = model.parent(ancestor)) {
                int distance = (head.depth - model.depth(ancestor)) * indent;
                int x = rtl ? start + distance - indent + indent / 2 : start - distance + indent / 2;
                paintTrunk(context, ancestor, x - width / 2, bounds.top(), width, color);
            }
            for (int i = 0; i < children.size(); i++) {
                Row row = (Row) children.get(i);
                UiRect slot = row.indicator.bounds;
                int center = slot.top() + slot.height() / 2;
                int parent = model.parent(row.index);
                if (parent >= 0) {
                    int x = (rtl ? slot.right() + indent / 2 : slot.left() - indent + indent / 2) - width / 2;
                    paintArm(context, row, x, center - width / 2, width, color);
                }
                if (row.expanded) {
                    int x = slot.left() + slot.width() / 2 - width / 2;
                    paintTrunk(context, row.index, x, center + Math.min(6, slot.height() / 2), width, color);
                }
            }
        }

        private void paintTrunk(PaintContext context, int index, int x, int top, int width, int color) {
            int last = model.lastChild(index);
            if (last < ((Row) children.get(0)).index) return;
            Row tail = rows[last];
            int bottom = tail == null ? bounds.bottom() : tail.indicator.bounds.top()
                + tail.indicator.bounds.height() / 2 - width / 2 + width;
            paintLine(context, index, true, color, x, top, x + width, bottom);
        }
    }

    @Override void paintOverlay(PaintContext context) {
        if (!showLines) return;
        UiStyle style = partStyle("line");
        int width = ControlPart.size(style, true, indent, 1);
        if (width == 0 || "hidden".equals(style.property("visibility", String.class))) return;
        int color = style.backgroundColor() != null ? style.backgroundColor() : context.theme().treeLineColor();
        UiRect clip = viewport == null ? context.visibleBounds() : viewport.visibleBounds;
        if (clip.isEmpty()) return;
        PaintCanvas canvas = context.canvas();
        canvas.pushClip(clip.left(), clip.top(), clip.right(), clip.bottom());
        try {
            if (viewport != null) {
                viewport.paintWindow(context, width, color);
                return;
            }
            for (int i = 0; i < rows.length;) {
                Row row = rows[i];
                if (row.expanded && row.isEffectivelyVisible()) paintBranch(context, row, width, color);
                i = row.expanded ? i + 1 : row.end;
            }
        } finally {
            canvas.popClip();
        }
    }

    private void paintBranch(PaintContext context, Row parent, int width, int color) {
        UiRect axis = parent.indicator.bounds;
        if (axis.isEmpty()) return;
        int x = axis.left() + axis.width() / 2 - width / 2;
        int top = axis.top() + axis.height() / 2 + Math.min(6, axis.height() / 2);
        int bottom = top;
        // Jump over descendants. The trunk crosses their rows only if another sibling follows.
        for (int i = parent.index + 1; i < parent.end; i = rows[i].end) {
            Row child = rows[i];
            UiRect slot = child.indicator.bounds;
            if (!child.isEffectivelyVisible() || slot.height() == 0) continue;
            int y = slot.top() + slot.height() / 2 - width / 2;
            bottom = y + width;
            paintArm(context, child, x, y, width, color);
        }
        paintLine(context, parent.index, true, color, x, top, x + width, bottom);
    }

    private void paintArm(PaintContext context, Row child, int x, int y, int width, int color) {
        UiRect slot = child.indicator.bounds;
        int inset = child.branch() ? slot.width() / 2 + Math.min(6, slot.width() / 2) : 4;
        boolean rtl = isRtl();
        int left = rtl ? slot.left() + inset : x + width;
        int right = rtl ? x : slot.right() - inset;
        paintLine(context, child.index, false, color, left, y, right, y + width);
    }

    private static void paintLine(PaintContext context, int index, boolean vertical, int color,
                                  int left, int top, int right, int bottom) {
        UiRect clip = context.visibleBounds();
        if (left >= right || top >= bottom || right <= clip.left() || bottom <= clip.top()
                || left >= clip.right() || top >= clip.bottom()) return;
        LinePainter painter = context.theme().treeLinePainter();
        UiStyle style = context.node().partStyle("line");
        if (painter != null) {
            painter.paint(context, new Line(index, new UiRect(left, top, right, bottom), vertical, color));
        } else if (style == UiStyle.DEFAULT) {
            context.canvas().fillRect(left, top, right, bottom, color);
        } else {
            ControlPart.paint(context, context.node(), "line", style, new UiRect(left, top, right, bottom), color);
        }
    }

    private final class Row extends UiNode {
        final int index;
        final int depth;
        final Indicator indicator;
        final UiNode prefix, suffix;
        UiNode label;
        final int end;
        boolean expanded;

        private Row(int index, int depth, int end, Indicator indicator, UiNode prefix, UiNode label, UiNode suffix,
                    List<UiNode> content) {
            super(layoutRow(content), content, false);
            this.prefix = prefix;
            this.label = label;
            this.suffix = suffix;
            this.index = index;
            this.depth = depth;
            this.end = end;
            this.indicator = indicator;
            if (fixed != null) defaultStyle(s -> s.fillWidth().clip());
            attribute("role", "treeitem");
            attribute("aria-level", Integer.toString(depth + 1));
        }

        @Override void syncLayoutStyle() {
            super.syncLayoutStyle();
            if (fixed != null) fixed.configureRow(layout);
        }

        @Override UiRect clipChildrenTo(UiRect clip) {
            return fixed == null ? super.clipChildrenTo(clip) : clipPaddingBox(clip, true, true);
        }

        private static Node layoutRow(List<UiNode> content) {
            Node[] nodes = new Node[content.size()];
            for (int i = 0; i < nodes.length; i++) nodes[i] = content.get(i).layout;
            return Node.row(nodes).alignItems(Align.CENTER).minHeight(24).flexShrink(0);
        }

        boolean branch() { return end > index + 1; }

        // Only direct slot controls participate. A nested subtree owns its own keyboard interaction.
        Checkbox primaryCheckbox() {
            if (prefix != null && prefix.children.get(0) instanceof Checkbox box && runtime.isFocusable(box)) return box;
            if (suffix != null && suffix.children.get(0) instanceof Checkbox box && runtime.isFocusable(box)) return box;
            return null;
        }

        // A hidden selection belongs to exactly one visible collapsed subtree.
        boolean focused(Tree tree) {
            if (runtime.focused() != tree) return false;
            int target = Math.max(0, tree.selection);
            return index == target || !expanded && index < target && target < end;
        }

        @Override Integer backgroundColor(UiTheme theme, UiState state) {
            if (style.backgroundColor() != null) return style.backgroundColor();
            Tree tree = (Tree) partOwner;
            if (tree.selection == index) return tree.disabled ? theme.buttonDisabledBackground() : theme.controlBackground();
            return !tree.disabled && (cssStates() & CssData.HOVER) != 0 ? theme.buttonHoverBackground() : null;
        }

        @Override void paintSelf(PaintContext context) {
            Tree tree = (Tree) partOwner;
            RowPainter painter = context.theme().treeRowPainter();
            boolean focused = focused(tree);
            if (painter == null) {
                super.paintSelf(context);
                if (focused && runtime.focusVisible()) paintFocusOutline(tree.partContext(context, this, true));
            } else {
                UiRect clip = context.visibleBounds();
                PaintCanvas canvas = context.canvas();
                canvas.pushClip(clip.left(), clip.top(), clip.right(), clip.bottom());
                try {
                    painter.paint(tree.partContext(context, this, focused), index, tree.selection == index);
                } finally {
                    canvas.popClip();
                }
            }
        }
    }

    private PaintContext partContext(PaintContext c, Row row, boolean focused) {
        boolean hovered = !disabled && (c.node().cssStates() & CssData.HOVER) != 0;
        return new PaintContext(c.canvas(), c.node(), c.bounds(), c.visibleBounds(), hovered, focused,
            hovered && pressed == row && (cssStates() & CssData.ACTIVE) != 0, disabled,
            c.mouseX(), c.mouseY(), c.textColor(), c.textShadow(), c.nanoTime(), c.theme(), c.opacity(),
            focused && runtime.focusVisible());
    }

    private static final class Indicator extends UiNode {
        Indicator(Node layout) { super(layout, List.of(), false); }

        @Override void paintSelf(PaintContext context) {
            Row row = (Row) parent;
            if (!row.branch()) return;
            IndicatorPainter painter = context.theme().treeIndicatorPainter();
            UiRect clip = context.visibleBounds();
            PaintCanvas canvas = context.canvas();
            canvas.pushClip(clip.left(), clip.top(), clip.right(), clip.bottom());
            try {
                if (painter != null) {
                    Tree tree = (Tree) partOwner;
                    painter.paint(tree.partContext(context, row, row.focused(tree)), row.expanded);
                    return;
                }
                super.paintSelf(context);
                int x = bounds.left() + bounds.width() / 2;
                int y = bounds.top() + bounds.height() / 2;
                int color = context.textColor();
                for (int i = 0; i < 4; i++) {
                    int r = 3 - i;
                    int dx = isRtl() ? 1 - i : i - 2;
                    if (row.expanded) canvas.fillRect(x - r, y + i - 2, x + r + 1, y + i - 1, color);
                    else canvas.fillRect(x + dx, y - r, x + dx + 1, y + r + 1, color);
                }
            } finally {
                canvas.popClip();
            }
        }
    }
}
