package dev.aika.guil.graph;

import dev.aika.guil.Align;
import dev.aika.guil.Direction;
import dev.aika.guil.FlexDirection;
import dev.aika.guil.ui.CustomNode;
import dev.aika.guil.ui.CustomPainter;
import dev.aika.guil.ui.PaintContext;
import dev.aika.guil.ui.TextContent;
import dev.aika.guil.ui.TextHorizontalAlign;
import dev.aika.guil.ui.Ui;
import dev.aika.guil.ui.UiNode;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/** Retained card surface. The graph owns positioning, header dragging and socket interaction. */
final class NodeCard {
    private static final int SURFACE = 0xFF202733;
    private static final int BORDER = 0xFF465365;

    final CustomNode root;
    final CustomNode header;

    private final GraphTheme theme;
    private final GraphMetrics metrics;
    private final Supplier<Graph.Node> current;
    private final UiNode ports;
    private final UiNode parameters;
    private final Map<String, UiNode> editors = new HashMap<>();
    private final Set<String> connectedPorts = new HashSet<>();
    private final NodeType.CollapseMode collapseMode;
    private boolean collapsed;

    NodeCard(NodeType type, CustomPainter icon, GraphTheme theme, Supplier<Graph.Node> current) {
        this.theme = theme;
        this.metrics = theme.metrics();
        this.current = current;
        collapseMode = type.collapseMode();
        int color = type.color();
        root = Ui.custom(painter(theme.nodePainter())).style(s -> {
            s.absolute().width(metrics.nodeWidth()).direction(Direction.LTR)
                .flexDirection(FlexDirection.COLUMN).border(metrics.borderWidth()).clip();
            if (theme.nodePainter() == null) s.backgroundColor(SURFACE).borderColor(BORDER);
        });

        // Paint the whole row, but keep dragging and button activation on separate children.
        var titleRow = Ui.custom(painter(theme.headerPainter())).style(s -> {
            s.flexDirection(FlexDirection.ROW).alignItems(Align.STRETCH).minHeight(metrics.headerHeight());
            if (theme.headerPainter() == null) s.backgroundColor(0x33000000 | (color & 0x00FFFFFF));
        });
        header = Ui.custom().style(s -> {
            s.grow(1).minWidth(0).flexDirection(FlexDirection.ROW).alignItems(Align.CENTER)
                .gap(metrics.iconGap()).border(0, 0, 0, metrics.accentWidth())
                .padding(metrics.headerPaddingY(), metrics.headerPaddingX());
            if (theme.headerPainter() == null) s.borderColor(color);
        });
        if (icon != null) {
            header.add(Ui.custom(CustomPainter.clipped(icon))
                .style(s -> s.size(metrics.iconSize(), metrics.iconSize()).flexShrink(0)).inputEnabled(false));
        }
        header.add(Ui.text(type.title(), true, TextHorizontalAlign.START).style(s -> s.minWidth(0)
            .textColor(theme.titleColor()).textShadow(theme.textShadow())));
        var chevron = Ui.custom().style(s -> s.size(9, 9));
        var toggle = Ui.button(chevron).style(s -> s.width(metrics.toggleWidth()).flexShrink(0).padding(0))
            .painter(painter(theme.togglePainter())).onClick(this::toggle);
        if (theme.togglePainter() == null) {
            chevron.painter(CustomPainter.clipped(this::paintChevron));
            toggle.style(s -> s.backgroundColor(0x16000000)
                .hoverBackgroundColor(0x26FFFFFF).pressedBackgroundColor(0x40000000));
        }
        titleRow.add(header, toggle);

        ports = Ui.column().style(s -> s.padding(metrics.portPaddingY(), 0).gap(metrics.rowGap())).visible(false);
        parameters = Ui.custom(painter(theme.parametersPainter())).style(s -> {
            s.flexDirection(FlexDirection.COLUMN).alignItems(Align.STRETCH).gap(metrics.rowGap())
                .padding(metrics.parameterPaddingY(), metrics.parameterPaddingX())
                .border(metrics.borderWidth(), 0, 0, 0);
            if (theme.parametersPainter() == null) s.backgroundColor(0xFF1A212C).borderColor(BORDER);
        }).visible(false);
        root.add(titleRow, ports, parameters);
    }

    private CustomPainter painter(GraphTheme.NodePainter painter) {
        return painter == null ? null : CustomPainter.clipped(ctx ->
            painter.paint(GraphPaintContext.from(ctx), current.get(), collapsed));
    }

    void addPort(String id, TextContent label, boolean input, CustomNode socket, UiNode editor) {
        socket.style(s -> s.size(metrics.socketSize(), metrics.socketSize()).flexShrink(0));
        int inset = metrics.socketInset(), padding = metrics.portPaddingX();
        UiNode row = Ui.row().style(s -> s.alignItems(Align.CENTER).gap(metrics.columnGap())
            .padding(0, input ? padding : inset, 0, input ? inset : padding));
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

    void addParameter(TextContent label, UiNode editor) {
        parameters.add(Ui.row(caption(label, true), editorSlot(editor))
            .style(s -> s.alignItems(Align.CENTER).gap(metrics.columnGap())));
        show(parameters, !collapsed);
    }

    void connected(String id, boolean connected) {
        UiNode editor = editors.get(id);
        if (editor == null) return;
        if (connected) connectedPorts.add(id);
        else connectedPorts.remove(id);
        updateEditor(id, editor);
    }

    private UiNode editorSlot(UiNode editor) {
        // Keep the supplied editor's own visibility and input bindings independent of card state.
        return Ui.column(editor).style(s -> s.width(metrics.editorWidth()).flexShrink(0).clip());
    }

    private UiNode caption(TextContent label, boolean left) {
        return Ui.text(label, true, left ? TextHorizontalAlign.START : TextHorizontalAlign.END)
            .style(s -> s.grow(1).minWidth(0).textColor(theme.labelColor()).textShadow(theme.textShadow()));
    }

    boolean titleOnly() { return collapsed && collapseMode == NodeType.CollapseMode.TITLE_ONLY; }

    private void toggle() {
        collapsed = !collapsed;
        if (collapseMode == NodeType.CollapseMode.TITLE_ONLY) {
            show(ports, !collapsed && !ports.children().isEmpty());
        } else {
            ports.style(s -> s.padding(collapsed ? metrics.collapsedPortPaddingY() : metrics.portPaddingY(), 0)
                .gap(collapsed ? metrics.collapsedRowGap() : metrics.rowGap()));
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
            context.canvas().fillRect(left, top, left + 2, top + 2, theme.titleColor());
        }
    }
}
