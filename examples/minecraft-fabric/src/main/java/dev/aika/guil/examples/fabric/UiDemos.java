package dev.aika.guil.examples.fabric;

import static dev.aika.guil.examples.fabric.DemoPage.ACCENT;
import static dev.aika.guil.examples.fabric.DemoPage.MUTED;
import static dev.aika.guil.examples.fabric.DemoPage.SURFACE;
import static dev.aika.guil.examples.fabric.DemoPage.TILE;
import static dev.aika.guil.examples.fabric.DemoPage.page;
import static dev.aika.guil.examples.fabric.DemoPage.section;
import static dev.aika.guil.examples.fabric.DemoPage.tile;

import dev.aika.guil.Align;
import dev.aika.guil.FlexWrap;
import dev.aika.guil.ui.Element;
import dev.aika.guil.ui.PaintContext;
import dev.aika.guil.ui.Tabs;
import dev.aika.guil.ui.Ui;
import dev.aika.guil.ui.UiNode;
import dev.aika.guil.ui.UiScope;

import java.util.ArrayList;
import java.util.List;

/** Pages that exercise the UI layer: reactive state, controls and containers. */
final class UiDemos {
    private UiDemos() {
    }

    static UiNode state(UiScope scope) {
        var count = scope.state(0);
        var step = scope.state(1);
        var summary = scope.derived(count, step, (value, by) -> value + (value % 2 == 0 ? " is even" : " is odd")
            + ", next " + (value + by));

        var items = scope.state(List.of("Stone", "Torch"));
        var nextItem = scope.state(1);

        var page = scope.state("A");
        return page("State", "Text, lists and pages bind to states and update when they change.",
            section("State and derived state",
                Ui.row(
                    Ui.button("-").onClick(() -> count.set(count.get() - step.get())),
                    Ui.text(count, value -> "Count: " + value).style(style -> style.minWidth(60)),
                    Ui.button("+").onClick(() -> count.set(count.get() + step.get())),
                    Ui.cycleButton(List.of(1, 5, 10), by -> "Step " + by).onChange(step::set)
                ).style(style -> style.gap(6).alignItems(Align.CENTER)),
                Ui.text(summary, value -> value).style(style -> style.textColor(MUTED))),
            section("Reactive list",
                Ui.row(
                    Ui.button("Add").onClick(() -> {
                        var next = new ArrayList<>(items.get());
                        next.add("Item " + nextItem.get());
                        nextItem.set(nextItem.get() + 1);
                        items.set(List.copyOf(next));
                    }),
                    Ui.button("Remove last").onClick(() -> {
                        var current = items.get();
                        if (!current.isEmpty()) items.set(current.subList(0, current.size() - 1));
                    }).disabled(scope.derived(items, List::isEmpty))
                ).style(style -> style.gap(6)),
                Ui.list(items, item -> tile(item, TILE)).style(style -> style.gap(2).width(140))),
            section("Pages with their own scope (switching resets the local counter)",
                Ui.cycleButton(List.of("A", "B"), name -> "Page " + name).onChange(page::set),
                Ui.switchOn(page, UiDemos::scopedPage).style(style -> style.padding(4).backgroundColor(SURFACE))));
    }

    private static Element scopedPage(String name) {
        return scope -> {
            var clicks = scope.state(0);
            return Ui.row(
                Ui.text("Page " + name),
                Ui.button("Click").onClick(() -> clicks.set(clicks.get() + 1)),
                Ui.text(clicks, value -> value + " local clicks")
            ).style(style -> style.gap(6).alignItems(Align.CENTER));
        };
    }

    static UiNode controls(UiScope scope) {
        var volume = scope.state(40.0);
        var enabled = scope.state(true);
        var name = scope.state("");
        var notes = scope.state("First line\nSecond line");
        var difficulty = Ui.dropdown("Peaceful", "Easy", "Normal", "Hard").selectedIndex(2);
        return page("Controls", "Form controls hold their own state or bind to yours. Tab moves the focus.",
            section("Toggle and choose",
                Ui.row(
                    Ui.checkbox("Enabled", enabled),
                    Ui.cycleButton("Day", "Night", "Storm").disabled(scope.derived(enabled, value -> !value)),
                    difficulty
                ).style(style -> style.flexWrap(FlexWrap.WRAP).gap(6).alignItems(Align.CENTER))),
            section("Numbers",
                Ui.row(
                    Ui.slider(0, 100, volume).step(1).style(style -> style.width(120)),
                    Ui.numberField(0, 100, volume).step(5),
                    Ui.text(volume, value -> Math.round(value) + "%")
                ).style(style -> style.gap(6).alignItems(Align.CENTER)),
                Ui.progressBar(0, 100, volume).style(style -> style.width(186).height(6))),
            section("Text",
                Ui.textField(name).placeholder("Your name").style(style -> style.width(186)),
                Ui.text(name, value -> value.isBlank() ? "Hello!" : "Hello, " + value + "!"),
                Ui.textArea(notes).style(style -> style.width(186).height(48))));
    }

    static UiNode bidirectionalText(UiScope scope) {
        return page("Bidirectional text", "Click between A and B, then press Backspace. Use Shift + arrows to select.",
            section("Hebrew and Latin", Ui.textField().text("אבג ABC 123").style(s -> s.width(186))),
            section("Mixed lines", Ui.textArea().text("AאבB\nسلام ABC 123\nאבג ABC 123").style(s -> s.width(186))));
    }

    static UiNode containers(UiScope scope) {
        return page("Containers", "Tabs switch panes and collapsible panels fold away. Arrow keys move between focused tabs.",
            section("Tabs",
                Ui.tabs(
                    new Tabs.Tab("Overview", pane("Hidden tabs keep their content. Type below, switch tabs and come back.")),
                    new Tabs.Tab("Input", Ui.column(Ui.textField().placeholder("Kept while hidden")
                        .style(style -> style.width(140))).style(style -> style.padding(6))),
                    new Tabs.Tab("Grid", Ui.grid(tile("A", TILE), tile("B", ACCENT), tile("C", TILE))
                        .style(style -> style.columns(3).gap(4).padding(6)), UiDemos::gridIcon)
                ).style(style -> style.fillWidth())),
            section("Collapsible",
                Ui.collapsible("Rules", pane("Collapsed content leaves the layout but keeps its state.")).expanded(true)
                    .style(style -> style.fillWidth()),
                Ui.collapsible("Advanced", pane("Click the header, or focus it and press Enter."))
                    .style(style -> style.fillWidth())));
    }

    private static void gridIcon(PaintContext context) {
        var box = context.bounds();
        int cell = (box.width() - 2) / 2;
        if (cell <= 0) return;
        for (int i = 0; i < 4; i++) {
            int x = box.left() + (i % 2) * (cell + 2);
            int y = box.top() + (i / 2) * (cell + 2);
            context.canvas().fillRect(x, y, x + cell, y + cell, context.textColor());
        }
    }

    private static UiNode pane(String text) {
        return Ui.column(Ui.multilineText(text).style(style -> style.fillWidth()))
            .style(style -> style.fillWidth().padding(6).backgroundColor(SURFACE));
    }
}
