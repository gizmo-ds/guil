package dev.aika.guil.examples.fabric;

import dev.aika.guil.examples.GraphDemo;
import dev.aika.guil.ui.Element;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.UnaryOperator;

/** A vanilla button list that opens example sections and pages. */
final class DemoMenuScreen extends Screen {
    private static final int ROW = 22;

    private record Entry(String label, UnaryOperator<Screen> open) { }

    private final Screen parent;
    private final List<Entry> entries;

    private DemoMenuScreen(Screen parent, String title, List<Entry> entries) {
        super(Component.literal(title));
        this.parent = parent;
        this.entries = entries;
    }

    static DemoMenuScreen root(Screen parent) {
        return new DemoMenuScreen(parent, "GUIL Example", List.of(
            new Entry("Layout", screen -> new DemoMenuScreen(screen, "Layout", List.of(
                page("Flexbox", LayoutDemos::flexbox),
                page("Grid", LayoutDemos::grid),
                page("Sizing", LayoutDemos::sizing),
                page("Positioning", LayoutDemos::positioning),
                page("Overflow", LayoutDemos::overflow)))),
            new Entry("UI", screen -> new DemoMenuScreen(screen, "UI", List.of(
                page("State", UiDemos::state),
                page("Controls", UiDemos::controls),
                page("Bidirectional text", UiDemos::bidirectionalText),
                page("Containers", UiDemos::containers),
                page("Node Graph", GraphDemo::create),
                page("Themed Graph", GraphDemo::themed),
                new Entry("Overlays", OverlayDemoScreen::new),
                new Entry("Animation", AnimationDemoScreen::new),
                new Entry("Native Controls", NativeControlsDemoScreen::new))))));
    }

    private static Entry page(String label, Element content) {
        return new Entry(label, screen -> new DemoScreen(screen, Component.literal(label), content));
    }

    @Override
    protected void init() {
        int top = menuTop();
        for (int i = 0; i < entries.size(); i++) {
            Entry entry = entries.get(i);
            addRenderableWidget(Button.builder(Component.literal(entry.label()),
                    button -> minecraft.setScreen(entry.open().apply(this)))
                .bounds(width / 2 - 80, top + i * ROW, 160, 20).build());
        }
        addRenderableWidget(Button.builder(CommonComponents.GUI_BACK, button -> onClose())
            .bounds(width / 2 - 80, top + entries.size() * ROW + 6, 160, 20).build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        renderBackground(graphics);
        graphics.drawCenteredString(font, title, width / 2, menuTop() - 16, 0xFFFFFF);
        super.render(graphics, mouseX, mouseY, delta);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    private int menuTop() {
        return Math.max(24, (height - (entries.size() + 1) * ROW) / 2);
    }
}
