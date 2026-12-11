package dev.aika.guil.ui;

import dev.aika.guil.Align;
import dev.aika.guil.Node;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * A retained tab strip with one content area per tab.
 *
 * <p>Every tab's content node stays mounted inside a dedicated body node. Only the selected body
 * participates in layout, hit testing and focus traversal; the other bodies keep their children
 * and state while hidden. The body wrapper is what gets hidden, so a caller-authored
 * {@link UiNode#visible(boolean)} or bound visibility on the tab content is preserved.</p>
 *
 * <p>Pointer clicks on a tab label select it only when the pointer is released over the same
 * label it pressed. When the strip has focus, {@link UiKey#LEFT} and {@link UiKey#RIGHT} move the
 * selection with wraparound, while {@link UiKey#HOME} and {@link UiKey#END} jump to the first and
 * last tab. The default selection is the first tab.</p>
 */
public final class Tabs extends UiNode {
    /** Paints one tab's surface beneath its label. Draw within the context's visible bounds. */
    @FunctionalInterface
    public interface TabPainter {
        /** The context's node is the tab strip, and its bounds and interaction flags describe this tab. */
        void paint(PaintContext context, int index, boolean selected);
    }

    /** A tab label and its retained content node. */
    public record Tab(String label, UiNode content) {
        public Tab {
            Objects.requireNonNull(label, "label must not be null");
            Objects.requireNonNull(content, "content must not be null");
        }
    }

    private record Parts(Tab[] tabs, UiNode headerRow, UiNode contentArea, UiNode[] headers, UiNode[] bodies) { }

    private final Tab[] tabs;
    private final UiNode[] headers;
    private final UiNode[] bodies;
    private int selection;
    private int pressedTab = -1;
    private State<Integer> boundState;
    private Consumer<Integer> onChange;

    Tabs(Tab... tabs) {
        this(createParts(tabs));
    }

    private Tabs(Parts parts) {
        super(Node.column(parts.headerRow.layout, parts.contentArea.layout),
            List.of(parts.headerRow, parts.contentArea), false);
        this.tabs = parts.tabs;
        this.headers = parts.headers;
        this.bodies = parts.bodies;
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
            TextNode label = TextNode.plain(tab.label(), false);
            headers[i] = new UiNode(Node.row(label.layout).padding(6, 10).alignItems(Align.CENTER),
                List.of(label), false);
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
        UiNode headerRow = new UiNode(Node.row(headerLayouts).gap(2), Arrays.asList(headers), false);
        UiNode contentArea = new UiNode(Node.column(bodyLayouts).paddingTop(6), Arrays.asList(bodies), false);
        return new Parts(copy, headerRow, contentArea, headers, bodies);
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

    public Tabs disabled(boolean disabled) { setDisabled(disabled); return this; }

    public Tabs disabled(ReadOnlyState<Boolean> state) { bindDisabled(state); return this; }

    public boolean disabled() { return disabled; }

    private void select(int index, boolean notify) {
        checkMutation();
        Objects.checkIndex(index, tabs.length);
        if (selection == index) return;
        selection = index;
        for (int i = 0; i < bodies.length; i++) bodies[i].visible(i == index);
        if (!notify) return;
        if (boundState != null) boundState.set(index);
        if (onChange != null) onChange.accept(index);
    }

    private int headerAt(double x, double y) {
        for (int i = 0; i < headers.length; i++) {
            if (headers[i].bounds().contains(x, y)) return i;
        }
        return -1;
    }

    @Override
    boolean isFocusableNode() { return true; }

    @Override
    boolean onMouseDown(double x, double y, int button) {
        if (button != 0 || disabled) {
            pressedTab = -1;
            return false;
        }
        int index = headerAt(x, y);
        pressedTab = index;
        return index >= 0;
    }

    @Override
    boolean onMouseUp(double x, double y, int button, boolean inside) {
        int pressed = pressedTab;
        pressedTab = -1;
        if (!inside || button != 0 || disabled || pressed < 0) return false;
        if (headerAt(x, y) != pressed) return false;
        select(pressed, true);
        return true;
    }

    @Override
    boolean onKeyDown(UiKey key, int modifiers) {
        if (disabled) return false;
        switch (key) {
            case LEFT -> {
                select((selection - 1 + tabs.length) % tabs.length, true);
                return true;
            }
            case RIGHT -> {
                select((selection + 1) % tabs.length, true);
                return true;
            }
            case HOME -> {
                select(0, true);
                return true;
            }
            case END -> {
                select(tabs.length - 1, true);
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    @Override
    void paintSelf(PaintContext context) {
        super.paintSelf(context);
        UiRect visible = context.visibleBounds();
        if (visible.isEmpty()) return;
        UiTheme theme = context.theme();
        PaintCanvas canvas = context.canvas();
        TabPainter painter = theme.tabPainter();
        for (int i = 0; i < headers.length; i++) {
            UiRect bounds = headers[i].bounds();
            if (bounds.isEmpty()) continue;
            boolean selected = i == selection;
            boolean hovered = context.hovered() && bounds.contains(context.mouseX(), context.mouseY());
            if (painter != null) {
                UiRect clipped = bounds.intersect(visible);
                if (!clipped.isEmpty()) {
                    PaintContext tab = new PaintContext(canvas, this, bounds, clipped,
                        hovered, selected && context.focused(), i == pressedTab && hovered && context.pressed(),
                        context.disabled(), context.mouseX(), context.mouseY(), context.textColor(),
                        context.textShadow(), context.nanoTime(), theme, context.opacity());
                    painter.paint(tab, i, selected);
                }
            } else if (selected) {
                int background = disabled ? theme.buttonDisabledBackground() : theme.controlBackground();
                fillClipped(canvas, visible, bounds.left(), bounds.top(), bounds.right(), bounds.bottom(), background);
                int underline = disabled ? theme.disabledTextColor() : theme.accentColor();
                int top = Math.max(bounds.top(), bounds.bottom() - 2);
                fillClipped(canvas, visible, bounds.left(), top, bounds.right(), bounds.bottom(), underline);
            } else if (hovered && !disabled) {
                fillClipped(canvas, visible, bounds.left(), bounds.top(), bounds.right(), bounds.bottom(),
                    theme.buttonHoverBackground());
            }
        }
        if (painter == null && context.focused() && !disabled) {
            UiRect active = headers[selection].bounds();
            int color = style.focusOutlineColor() != null ? style.focusOutlineColor() : theme.focusOutlineColor();
            drawOutline(canvas, active, active.intersect(visible), color);
        }
    }

    @Override
    public Tabs style(Consumer<UiStyle.Builder> editor) {
        super.style(editor);
        return this;
    }

    @Override
    public Tabs style(UiStyle style) {
        super.style(style);
        return this;
    }

    @Override
    public Tabs visible(boolean visible) {
        super.visible(visible);
        return this;
    }

    @Override
    public Tabs visible(ReadOnlyState<Boolean> state) {
        super.visible(state);
        return this;
    }
}
