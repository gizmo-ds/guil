package dev.aika.guil.examples.web;

import dev.aika.guil.Align;
import dev.aika.guil.Display;
import dev.aika.guil.FlexWrap;
import dev.aika.guil.Track;
import dev.aika.guil.ui.Element;
import dev.aika.guil.ui.State;
import dev.aika.guil.ui.TextMeasurer;
import dev.aika.guil.ui.Ui;
import dev.aika.guil.ui.UiHost;
import dev.aika.guil.ui.UiNode;
import dev.aika.guil.ui.UiRuntime;
import dev.aika.guil.ui.UiTheme;
import org.teavm.jso.browser.Window;
import org.teavm.jso.dom.html.HTMLCanvasElement;
import org.teavm.jso.dom.html.HTMLDocument;

public final class WebDemo {
    private static final int INK = 0xFF173C35;
    private static final int MUTED = 0xFF52685C;
    private static final int ACCENT = 0xFFE3A72F;
    private static final int PAPER = 0xFFFBFAF5;
    private static final int TILE = 0xFFE4EAE1;
    private static final int HIGHLIGHT = 0xFFF3D489;
    private static final UiTheme THEME = UiTheme.builder()
        .textColor(INK)
        .buttonBackground(HIGHLIGHT)
        .buttonHoverBackground(0xFFF8E3B0)
        .buttonPressedBackground(ACCENT)
        .focusOutlineColor(INK)
        .controlBackground(0xFFFFFFFF)
        .controlBorder(0xFF9AA99D)
        .controlFocusedBorder(INK)
        .placeholderColor(MUTED)
        .build();

    private WebDemo() { }

    public static void main(String[] args) {
        HTMLDocument document = HTMLDocument.current();
        HTMLCanvasElement canvas = (HTMLCanvasElement) document.getElementById("demo");
        CanvasSurface surface = new CanvasSurface(canvas);
        UiRuntime runtime = createRuntime(scene(), canvas, surface);
        BrowserInput input = new BrowserInput(canvas, runtime);
        renderFrame(canvas, surface, runtime, input);

        HTMLCanvasElement layouts = (HTMLCanvasElement) document.getElementById("layouts");
        CanvasSurface layoutsSurface = new CanvasSurface(layouts);
        UiRuntime layoutsRuntime = createRuntime(scope -> layoutExamples(), layouts, layoutsSurface);
        Runnable paintLayouts = () -> render(layouts, layoutsSurface, layoutsRuntime, Double.NaN, Double.NaN);
        paintLayouts.run();
        Window.current().addEventListener("resize", event -> paintLayouts.run());
    }

    private static UiRuntime createRuntime(Element root, HTMLCanvasElement canvas, CanvasSurface surface) {
        UiHost host = new UiHost() {
            @Override public TextMeasurer textMeasurer() { return surface; }
            @Override public UiTheme theme() { return THEME; }
        };
        return new UiRuntime(root, host, canvas.getClientWidth(), canvas.getClientHeight());
    }

    private static void renderFrame(HTMLCanvasElement canvas, CanvasSurface surface, UiRuntime runtime,
                                    BrowserInput input) {
        render(canvas, surface, runtime, input.mouseX(), input.mouseY());
        Window.requestAnimationFrame(time -> renderFrame(canvas, surface, runtime, input));
    }

    private static void render(HTMLCanvasElement canvas, CanvasSurface surface, UiRuntime runtime,
                               double mouseX, double mouseY) {
        int width = canvas.getClientWidth();
        int height = canvas.getClientHeight();
        if (width <= 0 || height <= 0) return;
        surface.prepareFrame(width, height);
        runtime.resize(width, height);
        runtime.render(surface, mouseX, mouseY);
    }

    private static Element scene() {
        return scope -> {
            State<Integer> count = scope.state(0);
            State<String> submitted = scope.state("");
            UiNode[] tiles = new UiNode[12];
            for (int i = 0; i < tiles.length; i++) {
                int index = i;
                tiles[i] = Ui.column().bindStyle(count, (value, style) ->
                    style.backgroundColor(index < value ? ACCENT : TILE));
            }
            return Ui.column(
                Ui.row(
                    Ui.button("Increment").onClick(() -> count.set((count.get() + 1) % (tiles.length + 1)))
                        .style(style -> style.height(34)),
                    Ui.text(count, value -> value + " / " + tiles.length)
                ).style(style -> style.gap(12).alignItems(Align.CENTER)),
                Ui.grid(tiles).style(style -> style.columns(6).rowTracks(Track.fr(1), Track.fr(1)).gap(6).grow(1)),
                Ui.textField().placeholder("Type here and press Enter").maxLength(80).onSubmit(submitted::set)
                    .style(style -> style.height(34)),
                Ui.text(submitted, value -> value.isEmpty() ? "Submitted text will appear here" : value)
                    .style(style -> style.textColor(MUTED))
            ).style(style -> style.fill().padding(20).gap(14).backgroundColor(PAPER));
        };
    }

    private static UiNode layoutExamples() {
        UiNode[] flexTiles = new UiNode[8];
        for (int i = 0; i < flexTiles.length; i++) {
            int color = i == flexTiles.length - 1 ? HIGHLIGHT : TILE;
            flexTiles[i] = tile("Item " + (i + 1), color).style(style -> style.width(86));
        }
        UiNode flex = Ui.row(flexTiles).style(style -> style.flexWrap(FlexWrap.WRAP).gap(8));

        UiNode grid = Ui.grid(
            tile("Two columns", HIGHLIGHT).style(style -> style.gridColumnSpan(2)),
            tile("1 col.", TILE),
            tile("Full row", TILE).style(style -> style.gridColumnSpan(3))
        ).style(style -> style.columns(3).gap(8));

        UiNode block = Ui.column(
            tile("Full width", TILE),
            tile("70% width", HIGHLIGHT).style(style -> style.widthPercent(70).marginTop(8))
        ).style(style -> style.display(Display.BLOCK));

        return Ui.column(
            layoutExample("Flexbox · wrapping row", flex),
            layoutExample("Grid · items span columns", grid),
            layoutExample("Block · items flow vertically", block)
        ).style(style -> style.fill().padding(20).gap(20).backgroundColor(PAPER));
    }

    private static UiNode tile(String text, int color) {
        return Ui.column(Ui.text(text))
            .style(style -> style.height(32).padding(7, 10).backgroundColor(color));
    }

    private static UiNode layoutExample(String label, UiNode example) {
        return Ui.column(
            Ui.text(label).style(style -> style.textColor(MUTED)),
            example
        ).style(style -> style.gap(8));
    }
}
