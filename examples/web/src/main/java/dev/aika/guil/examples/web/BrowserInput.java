package dev.aika.guil.examples.web;

import dev.aika.guil.ui.Button;
import dev.aika.guil.ui.KeyModifiers;
import dev.aika.guil.ui.TextField;
import dev.aika.guil.ui.UiKey;
import dev.aika.guil.ui.UiRuntime;
import org.teavm.jso.JSBody;
import org.teavm.jso.JSProperty;
import org.teavm.jso.browser.Window;
import org.teavm.jso.dom.events.EventListener;
import org.teavm.jso.dom.events.KeyboardEvent;
import org.teavm.jso.dom.events.MouseEvent;
import org.teavm.jso.dom.html.HTMLCanvasElement;
import org.teavm.jso.dom.html.HTMLDocument;
import org.teavm.jso.dom.html.HTMLElement;
import org.teavm.jso.dom.html.HTMLInputElement;

final class BrowserInput {
    private final HTMLCanvasElement canvas;
    private final UiRuntime runtime;
    private final HTMLInputElement textInput;
    private double mouseX = Double.NaN;
    private double mouseY = Double.NaN;
    private boolean dragging;
    private boolean composing;

    BrowserInput(HTMLCanvasElement canvas, UiRuntime runtime) {
        this.canvas = canvas;
        this.runtime = runtime;
        HTMLDocument document = HTMLDocument.current();
        // A native input lets the browser handle IME composition and deliver committed text.
        textInput = (HTMLInputElement) document.createElement("input");
        textInput.setAttribute("tabindex", "-1");
        textInput.setAttribute("aria-label", "Demo text input");
        textInput.setAttribute("autocomplete", "off");
        textInput.setAttribute("style", "position:fixed;opacity:0;pointer-events:none;"
            + "width:1px;height:1px;padding:0;font-size:16px");
        canvas.getParentNode().insertBefore(textInput, canvas.getNextSibling());

        canvas.addEventListener("pointerdown", (EventListener<PointerEvent>) this::pointerDown);
        canvas.addEventListener("pointermove", (EventListener<PointerEvent>) this::pointerMove);
        canvas.addEventListener("pointerup", (EventListener<PointerEvent>) this::pointerUp);
        canvas.addEventListener("lostpointercapture", event -> cancelDrag());
        canvas.addEventListener("pointerleave", event -> mouseX = mouseY = Double.NaN);
        canvas.addEventListener("keydown", (EventListener<KeyboardEvent>) this::keyDown);
        textInput.addEventListener("keydown", (EventListener<KeyboardEvent>) this::keyDown);
        textInput.addEventListener("compositionstart", event -> composing = true);
        textInput.addEventListener("compositionend", event -> {
            composing = false;
            commitInput();
        });
        textInput.addEventListener("input", event -> {
            if (!composing) commitInput();
        });
        document.addEventListener("focusin", event -> {
            HTMLElement active = document.getActiveElement();
            if (active != canvas && active != textInput) runtime.clearFocus();
        });
        Window.current().addEventListener("blur", event -> {
            cancelDrag();
            runtime.clearFocus();
            mouseX = mouseY = Double.NaN;
        });
    }

    double mouseX() { return mouseX; }
    double mouseY() { return mouseY; }

    private void pointerDown(PointerEvent event) {
        if (!event.isPrimary() || event.getButton() != 0) return;
        mouseX = event.getOffsetX();
        mouseY = event.getOffsetY();
        dragging = runtime.mouseDown(mouseX, mouseY, 0);
        if (dragging) capturePointer(canvas, event.getPointerId());
        event.preventDefault();
        focusInput();
    }

    private void pointerMove(PointerEvent event) {
        if (!event.isPrimary()) return;
        double x = event.getOffsetX();
        double y = event.getOffsetY();
        if (dragging) runtime.mouseDrag(x, y, 0, x - mouseX, y - mouseY);
        else runtime.mouseMove(x, y);
        mouseX = x;
        mouseY = y;
    }

    private void pointerUp(PointerEvent event) {
        if (!dragging || !event.isPrimary() || event.getButton() != 0) return;
        dragging = false;
        mouseX = event.getOffsetX();
        mouseY = event.getOffsetY();
        runtime.mouseUp(mouseX, mouseY, 0);
    }

    private void cancelDrag() {
        if (!dragging) return;
        dragging = false;
        runtime.mouseUp(Double.NaN, Double.NaN, 0);
    }

    private void keyDown(KeyboardEvent event) {
        if (composing || event.getKeyCode() == 229) return;
        UiKey key = switch (event.getKey()) {
            case "Tab" -> UiKey.TAB;
            case "Enter" -> UiKey.ENTER;
            case " " -> UiKey.SPACE;
            case "Backspace" -> UiKey.BACKSPACE;
            case "Delete" -> UiKey.DELETE;
            case "ArrowLeft" -> UiKey.LEFT;
            case "ArrowRight" -> UiKey.RIGHT;
            case "Home" -> UiKey.HOME;
            case "End" -> UiKey.END;
            case "a", "A" -> UiKey.A;
            default -> null;
        };
        if (key == null) return;
        // Allow normal browser Tab navigation at either end of the demo's focus order.
        if (key == UiKey.TAB && (event.isShiftKey() ? runtime.focused() instanceof Button
            : runtime.focused() instanceof TextField)) {
            runtime.clearFocus();
            return;
        }
        int modifiers = (event.isShiftKey() ? KeyModifiers.SHIFT : 0)
            | (event.isCtrlKey() ? KeyModifiers.CONTROL : 0)
            | (event.isAltKey() ? KeyModifiers.ALT : 0)
            | (event.isMetaKey() ? KeyModifiers.META : 0);
        if (runtime.keyDown(key, modifiers)) {
            event.preventDefault();
            if (key == UiKey.TAB) focusInput();
        }
    }

    private void focusInput() {
        if (runtime.focused() instanceof TextField field) {
            var canvasRect = canvas.getBoundingClientRect();
            textInput.getStyle().setProperty("left", (canvasRect.getLeft() + field.bounds().left()) + "px");
            textInput.getStyle().setProperty("top", (canvasRect.getTop() + field.bounds().bottom()) + "px");
            focusWithoutScroll(textInput);
        } else {
            focusWithoutScroll(canvas);
        }
    }

    private void commitInput() {
        String value = textInput.getValue();
        textInput.setValue("");
        for (int offset = 0; offset < value.length();) {
            int codePoint = value.codePointAt(offset);
            runtime.charTyped(codePoint);
            offset += Character.charCount(codePoint);
        }
    }

    interface PointerEvent extends MouseEvent {
        @JSProperty int getPointerId();
        @JSProperty("isPrimary") boolean isPrimary();
    }

    @JSBody(params = {"canvas", "id"}, script = "canvas.setPointerCapture(id);")
    private static native void capturePointer(HTMLCanvasElement canvas, int id);

    @JSBody(params = "element", script = "element.focus({preventScroll: true});")
    private static native void focusWithoutScroll(HTMLElement element);
}
