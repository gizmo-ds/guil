package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GcssPartsTest {
    private static final UiHost HOST = () -> text -> new Size(5 * text.length(), 10);

    @Test
    void hostAttributesAndStatesRestyleVirtualAndRealParts() {
        UiNode control = Ui.column().styleType("control").registerParts("thumb").attribute("data-variant", "danger");
        UiNode label = Ui.text("label").partOf(control, "label");
        control.add(label).styleSheet(new GcssParser().strict(true).parse("""
            control { --tone: #123456; }
            control:hover { --tone: #abcdef; }
            [data-variant=danger]::part(thumb) { width: 12px; background-color: var(--tone); }
            control::part(label) { color: var(--tone); }
            """));
        try (UiRuntime runtime = new UiRuntime(scope -> control, HOST, 100, 100)) {
            assertEquals(0xff123456, control.partStyle("thumb").backgroundColor());
            assertEquals(12, control.partStyle("thumb").layoutStyle().width().pixels());
            runtime.mouseMove(2, 2);
            assertEquals(0xffabcdef, control.partStyle("thumb").backgroundColor());
            assertEquals(0xffabcdef, label.style().textColor());
            control.attribute("data-variant", null);
            assertNull(control.partStyle("thumb").backgroundColor());
            control.styleSheet(null);
            assertNull(label.style().textColor());
        }
    }

    @Test
    void repeatedPartsTrackFocusAndVisibilityIndependently() {
        var control = Ui.row();
        var first = control.createPart("item");
        var second = control.createPart("item");

        first.focused(true, false);
        assertTrue(first.focused());
        assertFalse(first.focusVisible());

        first.focused(true, true);
        assertTrue(first.focused());
        assertTrue(first.focusVisible());
        assertFalse(second.focused());
        assertFalse(second.focusVisible());

        first.focused(false, true);
        assertFalse(first.focused());
        assertFalse(first.focusVisible());
    }

    @Test
    void changingOneVariablePreservesOtherDeclarationsAndSkipsUnrelatedConsumers() {
        var left = Ui.row().style("color: var(--a, red)");
        var right = Ui.row().style("color: var(--b)");
        var root = Ui.column(left, right).style("--b: blue; padding: 2px").styleSheet(GcssStyleSheet.parse(""));
        try (var runtime = new UiRuntime(scope -> root, HOST, 80, 60)) {
            var previous = right.style();
            root.variables(v -> v.set("--a", "#112233").set("--unused", "1"));
            assertSame(previous, right.style());
            assertEquals("1", right.computedStyle().variable("--unused"));
            assertEquals(0xff112233, left.style().textColor());
            assertEquals(0xff0000ff, right.style().textColor());
            assertThrows(IllegalArgumentException.class, () -> root.variables(v -> v.set("--a", "green").set("bad", "x")));
            assertEquals(0xff112233, left.style().textColor());
            root.variables(v -> v.set("--a", null));
            assertEquals(0xffff0000, left.style().textColor());
        }
    }

    @Test
    void unrelatedPartRuleDoesNotRefreshDescendantsOnHover() {
        var children = new UiNode[1000];
        java.util.Arrays.setAll(children, i -> Ui.row());
        var root = Ui.column(children).style(s -> s.size(80, 60)).styleSheet(GcssStyleSheet.parse(
            "column:hover { background: red } slider::part(thumb):hover { background: blue }"));
        try (var runtime = new UiRuntime(scope -> root, HOST, 80, 60)) {
            var snapshots = java.util.Arrays.stream(children).map(UiNode::computedStyle).toList();
            runtime.mouseMove(2, 2);
            assertEquals(0xffff0000, root.style().backgroundColor());
            for (int i = 0; i < children.length; i++) assertSame(snapshots.get(i), children[i].computedStyle());
        }
    }

    @Test
    void projectedPartTracksOwnerAttributesAndNestedStateInItsScope() {
        UiNode owner = Ui.row().addClass("owner").attribute("open", "");
        UiNode group = Ui.column(owner).styleSheet(GcssStyleSheet.parse("""
            :root > .owner:is([open]):not(:disabled)::part(menu) { background-color: blue; }
            """));
        UiNode menu = Ui.column().partOf(owner, "menu");
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.column(group), HOST, 100, 100);
             UiOverlay overlay = runtime.showOverlay(menu, 0, 0)) {
            assertEquals(0xff0000ff, menu.style().backgroundColor());
            owner.attribute("open", null);
            assertNull(menu.style().backgroundColor());
            owner.attribute("open", "");
            assertEquals(0xff0000ff, menu.style().backgroundColor());
            owner.inputEnabled(false);
            assertNull(menu.style().backgroundColor());
        }
    }

    @Test
    void overlayPartUsesOwnersScopedSheetAndVariablesAndUnlinksWhenClosed() {
        UiNode owner = Ui.row().styleSheet(GcssStyleSheet.parse("""
            :root { --surface: #445566; }
            :root::part(menu) { background-color: var(--surface); }
            .open::part(menu) { color: white; }
            """));
        UiNode menu = Ui.column().partOf(owner, "menu");
        try (UiRuntime runtime = new UiRuntime(scope -> owner, HOST, 100, 100)) {
            try (UiOverlay overlay = runtime.showOverlay(menu, 0, 0)) {
                assertEquals(0xff445566, menu.style().backgroundColor());
                owner.addClass("open");
                assertEquals(0xffffffff, menu.style().textColor());
                owner.style("--surface: #123456");
                assertEquals(0xff123456, menu.style().backgroundColor());
            }
            owner.removeClass("open");
            assertNull(menu.style().textColor());
            assertNull(menu.style().backgroundColor());
        }
    }
}
