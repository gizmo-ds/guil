package dev.aika.guil.examples.fabric;

import dev.aika.guil.minecraft.fabric.MinecraftCanvas;
import dev.aika.guil.ui.PaintContext;
import dev.aika.guil.ui.UiTheme;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.resources.ResourceLocation;

/** Demo-only theme that paints controls with the vanilla 1.20.1 widget texture. */
final class DemoTheme {
    private static final ResourceLocation PANEL_TEXTURE = new ResourceLocation("textures/gui/demo_background.png");

    static final UiTheme VANILLA_CONTROLS = UiTheme.DEFAULT.toBuilder()
        .textShadow(true)
        .surfacePainter("button", DemoTheme::paintVanillaButton)
        .surfacePainter("panel", DemoTheme::paintVanillaPanel)
        .build();

    private DemoTheme() {
    }

    private static void paintVanillaButton(PaintContext context) {
        MinecraftCanvas canvas = context.canvas().unwrap(MinecraftCanvas.class);
        if (canvas == null) return;
        // The 1.20.1 widget texture stores disabled, normal, and highlighted rows in this order.
        int textureY = context.disabled() ? 46 : (context.hovered() || context.focused() ? 86 : 66);
        canvas.drawNineSliced(AbstractWidget.WIDGETS_LOCATION, context.bounds(), 20, 4,
            200, 20, textureY, context.opacity());
    }

    private static void paintVanillaPanel(PaintContext context) {
        MinecraftCanvas canvas = context.canvas().unwrap(MinecraftCanvas.class);
        if (canvas == null) return;
        // The demo background occupies the upper-left 248×166 pixels of its texture.
        canvas.drawNineSliced(PANEL_TEXTURE, context.bounds(), 4, 4, 248, 166, 0, context.opacity());
    }
}
