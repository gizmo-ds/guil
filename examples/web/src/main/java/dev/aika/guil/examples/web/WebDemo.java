package dev.aika.guil.examples.web;

import dev.aika.guil.examples.shared.DemoScenes;
import dev.aika.guil.ui.Element;
import dev.aika.guil.ui.UiRuntime;
import org.teavm.jso.browser.Window;
import org.teavm.jso.dom.html.HTMLCanvasElement;
import org.teavm.jso.dom.html.HTMLDocument;
import org.teavm.jso.dom.html.HTMLSelectElement;

public final class WebDemo {
    private final HTMLCanvasElement canvas;
    private final CanvasSurface surface;
    private final BrowserInput input;
    private UiRuntime runtime;

    private WebDemo(HTMLCanvasElement canvas) {
        this.canvas = canvas;
        surface = new CanvasSurface(canvas);
        input = new BrowserInput(canvas, () -> runtime);
    }

    public static void main(String[] args) {
        HTMLDocument document = HTMLDocument.current();
        HTMLCanvasElement canvas = (HTMLCanvasElement) document.getElementById("demo");
        HTMLSelectElement selector = (HTMLSelectElement) document.getElementById("example");
        WebDemo demo = new WebDemo(canvas);
        demo.show(selector.getValue());
        selector.addEventListener("change", event -> demo.show(selector.getValue()));
        demo.renderFrame();
    }

    private void show(String example) {
        Element scene = switch (example) {
            case "Flexbox" -> scope -> DemoScenes.flexbox();
            case "Grid" -> scope -> DemoScenes.grid();
            case "Block" -> scope -> DemoScenes.block();
            default -> DemoScenes::counter;
        };
        UiRuntime next = new UiRuntime(scene, () -> surface, canvas.getClientWidth(), canvas.getClientHeight());
        if (runtime != null) runtime.close();
        runtime = next;

        if (example.equals("Counter")) {
            canvas.setAttribute("tabindex", "0");
            canvas.removeAttribute("role");
            canvas.setAttribute("aria-describedby", "demo-help");
        } else {
            canvas.removeAttribute("tabindex");
            canvas.setAttribute("role", "img");
            canvas.removeAttribute("aria-describedby");
        }
        canvas.setAttribute("aria-label", switch (example) {
            case "Flexbox" -> "Flexbox wrapping row with eight items";
            case "Grid" -> "Grid with items spanning one, two, and three columns";
            case "Block" -> "Block vertical flow with full-width, 70%, and 45% rows";
            default -> "Counter";
        });
    }

    private void renderFrame() {
        int width = canvas.getClientWidth();
        int height = canvas.getClientHeight();
        if (width > 0 && height > 0) {
            surface.prepareFrame(width, height);
            runtime.resize(width, height);
            runtime.render(surface, input.mouseX(), input.mouseY());
        }
        Window.requestAnimationFrame(time -> renderFrame());
    }
}
