package dev.aika.guil.examples.shared;

import dev.aika.guil.Align;
import dev.aika.guil.Display;
import dev.aika.guil.FlexWrap;
import dev.aika.guil.Justify;
import dev.aika.guil.ui.ReadOnlyState;
import dev.aika.guil.ui.Tree;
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

    public static UiNode tree(UiScope scope) {
        var lines = scope.state(true);
        var icons = scope.state(true);
        var checkboxes = scope.state(true);
        var leafIndent = scope.state(8.0);
        var folderColor = scope.state(0xFF5B9BD5);
        var preview = scope.state(folderColor.get());
        var tree = Ui.tree(
            category(preview, "Building blocks",
                category(preview, "Stone", stack("Cobblestone", 64), stack("Granite", 32), stack("Andesite", 16)),
                category(preview, "Wood", stack("Oak planks", 48), stack("Spruce logs", 12))),
            category(preview, "Supplies", stack("Torches", 24), stack("Bread", 8), stack("Arrows", 16))
        ).expanded(0, true).expanded(1, true).selectedIndex(2).showLines(lines)
            .bindClass("show-icons", icons).bindClass("show-checkboxes", checkboxes)
            .leafIndent(scope.derived(leafIndent, Double::intValue))
            .virtualize(24).overscan(3)
            .style(s -> s.fillWidth().grow(1).minHeight(0).paddingRight(6));
        return Ui.column(
            Ui.row(
                Ui.text("Tree · Inventory"),
                Ui.row(
                    Ui.text("Folder color"),
                    Ui.colorField(folderColor).alpha(true)
                        .presets(0xFF5B9BD5, 0xFFE9A23B, 0xFF38A780, 0xFFC475C9)
                        .onPreview(preview::set)
                ).style(s -> s.alignItems(Align.CENTER).gap(6))
            ).style(s -> s.alignItems(Align.CENTER).flexWrap(FlexWrap.WRAP).gap(8).flexShrink(0)),
            tree,
            Ui.row(
                Ui.text("Leaf indent"),
                Ui.slider(0, 24, leafIndent).step(1).style(s -> s.flexBasis(0).grow(1).minWidth(0)),
                Ui.text(leafIndent, value -> value.intValue() + " px").style(s -> s.minWidth(38))
            ).style(s -> s.alignItems(Align.CENTER).gap(8).flexShrink(0)),
            Ui.row(
                Ui.checkbox("Show lines", lines),
                Ui.checkbox("Icons", icons),
                Ui.checkbox("Checkboxes", checkboxes)
            ).style(s -> s.flexWrap(FlexWrap.WRAP).gap(4).flexShrink(0))
        ).addClass("tree-demo").style(s -> s.fill().gap(8).padding(12));
    }

    private static Tree.Item category(ReadOnlyState<Integer> color, String label, Tree.Item... children) {
        return new Tree.Item(label, children).prefix(Ui.custom(ctx -> {
            var b = ctx.bounds();
            ctx.canvas().fillRect(b.left(), b.top(), b.left() + 6, b.top() + 2, ctx.textColor());
            ctx.canvas().fillRect(b.left(), b.top() + 2, b.right(), b.bottom(), ctx.textColor());
        }).addClass("folder-icon").style(s -> s.size(12, 10))
            .bindStyle(color, (value, style) -> style.textColor(value)));
    }

    private static Tree.Item stack(String label, int quantity) {
        return new Tree.Item(label)
            .prefix(Ui.checkbox().addClass("stack-check"))
            .suffix(Ui.text("× " + quantity));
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
