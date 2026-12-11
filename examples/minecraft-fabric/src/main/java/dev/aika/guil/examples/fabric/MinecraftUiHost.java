package dev.aika.guil.examples.fabric;

import dev.aika.guil.Size;
import dev.aika.guil.ui.PaintContext;
import dev.aika.guil.ui.TextMeasurer;
import dev.aika.guil.ui.UiHost;
import dev.aika.guil.ui.UiNode;
import dev.aika.guil.ui.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;

record MinecraftUiHost(Minecraft minecraft, UiTheme theme) implements UiHost {
    private static final ResourceLocation PANEL_TEXTURE = new ResourceLocation("textures/gui/demo_background.png");
    static final UiTheme VANILLA_CONTROLS = UiTheme.DEFAULT.toBuilder()
        .textShadow(true)
        .buttonPainter(MinecraftUiHost::paintVanillaButton)
        .panelPainter(MinecraftUiHost::paintVanillaPanel)
        .build();

    @Override
    public TextMeasurer textMeasurer() {
        return text -> new Size(minecraft.font.width(text), minecraft.font.lineHeight);
    }

    @Override
    public void onFeedback(Feedback feedback, UiNode node) {
        if (feedback == Feedback.BUTTON_CLICK || feedback == Feedback.CHECKBOX_TOGGLE) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        }
    }

    private static void paintVanillaButton(PaintContext context) {
        DemoScreen.MinecraftCanvas canvas = context.canvas().unwrap(DemoScreen.MinecraftCanvas.class);
        // The 1.20.1 widget texture stores disabled, normal, and highlighted rows in this order.
        int textureY = context.disabled() ? 46 : (context.hovered() || context.focused() ? 86 : 66);
        if (canvas != null) {
            canvas.drawNineSliced(AbstractWidget.WIDGETS_LOCATION, context.bounds(), 20, 4,
                200, 20, textureY, context.opacity());
        }
    }

    private static void paintVanillaPanel(PaintContext context) {
        DemoScreen.MinecraftCanvas canvas = context.canvas().unwrap(DemoScreen.MinecraftCanvas.class);
        if (canvas != null) {
            // The demo background occupies the upper-left 248×166 pixels of its texture.
            canvas.drawNineSliced(PANEL_TEXTURE, context.bounds(), 4, 4, 248, 166, 0, context.opacity());
        }
    }
}
