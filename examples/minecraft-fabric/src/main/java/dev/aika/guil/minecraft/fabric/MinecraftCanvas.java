package dev.aika.guil.minecraft.fabric;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.aika.guil.ui.PaintCanvas;
import dev.aika.guil.ui.TextSpan;
import dev.aika.guil.ui.UiRect;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;

/**
 * {@link PaintCanvas} backed by a Minecraft {@link GuiGraphics}.
 *
 * <p>Coordinates are logical screen pixels. {@link #unwrap(Class)} exposes the underlying
 * {@link GuiGraphics} so host-specific content such as item stacks, entity models, and vanilla
 * tooltips can be drawn inside a GUIL tree.</p>
 *
 * <p>Overlay layers use the GUI pose stack to draw in front of native items and tooltips.</p>
 */
public final class MinecraftCanvas implements PaintCanvas {
    private final GuiGraphics graphics;
    private final Font font;
    private final Deque<Double> opacityStack = new ArrayDeque<>();
    private double opacity = 1.0;

    public MinecraftCanvas(GuiGraphics graphics, Font font) {
        this.graphics = Objects.requireNonNull(graphics, "graphics must not be null");
        this.font = Objects.requireNonNull(font, "font must not be null");
    }

    @Override
    public <T> T unwrap(Class<T> type) {
        return type.isInstance(graphics) ? type.cast(graphics) : PaintCanvas.super.unwrap(type);
    }

    @Override
    public boolean supportsTransforms() {
        return true;
    }

    @Override
    public void fillRect(int left, int top, int right, int bottom, int argb) {
        int color = applyOpacity(argb);
        if ((color >>> 24) != 0) graphics.fill(left, top, right, bottom, color);
    }

    @Override
    public void drawText(String text, int x, int y, int argb, boolean shadow) {
        int color = applyOpacity(argb);
        if ((color >>> 24) < 4) return;
        // Vanilla shapes String draws automatically only when the game language is RTL.
        if (!font.isBidirectional() && MinecraftTextLine.needsShaping(text, false)) {
            text = font.bidirectionalShaping(text);
        }
        graphics.drawString(font, text, x, y, color, shadow);
    }

    @Override
    public void drawSpan(TextSpan span, int x, int y, int fallbackArgb, boolean shadow) {
        drawText(MinecraftText.styled(font, span), x, y, span.color() != null ? span.color() : fallbackArgb, shadow);
    }

    /** Draws a pre-ordered vanilla text run, preserving its styles. */
    public void drawText(FormattedCharSequence text, int x, int y, int argb, boolean shadow) {
        int color = applyOpacity(argb);
        if ((color >>> 24) >= 4) graphics.drawString(font, text, x, y, color, shadow);
    }

    /** Draws a vanilla nine-sliced texture with the given overall opacity. */
    public void drawNineSliced(ResourceLocation texture, UiRect bounds, int sliceWidth, int sliceHeight,
                               int sourceWidth, int sourceHeight, int textureY, double alpha) {
        float[] previousColor = RenderSystem.getShaderColor().clone();
        graphics.setColor(1.0F, 1.0F, 1.0F, (float) alpha);
        try {
            RenderSystem.enableBlend();
            RenderSystem.enableDepthTest();
            graphics.blitNineSliced(texture, bounds.left(), bounds.top(), bounds.width(), bounds.height(),
                sliceWidth, sliceHeight, sourceWidth, sourceHeight, 0, textureY);
        } finally {
            graphics.setColor(previousColor[0], previousColor[1], previousColor[2], previousColor[3]);
        }
    }

    @Override
    public void pushClip(int left, int top, int right, int bottom) {
        graphics.enableScissor(left, top, right, bottom);
    }

    @Override
    public void popClip() {
        graphics.disableScissor();
    }

    @Override
    public void pushLayer(int index, int count) {
        graphics.flush();
        graphics.pose().pushPose();
        // Vanilla tooltips use z=400. Compress each depth interval in very deep stacks.
        double spacing = Math.min(512.0, 8192.0 / count);
        graphics.pose().translate(0, 0, 512.0 + (index - 1) * spacing);
        if (spacing < 512.0) graphics.pose().scale(1.0F, 1.0F, (float) (spacing / 512.0));
    }

    @Override
    public void popLayer() {
        try {
            graphics.flush();
        } finally {
            graphics.pose().popPose();
        }
    }

    @Override
    public void pushTransform(double translateX, double translateY, double scale, double opacity) {
        graphics.pose().pushPose();
        graphics.pose().translate(translateX, translateY, 0);
        graphics.pose().scale((float) scale, (float) scale, 1.0F);
        opacityStack.push(this.opacity);
        this.opacity = Math.max(0.0, Math.min(1.0, this.opacity * opacity));
    }

    @Override
    public void popTransform() {
        graphics.pose().popPose();
        if (!opacityStack.isEmpty()) {
            opacity = opacityStack.pop();
        }
    }

    private int applyOpacity(int argb) {
        int scaled = (int) Math.round((argb >>> 24) * opacity);
        return (scaled << 24) | (argb & 0x00FFFFFF);
    }
}
