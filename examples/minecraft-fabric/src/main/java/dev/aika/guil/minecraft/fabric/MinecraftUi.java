package dev.aika.guil.minecraft.fabric;

import dev.aika.guil.ui.Element;
import dev.aika.guil.ui.KeyModifiers;
import dev.aika.guil.ui.UiKey;
import dev.aika.guil.ui.UiKeyEvent;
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
            runtime.invalidateDirection();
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
     * Forwards a vanilla key press. Screen does not distinguish repeats.
     *
     * <p>Unhandled keys are still consumed while a text editor has focus or a modal layer captures
     * the keyboard, so vanilla does not act on them (for example closing a container screen or
     * dropping the hovered slot). Unhandled {@code ESC} always falls back to the caller.</p>
     *
     * @return whether the caller should treat the key as handled
     */
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        return dispatchKey(runtime, GLFW.GLFW_PRESS, keyCode, scanCode, modifiers);
    }

    /** Forwards a press from a host that can distinguish GLFW repeats. */
    public boolean keyPressed(int keyCode, int scanCode, int modifiers, boolean repeat) {
        return dispatchKey(runtime, repeat ? GLFW.GLFW_REPEAT : GLFW.GLFW_PRESS, keyCode, scanCode, modifiers);
    }

    /** Uses the same capture and fallback rules as {@link #keyPressed(int, int, int)}. */
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        return dispatchKey(runtime, GLFW.GLFW_RELEASE, keyCode, scanCode, modifiers);
    }

    static boolean dispatchKey(UiRuntime current, int action, int keyCode, int scanCode, int modifiers) {
        if (current == null) return false;
        UiKeyEvent event = new UiKeyEvent(mapKey(keyCode), keyCode, scanCode,
            mapModifiers(modifiers), action == GLFW.GLFW_REPEAT);
        boolean handled = switch (action) {
            case GLFW.GLFW_PRESS, GLFW.GLFW_REPEAT -> current.keyDown(event);
            case GLFW.GLFW_RELEASE -> current.keyUp(event);
            default -> throw new IllegalArgumentException("Unknown GLFW key action: " + action);
        };
        return handled || (event.key() != UiKey.ESCAPE && capturesUnhandledKeys(current));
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
        return current.capturesKeyboard() || current.capturesTextInput();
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
            case GLFW.GLFW_KEY_SPACE -> UiKey.SPACE;
            case GLFW.GLFW_KEY_APOSTROPHE -> UiKey.APOSTROPHE;
            case GLFW.GLFW_KEY_COMMA -> UiKey.COMMA;
            case GLFW.GLFW_KEY_MINUS -> UiKey.MINUS;
            case GLFW.GLFW_KEY_PERIOD -> UiKey.PERIOD;
            case GLFW.GLFW_KEY_SLASH -> UiKey.SLASH;
            case GLFW.GLFW_KEY_0 -> UiKey.DIGIT_0;
            case GLFW.GLFW_KEY_1 -> UiKey.DIGIT_1;
            case GLFW.GLFW_KEY_2 -> UiKey.DIGIT_2;
            case GLFW.GLFW_KEY_3 -> UiKey.DIGIT_3;
            case GLFW.GLFW_KEY_4 -> UiKey.DIGIT_4;
            case GLFW.GLFW_KEY_5 -> UiKey.DIGIT_5;
            case GLFW.GLFW_KEY_6 -> UiKey.DIGIT_6;
            case GLFW.GLFW_KEY_7 -> UiKey.DIGIT_7;
            case GLFW.GLFW_KEY_8 -> UiKey.DIGIT_8;
            case GLFW.GLFW_KEY_9 -> UiKey.DIGIT_9;
            case GLFW.GLFW_KEY_SEMICOLON -> UiKey.SEMICOLON;
            case GLFW.GLFW_KEY_EQUAL -> UiKey.EQUAL;
            case GLFW.GLFW_KEY_A -> UiKey.A;
            case GLFW.GLFW_KEY_B -> UiKey.B;
            case GLFW.GLFW_KEY_C -> UiKey.C;
            case GLFW.GLFW_KEY_D -> UiKey.D;
            case GLFW.GLFW_KEY_E -> UiKey.E;
            case GLFW.GLFW_KEY_F -> UiKey.F;
            case GLFW.GLFW_KEY_G -> UiKey.G;
            case GLFW.GLFW_KEY_H -> UiKey.H;
            case GLFW.GLFW_KEY_I -> UiKey.I;
            case GLFW.GLFW_KEY_J -> UiKey.J;
            case GLFW.GLFW_KEY_K -> UiKey.K;
            case GLFW.GLFW_KEY_L -> UiKey.L;
            case GLFW.GLFW_KEY_M -> UiKey.M;
            case GLFW.GLFW_KEY_N -> UiKey.N;
            case GLFW.GLFW_KEY_O -> UiKey.O;
            case GLFW.GLFW_KEY_P -> UiKey.P;
            case GLFW.GLFW_KEY_Q -> UiKey.Q;
            case GLFW.GLFW_KEY_R -> UiKey.R;
            case GLFW.GLFW_KEY_S -> UiKey.S;
            case GLFW.GLFW_KEY_T -> UiKey.T;
            case GLFW.GLFW_KEY_U -> UiKey.U;
            case GLFW.GLFW_KEY_V -> UiKey.V;
            case GLFW.GLFW_KEY_W -> UiKey.W;
            case GLFW.GLFW_KEY_X -> UiKey.X;
            case GLFW.GLFW_KEY_Y -> UiKey.Y;
            case GLFW.GLFW_KEY_Z -> UiKey.Z;
            case GLFW.GLFW_KEY_LEFT_BRACKET -> UiKey.LEFT_BRACKET;
            case GLFW.GLFW_KEY_BACKSLASH -> UiKey.BACKSLASH;
            case GLFW.GLFW_KEY_RIGHT_BRACKET -> UiKey.RIGHT_BRACKET;
            case GLFW.GLFW_KEY_GRAVE_ACCENT -> UiKey.GRAVE_ACCENT;
            case GLFW.GLFW_KEY_WORLD_1 -> UiKey.WORLD_1;
            case GLFW.GLFW_KEY_WORLD_2 -> UiKey.WORLD_2;

            case GLFW.GLFW_KEY_ESCAPE -> UiKey.ESCAPE;
            case GLFW.GLFW_KEY_ENTER -> UiKey.ENTER;
            case GLFW.GLFW_KEY_TAB -> UiKey.TAB;
            case GLFW.GLFW_KEY_BACKSPACE -> UiKey.BACKSPACE;
            case GLFW.GLFW_KEY_INSERT -> UiKey.INSERT;
            case GLFW.GLFW_KEY_DELETE -> UiKey.DELETE;
            case GLFW.GLFW_KEY_RIGHT -> UiKey.RIGHT;
            case GLFW.GLFW_KEY_LEFT -> UiKey.LEFT;
            case GLFW.GLFW_KEY_DOWN -> UiKey.DOWN;
            case GLFW.GLFW_KEY_UP -> UiKey.UP;
            case GLFW.GLFW_KEY_PAGE_UP -> UiKey.PAGE_UP;
            case GLFW.GLFW_KEY_PAGE_DOWN -> UiKey.PAGE_DOWN;
            case GLFW.GLFW_KEY_HOME -> UiKey.HOME;
            case GLFW.GLFW_KEY_END -> UiKey.END;

            case GLFW.GLFW_KEY_CAPS_LOCK -> UiKey.CAPS_LOCK;
            case GLFW.GLFW_KEY_SCROLL_LOCK -> UiKey.SCROLL_LOCK;
            case GLFW.GLFW_KEY_NUM_LOCK -> UiKey.NUM_LOCK;
            case GLFW.GLFW_KEY_PRINT_SCREEN -> UiKey.PRINT_SCREEN;
            case GLFW.GLFW_KEY_PAUSE -> UiKey.PAUSE;

            case GLFW.GLFW_KEY_F1 -> UiKey.F1;
            case GLFW.GLFW_KEY_F2 -> UiKey.F2;
            case GLFW.GLFW_KEY_F3 -> UiKey.F3;
            case GLFW.GLFW_KEY_F4 -> UiKey.F4;
            case GLFW.GLFW_KEY_F5 -> UiKey.F5;
            case GLFW.GLFW_KEY_F6 -> UiKey.F6;
            case GLFW.GLFW_KEY_F7 -> UiKey.F7;
            case GLFW.GLFW_KEY_F8 -> UiKey.F8;
            case GLFW.GLFW_KEY_F9 -> UiKey.F9;
            case GLFW.GLFW_KEY_F10 -> UiKey.F10;
            case GLFW.GLFW_KEY_F11 -> UiKey.F11;
            case GLFW.GLFW_KEY_F12 -> UiKey.F12;
            case GLFW.GLFW_KEY_F13 -> UiKey.F13;
            case GLFW.GLFW_KEY_F14 -> UiKey.F14;
            case GLFW.GLFW_KEY_F15 -> UiKey.F15;
            case GLFW.GLFW_KEY_F16 -> UiKey.F16;
            case GLFW.GLFW_KEY_F17 -> UiKey.F17;
            case GLFW.GLFW_KEY_F18 -> UiKey.F18;
            case GLFW.GLFW_KEY_F19 -> UiKey.F19;
            case GLFW.GLFW_KEY_F20 -> UiKey.F20;
            case GLFW.GLFW_KEY_F21 -> UiKey.F21;
            case GLFW.GLFW_KEY_F22 -> UiKey.F22;
            case GLFW.GLFW_KEY_F23 -> UiKey.F23;
            case GLFW.GLFW_KEY_F24 -> UiKey.F24;
            case GLFW.GLFW_KEY_F25 -> UiKey.F25;

            case GLFW.GLFW_KEY_KP_0 -> UiKey.KP_0;
            case GLFW.GLFW_KEY_KP_1 -> UiKey.KP_1;
            case GLFW.GLFW_KEY_KP_2 -> UiKey.KP_2;
            case GLFW.GLFW_KEY_KP_3 -> UiKey.KP_3;
            case GLFW.GLFW_KEY_KP_4 -> UiKey.KP_4;
            case GLFW.GLFW_KEY_KP_5 -> UiKey.KP_5;
            case GLFW.GLFW_KEY_KP_6 -> UiKey.KP_6;
            case GLFW.GLFW_KEY_KP_7 -> UiKey.KP_7;
            case GLFW.GLFW_KEY_KP_8 -> UiKey.KP_8;
            case GLFW.GLFW_KEY_KP_9 -> UiKey.KP_9;
            case GLFW.GLFW_KEY_KP_DECIMAL -> UiKey.KP_DECIMAL;
            case GLFW.GLFW_KEY_KP_DIVIDE -> UiKey.KP_DIVIDE;
            case GLFW.GLFW_KEY_KP_MULTIPLY -> UiKey.KP_MULTIPLY;
            case GLFW.GLFW_KEY_KP_SUBTRACT -> UiKey.KP_SUBTRACT;
            case GLFW.GLFW_KEY_KP_ADD -> UiKey.KP_ADD;
            case GLFW.GLFW_KEY_KP_ENTER -> UiKey.KP_ENTER;
            case GLFW.GLFW_KEY_KP_EQUAL -> UiKey.KP_EQUAL;

            case GLFW.GLFW_KEY_LEFT_SHIFT -> UiKey.LEFT_SHIFT;
            case GLFW.GLFW_KEY_LEFT_CONTROL -> UiKey.LEFT_CONTROL;
            case GLFW.GLFW_KEY_LEFT_ALT -> UiKey.LEFT_ALT;
            case GLFW.GLFW_KEY_LEFT_SUPER -> UiKey.LEFT_META;
            case GLFW.GLFW_KEY_RIGHT_SHIFT -> UiKey.RIGHT_SHIFT;
            case GLFW.GLFW_KEY_RIGHT_CONTROL -> UiKey.RIGHT_CONTROL;
            case GLFW.GLFW_KEY_RIGHT_ALT -> UiKey.RIGHT_ALT;
            case GLFW.GLFW_KEY_RIGHT_SUPER -> UiKey.RIGHT_META;
            case GLFW.GLFW_KEY_MENU -> UiKey.MENU;
            default -> UiKey.UNKNOWN;
        };
    }
}
