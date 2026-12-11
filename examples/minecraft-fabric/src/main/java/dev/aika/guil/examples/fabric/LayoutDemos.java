package dev.aika.guil.examples.fabric;

import static dev.aika.guil.examples.fabric.DemoPage.ACCENT;
import static dev.aika.guil.examples.fabric.DemoPage.SURFACE;
import static dev.aika.guil.examples.fabric.DemoPage.TILE;
import static dev.aika.guil.examples.fabric.DemoPage.page;
import static dev.aika.guil.examples.fabric.DemoPage.section;
import static dev.aika.guil.examples.fabric.DemoPage.tile;

import dev.aika.guil.Align;
import dev.aika.guil.Display;
import dev.aika.guil.FlexDirection;
import dev.aika.guil.FlexWrap;
import dev.aika.guil.Justify;
import dev.aika.guil.Length;
import dev.aika.guil.Track;
import dev.aika.guil.ui.State;
import dev.aika.guil.ui.Ui;
import dev.aika.guil.ui.UiNode;
import dev.aika.guil.ui.UiScope;

import java.util.List;
import java.util.Locale;

/** Pages that exercise the layout engine: flexbox, grid, block flow, sizing, positioning and overflow. */
final class LayoutDemos {
    private LayoutDemos() {
    }

    static UiNode flexbox(UiScope scope) {
        var direction = scope.state(FlexDirection.ROW);
        var justify = scope.state(Justify.FLEX_START);
        var align = scope.state(Align.STRETCH);
        var wrap = scope.state(FlexWrap.NO_WRAP);
        var grow = scope.state(false);

        UiNode[] items = new UiNode[6];
        for (int i = 0; i < items.length; i++) {
            int index = i;
            items[i] = tile(String.valueOf(i + 1), i == 1 ? ACCENT : TILE)
                .style(style -> style.minWidth(24 + index * 6).minHeight(16 + index % 3 * 8));
        }
        items[1].bindStyle(grow, (value, style) -> style.flexGrow(value ? 1 : 0));

        UiNode preview = Ui.row(items).style(style -> style.fillWidth().height(110).padding(4).gap(4)
                .backgroundColor(SURFACE).clip())
            .bindStyle(direction, (value, style) -> style.flexDirection(value))
            .bindStyle(justify, (value, style) -> style.justifyContent(value))
            .bindStyle(align, (value, style) -> style.alignItems(value))
            .bindStyle(wrap, (value, style) -> style.flexWrap(value));

        return page("Flexbox", "Change the container properties and watch the six items move. Item 2 can take the free space.",
            Ui.row(
                choice("direction", List.of(FlexDirection.values()), direction),
                choice("justify", List.of(Justify.FLEX_START, Justify.CENTER, Justify.FLEX_END,
                    Justify.SPACE_BETWEEN, Justify.SPACE_AROUND, Justify.SPACE_EVENLY), justify),
                choice("align", List.of(Align.STRETCH, Align.FLEX_START, Align.CENTER, Align.FLEX_END), align),
                choice("wrap", List.of(FlexWrap.NO_WRAP, FlexWrap.WRAP, FlexWrap.WRAP_REVERSE), wrap),
                Ui.checkbox("Grow item 2", grow)
            ).style(style -> style.fillWidth().flexWrap(FlexWrap.WRAP).gap(4).alignItems(Align.CENTER)),
            preview);
    }

    static UiNode grid(UiScope scope) {
        return page("Grid", "Tracks can be fixed, fractional or sized by content. Items span columns and rows.",
            section("columns: 60px 1fr 2fr",
                Ui.grid(tile("60px", TILE), tile("1fr", TILE), tile("2fr", ACCENT))
                    .style(style -> style.fillWidth().gap(4)
                        .columnTracks(Track.px(60), Track.fr(1), Track.fr(2)))),
            section("columns: auto minmax(40px, 1fr) auto",
                Ui.grid(tile("auto", TILE), tile("minmax", ACCENT), tile("auto width", TILE))
                    .style(style -> style.fillWidth().gap(4)
                        .columnTracks(Track.auto(), Track.minmax(Track.px(40), Track.fr(1)), Track.auto()))),
            section("Spans in a three-column grid",
                Ui.grid(
                    tile("2 rows", ACCENT).style(style -> style.gridRowSpan(2)),
                    tile("2 columns", TILE).style(style -> style.gridColumnSpan(2)),
                    tile("B", TILE),
                    tile("C", TILE),
                    tile("Full row", TILE).style(style -> style.gridColumnSpan(3))
                ).style(style -> style.fillWidth().columns(3).gap(4))),
            section("Cell alignment",
                Ui.grid(
                    tile("start", TILE).style(style -> style.justifySelf(Align.START)),
                    tile("center", ACCENT).style(style -> style.justifySelf(Align.CENTER)),
                    tile("end", TILE).style(style -> style.justifySelf(Align.END))
                ).style(style -> style.fillWidth().columns(3).gap(4).padding(4).backgroundColor(SURFACE))));
    }

