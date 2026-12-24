package dev.aika.guil.examples.web;

import dev.aika.guil.ui.KeyModifiers;
import dev.aika.guil.ui.UiKey;
import dev.aika.guil.ui.UiRuntime;
import org.teavm.jso.JSBody;
import org.teavm.jso.JSProperty;
import org.teavm.jso.browser.Window;
import org.teavm.jso.dom.events.EventListener;
import org.teavm.jso.dom.events.KeyboardEvent;
import org.teavm.jso.dom.events.MouseEvent;
import org.teavm.jso.dom.html.HTMLCanvasElement;

import java.util.function.Supplier;

final class BrowserInput {
    private double mouseX = Double.NaN;
    private double mouseY = Double.NaN;
    private int capturedPointer = -1;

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
        canvas.addEventListener("focus", event -> {
            UiRuntime ui = runtime.get();
            if (ui.focused() == null) ui.keyDown(UiKey.TAB);
        });
        canvas.addEventListener("blur", event -> {
            UiRuntime ui = runtime.get();
            cancelPointer(ui);
            ui.clearFocus();
        });
        canvas.addEventListener("keydown", (EventListener<KeyboardEvent>) event -> {
            UiKey key = switch (event.getKey()) {
                case "Enter" -> UiKey.ENTER;
                case " " -> UiKey.SPACE;
                case "ArrowLeft" -> UiKey.LEFT;
                case "ArrowRight" -> UiKey.RIGHT;
                case "ArrowUp" -> UiKey.UP;
                case "ArrowDown" -> UiKey.DOWN;
                case "Home" -> UiKey.HOME;
                case "End" -> UiKey.END;
                default -> null;
            };
            if (key == null) return;
            int modifiers = (event.isShiftKey() ? KeyModifiers.SHIFT : 0)
                | (event.isCtrlKey() ? KeyModifiers.CONTROL : 0)
                | (event.isAltKey() ? KeyModifiers.ALT : 0)
                | (event.isMetaKey() ? KeyModifiers.META : 0);
            if (runtime.get().keyDown(key, modifiers)) event.preventDefault();
        });
        Window.current().addEventListener("blur", event -> cancelPointer(runtime.get()));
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
