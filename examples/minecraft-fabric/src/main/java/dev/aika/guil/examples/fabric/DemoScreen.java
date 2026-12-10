package dev.aika.guil.examples.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import dev.aika.guil.Size;
import dev.aika.guil.ui.Element;
import dev.aika.guil.ui.PaintCanvas;
import dev.aika.guil.ui.UiKey;
import dev.aika.guil.ui.UiRuntime;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayDeque;
import java.util.Deque;

class DemoScreen extends Screen {
    private final Screen parent;
    private final Element content;
    private UiRuntime runtime;

    DemoScreen(Screen parent, Component title, Element content) {
        super(title);
        this.parent = parent;
        this.content = content;
    }

    /** For subclasses that build their content once the viewport size is known in {@link #init()}. */
    protected DemoScreen(Screen parent, Component title) {
        super(title);
        this.parent = parent;
        this.content = null;
    }

    protected Element createContent(int width, int height) {
        return content;
    }

    @Override
    protected void init() {
        if (runtime == null) {
            runtime = new UiRuntime(createContent(width, height),
                () -> text -> new Size(font.width(text), font.lineHeight), width, height);
        } else {
            runtime.resize(width, height);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        renderBackground(graphics);
        if (runtime != null) {
            runtime.render(new MinecraftCanvas(graphics, font), mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return runtime != null && button == InputConstants.MOUSE_BUTTON_LEFT && runtime.mouseDown(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        return runtime != null && button == InputConstants.MOUSE_BUTTON_LEFT && runtime.mouseUp(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (runtime == null) {
            return super.keyPressed(key, scanCode, modifiers);
        }
        return switch (key) {
            case InputConstants.KEY_TAB -> runtime.keyDown(UiKey.TAB, hasShiftDown());
            case InputConstants.KEY_RETURN -> runtime.keyDown(UiKey.ENTER, false);
            case InputConstants.KEY_SPACE -> runtime.keyDown(UiKey.SPACE, false);
            case InputConstants.KEY_ESCAPE -> runtime.keyDown(UiKey.ESCAPE, false)
                || super.keyPressed(key, scanCode, modifiers);
            default -> super.keyPressed(key, scanCode, modifiers);
        };
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public void removed() {
        if (runtime != null) {
            runtime.close();
            runtime = null;
        }
    }

    private static final class MinecraftCanvas implements PaintCanvas {
        private final GuiGraphics graphics;
        private final Font font;
        private final Deque<Double> opacityStack = new ArrayDeque<>();
        private double opacity = 1.0;

        MinecraftCanvas(GuiGraphics graphics, Font font) {
            this.graphics = graphics;
            this.font = font;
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
        public void drawText(String text, int x, int y, int argb) {
            // Vanilla Font interprets alpha below 4 as an implicit opaque color.
            if ((argb >>> 24) < 4) argb |= 0xFF000000;
            int color = applyOpacity(argb);
            if ((color >>> 24) < 4) return;
            graphics.drawString(font, text, x, y, color, false);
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
}
