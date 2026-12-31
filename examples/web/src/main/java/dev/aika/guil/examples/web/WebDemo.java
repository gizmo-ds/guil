package dev.aika.guil.examples.web;

import dev.aika.guil.examples.shared.DemoScenes;
import dev.aika.guil.ui.GcssStyleSheet;
import dev.aika.guil.ui.CursorShape;
import dev.aika.guil.ui.Element;
import dev.aika.guil.ui.TextMeasurer;
import dev.aika.guil.ui.UiHost;
import dev.aika.guil.ui.UiRuntime;
import org.teavm.jso.browser.Window;
import org.teavm.jso.dom.html.HTMLCanvasElement;
import org.teavm.jso.dom.html.HTMLDocument;
import org.teavm.jso.dom.html.HTMLSelectElement;

public final class WebDemo {
    private final HTMLCanvasElement canvas;
    private final CanvasSurface surface;
    private final GcssStyleSheet sheet;
    private final BrowserInput input;
    private UiRuntime runtime;
    private CursorShape cursor;

    private WebDemo(HTMLCanvasElement canvas, GcssStyleSheet sheet) {
        this.canvas = canvas;
        this.sheet = sheet;
        surface = new CanvasSurface(canvas);
        input = new BrowserInput(canvas, () -> runtime);
    }

    public static void main(String[] args) {
        HTMLDocument document = HTMLDocument.current();
        HTMLCanvasElement canvas = (HTMLCanvasElement) document.getElementById("demo");
        HTMLSelectElement selector = (HTMLSelectElement) document.getElementById("example");
        WebDemo demo = new WebDemo(canvas, GcssStyleSheet.parse(document.getElementById("guil-gcss").getTextContent()));
        demo.show(selector.getValue());
        selector.addEventListener("change", event -> demo.show(selector.getValue()));
        demo.renderFrame();
    }

    private void show(String example) {
        Element scene = switch (example) {
            case "Tree" -> DemoScenes::tree;
            case "Flexbox" -> scope -> DemoScenes.flexbox();
            case "Grid" -> scope -> DemoScenes.grid();
            case "Block" -> scope -> DemoScenes.block();
            default -> DemoScenes::counter;
        };
        UiRuntime next = new UiRuntime(scene, new UiHost() {
            @Override public TextMeasurer textMeasurer() { return surface; }
            @Override public boolean wrapTabFocus() { return false; }
        }, canvas.getClientWidth(), canvas.getClientHeight());
        next.root().addClass("web");
        next.styleSheet(sheet);
        if (runtime != null) runtime.close();
        runtime = next;

        if (example.equals("Counter") || example.equals("Tree")) {
            canvas.setAttribute("tabindex", "0");
            canvas.removeAttribute("role");
            canvas.setAttribute("aria-describedby", "demo-help");
        } else {
            canvas.removeAttribute("tabindex");
            canvas.setAttribute("role", "img");
            canvas.removeAttribute("aria-describedby");
        }
        canvas.setAttribute("aria-label", switch (example) {
            case "Tree" -> "Tree with expandable branches and optional connector lines";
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
            CursorShape next = runtime.cursorAt(input.mouseX(), input.mouseY());
            if (next != cursor) {
                cursor = next;
                canvas.getStyle().setProperty("cursor", switch (cursor) {
                    case POINTER -> "pointer";
                    case GRAB -> "grab";
                    case GRABBING -> "grabbing";
                    case TEXT -> "text";
                    case RESIZE_EW -> "ew-resize";
                    case RESIZE_NS -> "ns-resize";
                    case DISABLED -> "not-allowed";
                    default -> "default";
                });
            }
        }
        Window.requestAnimationFrame(time -> renderFrame());
    }
}
