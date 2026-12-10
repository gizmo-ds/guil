package dev.aika.guil.examples.fabric;

import dev.aika.guil.examples.shared.DemoScenes;
import dev.aika.guil.ui.Element;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

final class DemoMenuScreen extends Screen {
    DemoMenuScreen() {
        super(Component.literal("GUIL Example"));
    }

    @Override
    protected void init() {
        int top = menuTop();
        addDemo("Counter", scope -> DemoScenes.counter(scope), top);
        addDemo("Flexbox", scope -> DemoScenes.flexbox(), top + 22);
        addDemo("Grid", scope -> DemoScenes.grid(), top + 44);
        addDemo("Block", scope -> DemoScenes.block(), top + 66);
        addRenderableWidget(Button.builder(Component.literal("Animation"), button -> minecraft.setScreen(new AnimationDemoScreen(this)))
            .bounds(width / 2 - 80, top + 88, 160, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Native Controls"), button -> minecraft.setScreen(new NativeControlsDemoScreen(this)))
            .bounds(width / 2 - 80, top + 110, 160, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_BACK, button -> onClose())
            .bounds(width / 2 - 80, top + 132, 160, 20).build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        renderBackground(graphics);
        graphics.drawCenteredString(font, title, width / 2, menuTop() - 16, 0xFFFFFF);
        super.render(graphics, mouseX, mouseY, delta);
    }

    private int menuTop() {
        return Math.max(20, height / 2 - 66);
    }

    private void addDemo(String label, Element content, int y) {
        Component name = Component.literal(label);
        addRenderableWidget(Button.builder(name, button -> minecraft.setScreen(new DemoScreen(this, name, content)))
            .bounds(width / 2 - 80, y, 160, 20).build());
    }
}
