package dev.aika.guil.graph;

import dev.aika.guil.Align;
import dev.aika.guil.Direction;
import dev.aika.guil.FlexDirection;
import dev.aika.guil.ui.CustomNode;
import dev.aika.guil.ui.CustomPainter;
import dev.aika.guil.ui.PaintContext;
import dev.aika.guil.ui.TextHorizontalAlign;
import dev.aika.guil.ui.Ui;
import dev.aika.guil.ui.UiNode;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Retained card surface. The graph owns positioning, header dragging and socket interaction. */
final class NodeCard {
    private static final int WIDTH = 212;
    private static final int EDITOR_WIDTH = 120;
    private static final int SOCKET_SIZE = 16;
    private static final int SURFACE = 0xFF202733;
    private static final int BORDER = 0xFF465365;
    private static final int LABEL = 0xFFD7E1ED;

    final CustomNode root;
    final CustomNode header;

    private final UiNode ports = Ui.column().style(s -> s.padding(5, 0).gap(4)).visible(false);
    private final UiNode parameters = Ui.column().style(s -> s.padding(6, 8).gap(4)
        .backgroundColor(0xFF1A212C).border(1, 0, 0, 0).borderColor(BORDER)).visible(false);
    private final Map<String, UiNode> editors = new HashMap<>();
    private final Set<String> connectedPorts = new HashSet<>();
    private final NodeType.CollapseMode collapseMode;
    private boolean collapsed;

    NodeCard(NodeType type, CustomPainter icon) {
        collapseMode = type.collapseMode();
        int color = type.color();
        root = Ui.custom().style(s -> s.absolute().width(WIDTH).direction(Direction.LTR)
            .flexDirection(FlexDirection.COLUMN).backgroundColor(SURFACE).border(1).borderColor(BORDER).clip());

        header = Ui.custom().style(s -> s.grow(1).minWidth(0).flexDirection(FlexDirection.ROW)
            .alignItems(Align.CENTER).gap(4).border(0, 0, 0, 3).borderColor(color).padding(4, 7));
        if (icon != null) {
            header.add(Ui.custom(CustomPainter.clipped(icon))
                .style(s -> s.size(16, 16).flexShrink(0)).inputEnabled(false));
        }
        header.add(Ui.multilineText(type.title()).style(s -> s.minWidth(0).textColor(0xFFF6F9FF).textShadow(false)));
        var toggle = Ui.button(Ui.custom(CustomPainter.clipped(this::paintChevron)).style(s -> s.size(9, 9)))
            .style(s -> s.width(24).flexShrink(0).padding(0).backgroundColor(0x16000000)
                .hoverBackgroundColor(0x26FFFFFF).pressedBackgroundColor(0x40000000))
            .onClick(this::toggle);
        root.add(Ui.row(header, toggle).style(s -> s.minHeight(24)
            .backgroundColor(0x33000000 | (color & 0x00FFFFFF))), ports, parameters);
    }

    void addPort(String id, String label, boolean input, CustomNode socket, UiNode editor) {
        socket.style(s -> s.size(SOCKET_SIZE, SOCKET_SIZE).flexShrink(0));
        UiNode row = Ui.row().style(s -> s.alignItems(Align.CENTER).gap(4)
            .padding(0, input ? 8 : 2, 0, input ? 2 : 8));
        UiNode caption = caption(label, input);
        if (input) row.add(socket, caption);
        if (editor != null) {
            UiNode slot = editorSlot(editor);
            row.add(slot);
            editors.put(id, slot);
            updateEditor(id, slot);
        }
        if (!input) row.add(caption, socket);
        ports.add(row).visible(true);
    }

    void addParameter(String label, UiNode editor) {
        parameters.add(Ui.row(caption(label, true), editorSlot(editor))
            .style(s -> s.alignItems(Align.CENTER).gap(4)));
        show(parameters, !collapsed);
    }

    void connected(String id, boolean connected) {
        UiNode editor = editors.get(id);
        if (editor == null) return;
        if (connected) connectedPorts.add(id);
        else connectedPorts.remove(id);
        updateEditor(id, editor);
    }

    private static UiNode editorSlot(UiNode editor) {
        // Keep the supplied editor's own visibility and input bindings independent of card state.
        return Ui.column(editor).style(s -> s.width(EDITOR_WIDTH).flexShrink(0).clip());
    }

    private static UiNode caption(String label, boolean left) {
        return Ui.multilineText(label).align(left ? TextHorizontalAlign.START : TextHorizontalAlign.END)
            .style(s -> s.grow(1).minWidth(0).textColor(LABEL).textShadow(false));
    }

    boolean titleOnly() { return collapsed && collapseMode == NodeType.CollapseMode.TITLE_ONLY; }

    private void toggle() {
        collapsed = !collapsed;
        if (collapseMode == NodeType.CollapseMode.TITLE_ONLY) {
            show(ports, !collapsed && !ports.children().isEmpty());
        } else {
            ports.style(s -> s.padding(collapsed ? 2 : 5, 0).gap(collapsed ? 1 : 4));
        }
        show(parameters, !collapsed && !parameters.children().isEmpty());
        editors.forEach(this::updateEditor);
    }

    private void updateEditor(String id, UiNode editor) {
        show(editor, !collapsed && !connectedPorts.contains(id));
    }

    private static void show(UiNode area, boolean visible) {
        // Release descendant focus and pointer capture immediately, before the next layout pass.
        area.inputEnabled(visible).visible(visible);
    }

    private void paintChevron(PaintContext context) {
        // Pixel strokes keep the disclosure mark independent of the host's font coverage.
        int x = context.bounds().left() + 4;
        int y = context.bounds().top() + 4;
        for (int i = -3; i <= 3; i++) {
            int offset = 1 - Math.abs(i);
            int left = x + (collapsed ? offset : i);
            int top = y + (collapsed ? i : offset);
            context.canvas().fillRect(left, top, left + 2, top + 2, 0xFFF6F9FF);
        }
    }
}
