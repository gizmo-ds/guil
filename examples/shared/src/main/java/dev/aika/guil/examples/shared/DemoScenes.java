package dev.aika.guil.examples.shared;

import dev.aika.guil.Align;
import dev.aika.guil.Display;
import dev.aika.guil.FlexWrap;
import dev.aika.guil.Justify;
import dev.aika.guil.ui.Ui;
import dev.aika.guil.ui.UiNode;
import dev.aika.guil.ui.UiScope;

public final class DemoScenes {
    private static final int TEXT = 0xFFFFFFFF;
    private static final int TILE = 0xFF315A68;
    private static final int ACCENT = 0xFF8C6239;

    private DemoScenes() { }

    public static UiNode counter(UiScope scope) {
        var count = scope.state(0);
        return Ui.column(
            Ui.text(count, value -> "Count: " + value),
            Ui.button("Increment").onClick(() -> count.set(count.get() + 1))
        ).style(style -> style.fill().alignItems(Align.CENTER).justifyContent(Justify.CENTER).gap(8));
    }

    public static UiNode flexbox() {
        UiNode[] items = new UiNode[8];
        for (int i = 0; i < items.length; i++) {
            items[i] = tile("Item " + (i + 1), i == items.length - 1 ? ACCENT : TILE)
                .style(style -> style.width(64));
        }
        return page("Flexbox · wrapping row", Ui.row(items)
            .style(style -> style.flexWrap(FlexWrap.WRAP).gap(6)));
    }

    public static UiNode grid() {
        return page("Grid · column spans", Ui.grid(
            tile("Spans 2 columns", ACCENT).style(style -> style.gridColumnSpan(2)),
            tile("1 column", TILE),
            tile("Full row", TILE).style(style -> style.gridColumnSpan(3)),
            tile("A", TILE),
            tile("B", TILE),
            tile("C", TILE)
        ).style(style -> style.columns(3).gap(6)));
    }

    public static UiNode block() {
        return page("Block · vertical flow", Ui.column(
            tile("Full width", TILE),
            tile("70% width", ACCENT).style(style -> style.widthPercent(70).marginTop(6)),
            tile("45% width", TILE).style(style -> style.widthPercent(45).marginTop(6))
        ).style(style -> style.display(Display.BLOCK)));
    }

    private static UiNode page(String title, UiNode content) {
        return Ui.column(
            Ui.text(title).style(style -> style.textColor(TEXT)),
            content
        ).style(style -> style.fill().padding(12).gap(10));
    }

    private static UiNode tile(String text, int color) {
        return Ui.column(Ui.text(text).style(style -> style.textColor(TEXT)))
            .style(style -> style.height(30).padding(7, 8).backgroundColor(color));
    }
}
