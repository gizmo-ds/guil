package dev.aika.guil.minecraft.fabric;

import dev.aika.guil.ui.Element;
import dev.aika.guil.ui.KeyModifiers;
import dev.aika.guil.ui.TextArea;
import dev.aika.guil.ui.TextField;
import dev.aika.guil.ui.UiKey;
import dev.aika.guil.ui.UiNode;
import dev.aika.guil.ui.UiRuntime;
import dev.aika.guil.ui.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * Mounts a GUIL element tree inside a vanilla {@link GuiGraphics} frame.
 *
 * <p>Owns the {@link UiRuntime} lifecycle and forwards vanilla mouse and keyboard events. A single
 * instance can be re-initialized on resize: the tree is mounted once and later calls only resize
 * the runtime and invalidate cached text metrics.</p>
 *
 * <p>Host-specific content (item stacks, entity models, vanilla tooltips) can be drawn through
 * {@link MinecraftCanvas#unwrap(Class)} with {@link GuiGraphics} inside a custom element.</p>
 */
public final class MinecraftUi implements AutoCloseable {
    private final Minecraft minecraft;
    private final UiTheme theme;
    private final CodePointInput codePointInput = new CodePointInput();
    private UiRuntime runtime;

    public MinecraftUi(Minecraft minecraft, UiTheme theme) {
        this.minecraft = Objects.requireNonNull(minecraft, "minecraft must not be null");
        this.theme = Objects.requireNonNull(theme, "theme must not be null");
    }

    /**
     * Mounts {@code content} on the first successful call. Later calls resize the existing runtime
     * and invalidate text metrics so re-wrapped text is measured against the new font state.
     */
    public void init(Supplier<? extends Element> content, int width, int height) {
        Objects.requireNonNull(content, "content must not be null");
        if (runtime == null) {
            Element root = Objects.requireNonNull(content.get(), "content must not return null");
            runtime = new UiRuntime(root, new MinecraftUiHost(minecraft, theme), width, height);
            codePointInput.clear();
        } else {
            runtime.resize(width, height);
            runtime.invalidateTextMetrics();
        }
    }

    /** Returns the mounted runtime, or {@code null} before a successful {@link #init} or after {@link #close()}. */
    public UiRuntime runtime() {
        return runtime;
    }

    /** Renders the tree with the given mouse position. */
    public void render(GuiGraphics graphics, int mouseX, int mouseY) {
        render(graphics, mouseX, mouseY, null);
    }

    /** Renders the tree with optional native drawing between the root and the overlays. */
    public void render(GuiGraphics graphics, int mouseX, int mouseY, Runnable paintBehindOverlays) {
        UiRuntime current = runtime;
        if (current != null) {
            current.render(new MinecraftCanvas(graphics, minecraft.font), mouseX, mouseY, paintBehindOverlays);
        }
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        UiRuntime current = runtime;
        return current != null && current.mouseDown(mouseX, mouseY, button);
    }

    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        UiRuntime current = runtime;
        return current != null && current.mouseUp(mouseX, mouseY, button);
    }

    /** @return whether the UI consumed the move; callers should otherwise forward it to vanilla */
    public boolean mouseMoved(double mouseX, double mouseY) {
        UiRuntime current = runtime;
        return current != null && current.mouseMove(mouseX, mouseY);
    }

    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        UiRuntime current = runtime;
        return current != null && current.mouseDrag(mouseX, mouseY, button, deltaX, deltaY);
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        UiRuntime current = runtime;
        return current != null && current.mouseScroll(mouseX, mouseY, 0.0, delta);
    }

    /**
     * Forwards a vanilla key press.
     *
     * <p>Mapped keys that the UI handled are consumed. Unhandled keys are still consumed while a
     * text editor has focus or a modal layer captures the keyboard, so vanilla does not act on them
     * (for example closing a container screen or dropping the hovered slot). {@code ESC} always
     * falls back to the caller when the UI did not handle it.</p>
     *
     * @return whether the caller should treat the key as handled
     */
    public boolean keyPressed(int key, int modifiers) {
        UiRuntime current = runtime;
        if (current == null) return false;
        UiKey mapped = mapKey(key);
        if (mapped != null) {
            if (current.keyDown(mapped, mapModifiers(modifiers))) return true;
            if (mapped == UiKey.ESCAPE) return false;
        }
        return capturesUnhandledKeys(current);
    }

    /**
     * Forwards one vanilla character event. Supplementary code points arrive as a surrogate pair
     * and are dispatched once, after the low surrogate is seen. When the UI is not capturing text
     * input the raw events are left to vanilla so native widgets still receive them.
     */
    public boolean charTyped(char character) {
        UiRuntime current = runtime;
        if (current == null) return false;
        int codePoint = codePointInput.feed(character);
        if (codePoint < 0) {
            if (capturesUnhandledKeys(current)) return true;
            codePointInput.clear();
            return false;
        }
        return current.charTyped(codePoint);
    }

    @Override
    public void close() {
        UiRuntime current = runtime;
        runtime = null;
        try {
            if (current != null) current.close();
        } finally {
            codePointInput.clear();
        }
    }

    private static boolean capturesUnhandledKeys(UiRuntime current) {
        return current.capturesKeyboard() || capturesTextInput(current);
    }

    private static boolean capturesTextInput(UiRuntime current) {
        UiNode focused = current.focused();
        return focused instanceof TextField || focused instanceof TextArea;
    }

    private static int mapModifiers(int glfwModifiers) {
        int modifiers = 0;
        if ((glfwModifiers & GLFW.GLFW_MOD_SHIFT) != 0) modifiers |= KeyModifiers.SHIFT;
        if ((glfwModifiers & GLFW.GLFW_MOD_CONTROL) != 0) modifiers |= KeyModifiers.CONTROL;
        if ((glfwModifiers & GLFW.GLFW_MOD_ALT) != 0) modifiers |= KeyModifiers.ALT;
        if ((glfwModifiers & GLFW.GLFW_MOD_SUPER) != 0) modifiers |= KeyModifiers.META;
        return modifiers;
    }

    private static UiKey mapKey(int key) {
        return switch (key) {
            case GLFW.GLFW_KEY_TAB -> UiKey.TAB;
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> UiKey.ENTER;
            case GLFW.GLFW_KEY_SPACE -> UiKey.SPACE;
            case GLFW.GLFW_KEY_ESCAPE -> UiKey.ESCAPE;
            case GLFW.GLFW_KEY_BACKSPACE -> UiKey.BACKSPACE;
            case GLFW.GLFW_KEY_DELETE -> UiKey.DELETE;
            case GLFW.GLFW_KEY_LEFT -> UiKey.LEFT;
            case GLFW.GLFW_KEY_RIGHT -> UiKey.RIGHT;
            case GLFW.GLFW_KEY_UP -> UiKey.UP;
            case GLFW.GLFW_KEY_DOWN -> UiKey.DOWN;
            case GLFW.GLFW_KEY_HOME -> UiKey.HOME;
            case GLFW.GLFW_KEY_END -> UiKey.END;
            case GLFW.GLFW_KEY_PAGE_UP -> UiKey.PAGE_UP;
            case GLFW.GLFW_KEY_PAGE_DOWN -> UiKey.PAGE_DOWN;
            case GLFW.GLFW_KEY_A -> UiKey.A;
            case GLFW.GLFW_KEY_C -> UiKey.C;
            case GLFW.GLFW_KEY_V -> UiKey.V;
            case GLFW.GLFW_KEY_X -> UiKey.X;
            default -> null;
        };
    }
}
