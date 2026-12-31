package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class GcssCascadeTest {
    private static final UiHost HOST = () -> text -> new Size(text.length() * 6, 10);

    @Test
    void explicitZeroAndDefaultsCompeteIndependentlyWithImportantShorthand() {
        Button button = Ui.button("Save").id("save").style(s -> s.paddingLeft(0).height(31))
            .defaultStyle(s -> s.height(11).padding(4)).style("padding-top: 2px !important; width: 43px");
        UiNode root = Ui.column(button).styleSheet(GcssStyleSheet.parse("""
            :root { --edges: 8px 9px; }
            #save { padding: var(--edges); height: 20px !important; width: 20px; }
            button { padding-top: 5px !important; padding-right: 6px !important; }
            """));
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 120, 100)) {
            var layout = button.style().layoutStyle();
            assertEquals(0, layout.paddingLeft().pixels());
            assertEquals(2, layout.paddingTop().pixels());
            assertEquals(6, layout.paddingRight().pixels());
            assertEquals(8, layout.paddingBottom().pixels());
            assertEquals(20, layout.height().pixels());
            assertEquals(43, layout.width().pixels());
            root.styleSheet(null);
            assertEquals(31, button.style().layoutStyle().height().pixels());
            assertEquals(4, button.style().layoutStyle().paddingRight().pixels());
            button.style("");
            assertEquals(4, button.style().layoutStyle().paddingTop().pixels());
        }
    }

    @Test
    void variablesResolveInTheirDefiningScopeAndCyclesInvalidateOnlyTheirMembers() {
        UiNode child = Ui.row().style("--x: #0000ff; --bad: 3px");
        UiNode root = Ui.column(child).styleSheet(GcssStyleSheet.parse("""
            column { --x: #123456; --y: var(--x); --a: var(--b); --b: var(--a); color: #abcdef; }
            row { --outside: var(--a, var(--y)); background-color: var(--outside);
                  color: #ff0000; color: var(--bad, #000000); border-color: var(--x); }
            """));
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 100, 100)) {
            assertEquals(0xff123456, child.style().backgroundColor());
            assertEquals(0xff0000ff, child.style().borderColor());
            assertEquals(0xffabcdef, child.style().textColor());
            root.style("--x: #112233");
            assertEquals(0xff112233, child.style().backgroundColor());
            child.style("--a: #123123; --bad: #987654");
            assertEquals(0xff123123, child.style().backgroundColor());
            assertEquals(0xff987654, child.style().textColor());
        }
    }

    @Test
    void inheritanceAndScopeAreRecomputedOnReparentAndReactiveClassChanges() {
        AtomicReference<State<Boolean>> selected = new AtomicReference<>();
        UiNode child = Ui.row().style("width: inherit; background-color: var(--ink, #000000)");
        UiNode left = Ui.column(child).styleSheet(GcssStyleSheet.parse("""
            :root { --ink: #010203; width: 40px; }
            :root.selected { --ink: #abcdef; width: 60px; }
            """));
        UiNode right = Ui.column().style(s -> s.width(20));
        try (UiRuntime runtime = new UiRuntime(scope -> {
            selected.set(scope.state(false));
            return Ui.row(left.bindClass("selected", selected.get()), right);
        }, HOST, 100, 100)) {
            assertEquals(40, child.style().layoutStyle().width().pixels());
            selected.get().set(true);
            assertEquals(60, child.style().layoutStyle().width().pixels());
            assertEquals(0xffabcdef, child.style().backgroundColor());
            left.remove(child);
            right.add(child);
            assertEquals(0xff000000, child.style().backgroundColor());
            assertEquals(20, child.style().layoutStyle().width().pixels());
            right.style(s -> s.width(30));
            assertEquals(30, child.style().layoutStyle().width().pixels());
        }
    }

    @Test
    void stablePointerAndColorChangesDoNotRemeasureOrRedecode() {
        AtomicInteger decodes = new AtomicInteger();
        AtomicInteger measures = new AtomicInteger();
        UiHost host = () -> text -> {
            measures.incrementAndGet();
            return new Size(text.length() * 6, 10);
        };
        var tint = GcssProperty.builder("tint", value -> {
            decodes.incrementAndGet();
            return GcssParser.parseColor(value);
        }).initial(0).inherited(true).build();
        Button button = Ui.button("Save");
        UiNode root = Ui.column(button).styleSheet(new GcssParser().register(tint).parse("""
            column { --ink: #010203; tint: var(--ink); }
            button:hover { background-color: #223344; }
            """));
        try (UiRuntime runtime = new UiRuntime(scope -> root, host, 100, 100)) {
            int before = measures.get();
            runtime.mouseMove(5, 5);
            assertEquals(0xff223344, button.style().backgroundColor());
            assertEquals(0xff010203, button.style().property("tint", Integer.class));
            int count = decodes.get();
            for (int i = 0; i < 100; i++) runtime.mouseMove(5 + i % 3, 5);
            runtime.layout();
            assertEquals(count, decodes.get());
            assertEquals(before, measures.get());
            root.style("--ink: #112233");
            assertEquals(0xff112233, button.style().property("tint", Integer.class));
        }
    }
}
