package dev.aika.guil.graph;

import dev.aika.guil.ui.PaintCanvas;
import dev.aika.guil.ui.PaintContext;
import dev.aika.guil.ui.UiRect;
import dev.aika.guil.ui.UiTheme;

/**
 * Drawing state for one clipped graph surface. Coordinates are in the surface's layout space.
 * Use bounds for placement and visibleBounds to limit work. The canvas already applies the
 * transform and opacity. Native backends obtained through unwrap may need opacity explicitly.
 * Do not retain the context or edit the graph during painting.
 */
public record GraphPaintContext(
    PaintCanvas canvas, UiRect bounds, UiRect visibleBounds,
    boolean hovered, boolean focused, boolean pressed, boolean disabled,
    double mouseX, double mouseY, long nanoTime, UiTheme theme, double opacity, boolean focusVisible
) {
    static GraphPaintContext from(PaintContext ctx) {
        return new GraphPaintContext(ctx.canvas(), ctx.bounds(), ctx.visibleBounds(),
            ctx.hovered(), ctx.focused(), ctx.pressed(), ctx.disabled(),
            ctx.mouseX(), ctx.mouseY(), ctx.nanoTime(), ctx.theme(), ctx.opacity(), ctx.focusVisible());
    }
}
