package dev.aika.guil.minecraft.fabric;

import dev.aika.guil.ui.Element;
import dev.aika.guil.ui.UiRuntime;
import dev.aika.guil.ui.UiTheme;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * A {@link Screen} whose body is a GUIL element tree.
 *
 * <p>Optional convenience base class: screens that need vanilla widgets mixed in, or that already
 * extend another vanilla screen, can own a {@link MinecraftUi} directly instead. Subclasses build
 * their tree in {@link #createContent(int, int)}, which is called once when the UI is first mounted;
 * resizing only re-lays-out the existing tree.</p>
 */
public abstract class MinecraftScreen extends Screen {
    private MinecraftUi ui;

    protected MinecraftScreen(Component title) {
        super(title);
    }

    /** Builds the root element for the given viewport size. Called once, on the first mount. */
    protected abstract Element createContent(int width, int height);

    /** Theme passed to the shared {@link MinecraftUi}. Override to customize colors or painters. */
    protected UiTheme theme() {
        return UiTheme.DEFAULT;
    }

    /** Returns the delegate, or {@code null} before {@link #init()} and after {@link #removed()}. */
    protected final MinecraftUi ui() {
        return ui;
    }

    /** Returns the mounted runtime, or {@code null} before {@link #init()} and after {@link #removed()}. */
    protected final UiRuntime runtime() {
        return ui == null ? null : ui.runtime();
    }

    @Override
    protected void init() {
        if (ui == null) ui = new MinecraftUi(minecraft, theme());
        ui.init(() -> createContent(width, height), width, height);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        renderBackground(graphics);
        if (ui != null) ui.render(graphics, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return (ui != null && ui.mouseClicked(mouseX, mouseY, button))
            || super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        return (ui != null && ui.mouseReleased(mouseX, mouseY, button))
            || super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        if (ui == null || !ui.mouseMoved(mouseX, mouseY)) super.mouseMoved(mouseX, mouseY);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        return (ui != null && ui.mouseDragged(mouseX, mouseY, button, deltaX, deltaY))
            || super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        return (ui != null && ui.mouseScrolled(mouseX, mouseY, delta))
            || super.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        return (ui != null && ui.keyPressed(key, scanCode, modifiers))
            || super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int key, int scanCode, int modifiers) {
        return (ui != null && ui.keyReleased(key, scanCode, modifiers))
            || super.keyReleased(key, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char character, int modifiers) {
        return (ui != null && ui.charTyped(character)) || super.charTyped(character, modifiers);
    }

    @Override
    public void removed() {
        if (ui != null) {
            ui.close();
            ui = null;
        }
    }
}