    static UiNode sizing(UiScope scope) {
        var width = scope.state(70.0);
        return page("Sizing", "Percentages follow the container. Min and max limits clamp them, and block flow stacks boxes.",
            section("Container width",
                Ui.slider(30, 100, width).step(5).style(style -> style.width(140))),
            section("Block flow with percentage widths",
                Ui.column(
                    tile("100%", TILE),
                    tile("70%", ACCENT).style(style -> style.widthPercent(70).marginTop(4)),
                    tile("45%, margin-left: auto", TILE).style(style -> style.widthPercent(45).marginTop(4)
                        .marginLeft(Length.AUTO))
                ).style(style -> style.display(Display.BLOCK).padding(4).backgroundColor(SURFACE))
                    .bindStyle(width, (value, style) -> style.widthPercent(value.floatValue()))),
            section("min-width: 80px; max-width: 160px; width: 50%",
                Ui.column(tile("Clamped", ACCENT).style(style -> style.widthPercent(50).minWidth(80).maxWidth(160)))
                    .style(style -> style.padding(4).backgroundColor(SURFACE))
                    .bindStyle(width, (value, style) -> style.widthPercent(value.floatValue()))),
            section("aspect-ratio: 16 / 9; width: 96px",
                Ui.column(Ui.text("16:9")).style(style -> style.width(96).aspectRatio(16f / 9f)
                    .alignItems(Align.CENTER).justifyContent(Justify.CENTER).backgroundColor(TILE))));
    }

    static UiNode positioning(UiScope scope) {
        UiNode badge = tile("top: 4px; right: 4px", ACCENT).style(style -> style.absolute().top(4).right(4));
        UiNode corner = tile("bottom-left", TILE).style(style -> style.absolute().bottom(4).left(4));
        return page("Positioning", "Absolute boxes use insets from the nearest relative ancestor. A stack layers children in one cell.",
            section("Absolute insets",
                Ui.column(Ui.text("position: relative"), badge, corner)
                    .style(style -> style.relative().fillWidth().height(70).padding(6).backgroundColor(SURFACE))),
            section("Stack with aligned layers",
                Ui.stack(
                    Ui.column().style(style -> style.fill().backgroundColor(TILE)),
                    tile("centered", ACCENT).style(style -> style.alignSelf(Align.CENTER).justifySelf(Align.CENTER)),
                    Ui.text("end").style(style -> style.alignSelf(Align.END).justifySelf(Align.END).margin(4))
                ).style(style -> style.size(180, 64))));
    }

    static UiNode overflow(UiScope scope) {
        UiNode[] rows = new UiNode[12];
        for (int i = 0; i < rows.length; i++) rows[i] = tile("Row " + (i + 1), i % 4 == 0 ? ACCENT : TILE);
        UiNode[] columns = new UiNode[10];
        for (int i = 0; i < columns.length; i++) {
            columns[i] = tile("Column " + (i + 1), i % 3 == 0 ? ACCENT : TILE).style(style -> style.width(64));
        }
        return page("Overflow", "Scroll views keep their size and move their content. Use the wheel, or drag a scrollbar.",
            section("Vertical scroll, 72px tall",
                Ui.scroll(rows).style(style -> style.fillWidth().height(72).gap(3).padding(3).backgroundColor(SURFACE))),
            section("Horizontal scroll",
                Ui.scrollHorizontal(Ui.row(columns).style(style -> style.gap(3)))
                    .style(style -> style.fillWidth().padding(3).backgroundColor(SURFACE))),
            section("clip: content outside the box is hidden",
                Ui.column(tile("This tile is wider than its clipped parent", TILE).style(style -> style.width(260)))
                    .style(style -> style.width(140).padding(3).backgroundColor(SURFACE).clip())));
    }

    private static <T extends Enum<T>> UiNode choice(String property, List<T> options, State<T> state) {
        return Ui.cycleButton(options, value -> property + ": " + value.name().toLowerCase(Locale.ROOT).replace('_', '-'))
            .selectedIndex(options.indexOf(state.get()))
            .onChange(state::set)
            .style(style -> style.minWidth(120));
    }
}
