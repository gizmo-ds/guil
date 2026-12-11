package dev.aika.guil.examples.fabric;

import dev.aika.guil.minecraft.fabric.MinecraftScreen;
import dev.aika.guil.ui.Element;
import dev.aika.guil.ui.UiTheme;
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
    protected UiTheme theme() {
        return UiTheme.DEFAULT;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
