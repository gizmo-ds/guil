package dev.aika.guil.examples.web;

import dev.aika.guil.examples.shared.DemoKeys;
import dev.aika.guil.ui.KeyModifiers;
import dev.aika.guil.ui.UiKey;
import dev.aika.guil.ui.UiKeyEvent;
import dev.aika.guil.ui.UiRuntime;
import org.teavm.jso.JSBody;
import org.teavm.jso.JSProperty;
import org.teavm.jso.browser.Window;
import org.teavm.jso.dom.events.EventListener;
import org.teavm.jso.dom.events.KeyboardEvent;
import org.teavm.jso.dom.events.MouseEvent;
import org.teavm.jso.dom.html.HTMLCanvasElement;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

final class BrowserInput {
    private static final Map<String, UiKey> KEY_RANGES = new HashMap<>();

    static {
        for (UiKey letter : DemoKeys.LETTERS) KEY_RANGES.put("Key" + letter.name(), letter);
        for (int i = 0; i < 10; i++) {
            KEY_RANGES.put("Digit" + i, DemoKeys.DIGITS.get(i));
            KEY_RANGES.put("Numpad" + i, DemoKeys.NUMPAD.get(i));
        }
        for (UiKey function : DemoKeys.FUNCTION_KEYS) KEY_RANGES.put(function.name(), function);
    }

    private double mouseX = Double.NaN;
    private double mouseY = Double.NaN;
    private int capturedPointer = -1;
    private boolean backwardTab;

    BrowserInput(HTMLCanvasElement canvas, Supplier<UiRuntime> runtime) {
        canvas.addEventListener("pointerdown", (EventListener<PointerEvent>) event -> {
            if (capturedPointer != -1 || !event.isPrimary() || event.getButton() != 0) return;
            updatePointer(event);
            if (runtime.get().mouseDown(mouseX, mouseY, 0)) {
                capturedPointer = event.getPointerId();
                capturePointer(canvas, capturedPointer);
                canvas.focus();
                event.preventDefault();
            }
        });
        canvas.addEventListener("pointermove", (EventListener<PointerEvent>) event -> {
            if (!event.isPrimary() || (capturedPointer != -1 && event.getPointerId() != capturedPointer)) return;
            double previousX = mouseX, previousY = mouseY;
            updatePointer(event);
            if (event.getPointerId() == capturedPointer && Double.isFinite(previousX)) {
                runtime.get().mouseDrag(mouseX, mouseY, 0, mouseX - previousX, mouseY - previousY);
            }
        });
        canvas.addEventListener("pointerup", (EventListener<PointerEvent>) event -> {
            if (event.getPointerId() != capturedPointer || event.getButton() != 0) return;
            updatePointer(event);
            capturedPointer = -1;
            runtime.get().mouseUp(mouseX, mouseY, 0);
        });
        canvas.addEventListener("lostpointercapture", (EventListener<PointerEvent>) event -> {
            if (event.getPointerId() == capturedPointer) cancelPointer(runtime.get());
        });
        canvas.addEventListener("pointerleave", (EventListener<PointerEvent>) event -> {
            if (event.isPrimary() && capturedPointer == -1) clearPointer();
        });
        canvas.addEventListener("wheel", (EventListener<WheelEvent>) event -> {
            if (event.isCtrlKey()) return;
            double pixelsPerUnit = switch (event.getDeltaMode()) {
                case 1 -> 16;
                case 2 -> canvas.getClientHeight();
                default -> 1;
            };
            double steps = -event.getDeltaY() * pixelsPerUnit / 100;
            if (runtime.get().mouseScroll(event.getOffsetX(), event.getOffsetY(), 0, steps)) event.preventDefault();
        });
        // The keydown that moves focus into the canvas targets the previous element.
        Window.current().addEventListener("keydown", (EventListener<KeyboardEvent>) event ->
            backwardTab = "Tab".equals(event.getKey()) && event.isShiftKey() && !isBrowserShortcut(event));
        Window.current().addEventListener("keyup", event -> backwardTab = false);
        canvas.addEventListener("focus", event -> {
            UiRuntime ui = runtime.get();
            if (capturedPointer == -1 && ui.focused() == null) {
                ui.keyDown(UiKey.TAB, backwardTab ? KeyModifiers.SHIFT : 0);
            }
        });
        canvas.addEventListener("blur", event -> {
            UiRuntime ui = runtime.get();
            cancelPointer(ui);
            ui.clearFocus();
        });
        canvas.addEventListener("keydown", (EventListener<KeyboardEvent>) event -> dispatchKey(runtime.get(), event, true));
        canvas.addEventListener("keyup", (EventListener<KeyboardEvent>) event -> dispatchKey(runtime.get(), event, false));
        Window.current().addEventListener("blur", event -> {
            backwardTab = false;
            cancelPointer(runtime.get());
        });
    }

