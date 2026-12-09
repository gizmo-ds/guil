package dev.aika.guil.examples.fabric;

import dev.aika.guil.Align;
import dev.aika.guil.Justify;
import dev.aika.guil.ui.Element;
import dev.aika.guil.ui.Ui;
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
        int top = height / 2 - 48;
        addDemo("Counter", scope -> {
            var count = scope.state(0);
            return Ui.column(
                Ui.text(count, value -> "Count: " + value),
                Ui.button("Increment").onClick(() -> count.set(count.get() + 1))
            ).style(style -> style.fill().alignItems(Align.CENTER).justifyContent(Justify.CENTER).gap(8));
        }, top);
        addDemo("Flexbox", scope -> LayoutDemos.flexbox(), top + 24);
        addDemo("Grid", scope -> LayoutDemos.grid(), top + 48);
        addDemo("Block", scope -> LayoutDemos.block(), top + 72);
        addRenderableWidget(Button.builder(CommonComponents.GUI_BACK, button -> onClose())
            .bounds(width / 2 - 80, top + 96, 160, 20).build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        renderBackground(graphics);
        graphics.drawCenteredString(font, title, width / 2, height / 2 - 68, 0xFFFFFF);
        super.render(graphics, mouseX, mouseY, delta);
    }

    private void addDemo(String label, Element content, int y) {
        Component name = Component.literal(label);
        addRenderableWidget(Button.builder(name, button -> minecraft.setScreen(new DemoScreen(this, name, content)))
            .bounds(width / 2 - 80, y, 160, 20).build());
    }
}
