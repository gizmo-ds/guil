package dev.aika.guil.examples.fabric;

import dev.aika.guil.examples.shared.DemoStyles;
import dev.aika.guil.minecraft.fabric.MinecraftScreen;
import dev.aika.guil.ui.Element;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

class DemoScreen extends MinecraftScreen {
    private final Screen parent;
    private final Element content;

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

    @Override
    protected Element createContent(int width, int height) {
        return content;
    }

    @Override
    protected void init() {
        super.init();
        runtime().theme(runtime().theme().toBuilder().invalidBorderColor(0xffe05252).build());
        runtime().styleSheet(DemoStyles.SHEET);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
