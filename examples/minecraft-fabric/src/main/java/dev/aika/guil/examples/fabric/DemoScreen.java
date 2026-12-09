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

final class DemoScreen extends Screen {
    private final Screen parent;
    private final Element content;
    private UiRuntime runtime;

    DemoScreen(Screen parent, Component title, Element content) {
        super(title);
        this.parent = parent;
        this.content = content;
    }

    @Override
    protected void init() {
        runtime = new UiRuntime(content, () -> text -> new Size(font.width(text), font.lineHeight), width, height);
    }

    @Override
    protected void repositionElements() {
        runtime.resize(width, height);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        renderBackground(graphics);
        runtime.render(new MinecraftCanvas(graphics, font), mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return button == InputConstants.MOUSE_BUTTON_LEFT && runtime.mouseDown(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        return button == InputConstants.MOUSE_BUTTON_LEFT && runtime.mouseUp(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        return switch (key) {
            case InputConstants.KEY_TAB -> runtime.keyDown(UiKey.TAB, hasShiftDown());
            case InputConstants.KEY_RETURN -> runtime.keyDown(UiKey.ENTER, false);
            case InputConstants.KEY_SPACE -> runtime.keyDown(UiKey.SPACE, false);
            default -> super.keyPressed(key, scanCode, modifiers);
        };
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public void removed() {
        runtime.close();
    }

    private record MinecraftCanvas(GuiGraphics graphics, Font font) implements PaintCanvas {
        @Override
        public void fillRect(int left, int top, int right, int bottom, int argb) {
            graphics.fill(left, top, right, bottom, argb);
        }

        @Override
        public void drawText(String text, int x, int y, int argb) {
            graphics.drawString(font, text, x, y, argb, false);
        }

        @Override
        public void pushClip(int left, int top, int right, int bottom) {
            graphics.enableScissor(left, top, right, bottom);
        }

        @Override
        public void popClip() {
            graphics.disableScissor();
        }
    }
}
