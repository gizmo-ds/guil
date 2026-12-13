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

    BrowserInput(HTMLCanvasElement canvas, Supplier<UiRuntime> runtime) {
        canvas.addEventListener("pointerdown", (EventListener<PointerEvent>) event -> {
            if (!event.isPrimary() || event.getButton() != 0) return;
            updatePointer(event);
            if (runtime.get().mouseDown(mouseX, mouseY, 0)) {
                capturePointer(canvas, event.getPointerId());
                canvas.focus();
                event.preventDefault();
            }
        });
        canvas.addEventListener("pointermove", (EventListener<PointerEvent>) event -> {
            if (event.isPrimary()) updatePointer(event);
        });
        canvas.addEventListener("pointerup", (EventListener<PointerEvent>) event -> {
            if (!event.isPrimary() || event.getButton() != 0) return;
            updatePointer(event);
            runtime.get().mouseUp(mouseX, mouseY, 0);
        });
        canvas.addEventListener("lostpointercapture", event -> runtime.get().mouseUp(Double.NaN, Double.NaN, 0));
        canvas.addEventListener("pointerleave", event -> clearPointer());
        canvas.addEventListener("focus", event -> runtime.get().keyDown(UiKey.TAB));
        canvas.addEventListener("blur", event -> runtime.get().clearFocus());
        canvas.addEventListener("keydown", (EventListener<KeyboardEvent>) event -> {
            UiKey key = switch (event.getKey()) {
                case "Enter" -> UiKey.ENTER;
                case " " -> UiKey.SPACE;
                default -> null;
            };
            if (key == null) return;
            int modifiers = (event.isShiftKey() ? KeyModifiers.SHIFT : 0)
                | (event.isCtrlKey() ? KeyModifiers.CONTROL : 0)
                | (event.isAltKey() ? KeyModifiers.ALT : 0)
                | (event.isMetaKey() ? KeyModifiers.META : 0);
            if (runtime.get().keyDown(key, modifiers)) event.preventDefault();
        });
        Window.current().addEventListener("blur", event -> {
            runtime.get().mouseUp(Double.NaN, Double.NaN, 0);
            clearPointer();
        });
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

    interface PointerEvent extends MouseEvent {
        @JSProperty int getPointerId();
        @JSProperty("isPrimary") boolean isPrimary();
    }

    @JSBody(params = {"canvas", "id"}, script = "canvas.setPointerCapture(id);")
    private static native void capturePointer(HTMLCanvasElement canvas, int id);
}
