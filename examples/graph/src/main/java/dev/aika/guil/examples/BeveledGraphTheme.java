package dev.aika.guil.examples;

import dev.aika.guil.graph.GraphMetrics;
import dev.aika.guil.graph.GraphPaintContext;
import dev.aika.guil.graph.GraphTheme;
import dev.aika.guil.graph.WirePath;
import dev.aika.guil.graph.WireStyle;
import dev.aika.guil.ui.PaintCanvas;
import dev.aika.guil.ui.UiRect;

/** A portable pixel-art theme built from rectangles. The graph and its controls are unchanged. */
public final class BeveledGraphTheme {
    private static final int INK = 0xFF22252B;
    private static final int PAPER = 0xFFCED1D4;
    private static final int LIGHT = 0xFFF7FAFC;
    private static final int SHADE = 0xFF777F89;

    private BeveledGraphTheme() { }

    public static GraphTheme create() {
        var wire = WireStyle.builder().path(WirePath.ORTHOGONAL).width(2).outline(1, INK).build();
        return GraphTheme.builder()
            .metrics(GraphMetrics.builder().borderWidth(3).accentWidth(0).headerHeight(26).build())
            .titleColor(INK).labelColor(0xFF373B42)
            .canvasPainter(BeveledGraphTheme::grid)
            .nodePainter((ctx, node, folded) -> bevel(ctx.canvas(), ctx.bounds(), PAPER, false))
            .headerPainter((ctx, node, folded) -> {
                var r = ctx.bounds();
                ctx.canvas().fillRect(r.left(), r.top(), r.right(), r.bottom() - 2, 0xFFE1E5E8);
                divider(ctx.canvas(), r, r.bottom() - 2);
                if (node.type().icon() != null) {
                    ctx.canvas().fillRect(r.left() + 5, r.top() + 2, r.left() + 25, r.top() + 22, INK);
                }
            })
            .parametersPainter((ctx, node, folded) -> divider(ctx.canvas(), ctx.bounds(), ctx.bounds().top()))
            .togglePainter((ctx, node, folded) -> {
                var r = ctx.bounds();
                int x = r.left() + r.width() / 2, y = r.top() + r.height() / 2 - 1;
                bevel(ctx.canvas(), new UiRect(x - 8, y - 8, x + 8, y + 8),
                    ctx.focused() || ctx.hovered() ? 0xFFFFDD85 : PAPER, ctx.pressed());
                ctx.canvas().fillRect(x - 4, y - 1, x + 4, y + 1, INK);
                if (folded) ctx.canvas().fillRect(x - 1, y - 4, x + 1, y + 4, INK);
            })
            .portPainter((ctx, port, connected) -> bevel(ctx.canvas(), ctx.bounds(),
                ctx.hovered() ? LIGHT : connected ? port.type().color() : SHADE, true))
            .wire(wire).previewWire(wire.toBuilder().color(0xFFFFDD85).build()).build();
    }

    private static void grid(GraphPaintContext ctx, GraphTheme.Viewport view) {
        var r = ctx.visibleBounds();
        ctx.canvas().fillRect(r.left(), r.top(), r.right(), r.bottom(), 0xFF434951);
        double step = 40 * view.zoom();
        double x0 = ctx.bounds().left() + view.panX() % step;
        double y0 = ctx.bounds().top() + view.panY() % step;
        for (double x = x0; x < r.right(); x += step) {
            int p = (int) Math.round(x);
            ctx.canvas().fillRect(p, r.top(), p + 1, r.bottom(), 0xFF363B43);
        }
        for (double y = y0; y < r.bottom(); y += step) divider(ctx.canvas(), r, (int) Math.round(y));
    }

    private static void divider(PaintCanvas canvas, UiRect r, int y) {
        canvas.fillRect(r.left(), y, r.right(), y + 1, 0x55000000);
        canvas.fillRect(r.left(), y + 1, r.right(), y + 2, 0x44FFFFFF);
    }

    private static void bevel(PaintCanvas canvas, UiRect r, int fill, boolean inset) {
        int x = r.left(), y = r.top(), right = r.right(), bottom = r.bottom();
        canvas.fillRect(x, y, right, bottom, INK);
        canvas.fillRect(x + 1, y + 1, right - 1, bottom - 1, inset ? LIGHT : SHADE);
        canvas.fillRect(x + 1, y + 1, right - 3, bottom - 3, inset ? SHADE : LIGHT);
        canvas.fillRect(x + 3, y + 3, right - 3, bottom - 3, fill);
    }
}