    private static boolean isBrowserShortcut(KeyboardEvent event) {
        return event.isCtrlKey() || event.isMetaKey() || event.isAltKey();
    }

    private static void dispatchKey(UiRuntime ui, KeyboardEvent event, boolean pressed) {
        UiKey key = mapKey(event.getKey(), event.getCode(), event.getLocation());
        if (key == UiKey.TAB && isBrowserShortcut(event)) return;
        int modifiers = (event.isShiftKey() ? KeyModifiers.SHIFT : 0)
            | (event.isCtrlKey() ? KeyModifiers.CONTROL : 0)
            | (event.isAltKey() ? KeyModifiers.ALT : 0)
            | (event.isMetaKey() ? KeyModifiers.META : 0);
        var input = new UiKeyEvent(key, event.getKeyCode(), UiKeyEvent.NO_CODE, modifiers, pressed && event.isRepeat());
        if (pressed ? ui.keyDown(input) : ui.keyUp(input)) event.preventDefault();
    }

    private static UiKey mapKey(String key, String code, int location) {
        if (code == null || code.equals("Unidentified")) code = "";
        if (key == null || key.isEmpty() || key.equals("Unidentified")) key = code;
        boolean numpad = location == KeyboardEvent.DOM_KEY_LOCATION_NUMPAD || code.startsWith("Numpad");
        boolean right = location == KeyboardEvent.DOM_KEY_LOCATION_RIGHT || code.endsWith("Right");
        // Preserve layout-specific shortcuts (e.g. Y/Z), but use code for shifted digits and punctuation.
        if (key.length() == 1) {
            char c = key.charAt(0);
            if (c >= 'a' && c <= 'z') return DemoKeys.LETTERS.get(c - 'a');
            if (c >= 'A' && c <= 'Z') return DemoKeys.LETTERS.get(c - 'A');
            if (c >= '0' && c <= '9') return (numpad ? DemoKeys.NUMPAD : DemoKeys.DIGITS).get(c - '0');
            if (c != ' ' && !code.isEmpty()) key = code;
        }
        return switch (key) {
            case "Tab" -> UiKey.TAB;
            case "Enter" -> numpad ? UiKey.KP_ENTER : UiKey.ENTER;
            case " ", "Space" -> UiKey.SPACE;
            case "Escape" -> UiKey.ESCAPE;
            case "Backspace" -> UiKey.BACKSPACE;
            case "Delete" -> UiKey.DELETE;
            case "Insert" -> UiKey.INSERT;
            case "ArrowLeft" -> UiKey.LEFT;
            case "ArrowRight" -> UiKey.RIGHT;
            case "ArrowUp" -> UiKey.UP;
            case "ArrowDown" -> UiKey.DOWN;
            case "Home" -> UiKey.HOME;
            case "End" -> UiKey.END;
            case "PageUp" -> UiKey.PAGE_UP;
            case "PageDown" -> UiKey.PAGE_DOWN;
            case "CapsLock" -> UiKey.CAPS_LOCK;
            case "ScrollLock" -> UiKey.SCROLL_LOCK;
            case "NumLock" -> UiKey.NUM_LOCK;
            case "PrintScreen" -> UiKey.PRINT_SCREEN;
            case "Pause" -> UiKey.PAUSE;
            case "Shift", "ShiftLeft", "ShiftRight" -> right ? UiKey.RIGHT_SHIFT : UiKey.LEFT_SHIFT;
            case "Control", "ControlLeft", "ControlRight" -> right ? UiKey.RIGHT_CONTROL : UiKey.LEFT_CONTROL;
            case "Alt", "AltLeft", "AltRight" -> right ? UiKey.RIGHT_ALT : UiKey.LEFT_ALT;
            case "AltGraph" -> UiKey.RIGHT_ALT;
            case "Meta", "OS", "MetaLeft", "MetaRight" -> right ? UiKey.RIGHT_META : UiKey.LEFT_META;
            case "ContextMenu" -> UiKey.MENU;
            case "Quote", "'" -> UiKey.APOSTROPHE;
            case "Comma", "," -> numpad ? UiKey.KP_DECIMAL : UiKey.COMMA;
            case "Minus", "-" -> numpad ? UiKey.KP_SUBTRACT : UiKey.MINUS;
            case "Period", "." -> numpad ? UiKey.KP_DECIMAL : UiKey.PERIOD;
            case "Slash", "/" -> numpad ? UiKey.KP_DIVIDE : UiKey.SLASH;
            case "Semicolon", ";" -> UiKey.SEMICOLON;
            case "Equal", "=" -> numpad ? UiKey.KP_EQUAL : UiKey.EQUAL;
            case "BracketLeft", "[" -> UiKey.LEFT_BRACKET;
            case "Backslash", "\\" -> UiKey.BACKSLASH;
            case "BracketRight", "]" -> UiKey.RIGHT_BRACKET;
            case "Backquote", "`" -> UiKey.GRAVE_ACCENT;
            case "NumpadDecimal", "NumpadComma" -> UiKey.KP_DECIMAL;
            case "NumpadDivide" -> UiKey.KP_DIVIDE;
            case "NumpadMultiply" -> UiKey.KP_MULTIPLY;
            case "NumpadSubtract" -> UiKey.KP_SUBTRACT;
            case "NumpadAdd" -> UiKey.KP_ADD;
            case "NumpadEnter" -> UiKey.KP_ENTER;
            case "NumpadEqual" -> UiKey.KP_EQUAL;
            case "+" -> numpad ? UiKey.KP_ADD : UiKey.UNKNOWN;
            case "*" -> numpad ? UiKey.KP_MULTIPLY : UiKey.UNKNOWN;
            default -> KEY_RANGES.getOrDefault(code.isEmpty() ? key : code, UiKey.UNKNOWN);
        };
    }

    private void cancelPointer(UiRuntime ui) {
        capturedPointer = -1;
        clearPointer();
        ui.cancelPointerCapture();
    }

    double mouseX() { return mouseX; }
    double mouseY() { return mouseY; }

    private void updatePointer(MouseEvent event) {
        mouseX = event.getOffsetX();
        mouseY = event.getOffsetY();
    }

    private void clearPointer() {
        mouseX = mouseY = Double.NaN;
    }

    interface WheelEvent extends MouseEvent {
        @JSProperty("ctrlKey") boolean isCtrlKey();
        @JSProperty int getDeltaMode();
        @JSProperty double getDeltaY();
    }

    interface PointerEvent extends MouseEvent {
        @JSProperty int getPointerId();
        @JSProperty("isPrimary") boolean isPrimary();
    }

    @JSBody(params = {"canvas", "id"}, script = "canvas.setPointerCapture(id);")
    private static native void capturePointer(HTMLCanvasElement canvas, int id);
}
