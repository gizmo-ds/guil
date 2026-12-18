package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class CssInteractionTest {
    private static final UiHost HOST = () -> text -> new Size(text.length() * 6, 10);

    @Test
    void deepestHoverFollowsStationaryPointerThroughLayersAndGeometryChanges() {
        UiNode child = Ui.row().style(s -> s.size(20, 20));
        UiNode parent = Ui.column(child).style(s -> s.size(60, 40));
        UiNode layer = Ui.row().style(s -> s.size(20, 20));
        UiNode tooltip = Ui.row().style(s -> s.size(20, 20));
        try (UiRuntime runtime = new UiRuntime(scope -> parent, HOST, 80, 60);
             UiOverlay overlay = runtime.showOverlay(layer, 40, 0)) {
            runtime.mouseMove(5, 5);
            runtime.styleSheet(CssStyleSheet.parse("""
                * { border-color: #123456; }
                :hover { background-color: #abcdef; }
                """));
            assertEquals(0xffabcdef, child.style().backgroundColor());
            assertEquals(0xffabcdef, parent.style().backgroundColor());
            assertEquals(0xff123456, layer.style().borderColor());
            assertNull(layer.style().backgroundColor());

            overlay.moveTo(0, 0);
            runtime.showTooltip(tooltip, 0, 0);
            runtime.layout();
            assertNull(child.style().backgroundColor());
            assertNull(parent.style().backgroundColor());
            assertEquals(0xffabcdef, layer.style().backgroundColor());
            assertEquals(0xff123456, tooltip.style().borderColor());
            assertNull(tooltip.style().backgroundColor());

            layer.inputEnabled(false);
            runtime.layout();
            assertNull(layer.style().backgroundColor());
            assertEquals(0xffabcdef, child.style().backgroundColor());
            runtime.styleSheet(null);
            assertNull(child.style().backgroundColor());
            assertNull(layer.style().borderColor());
            assertNull(tooltip.style().borderColor());
        }
    }

    @Test
    void focusVisibilitySurvivesModalAndDetachedBranchLosesItsState() {
        Button button = Ui.button("first");
        UiNode branch = Ui.column(button);
        UiNode root = Ui.column(branch);
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 100, 60)) {
            runtime.styleSheet(CssStyleSheet.parse("""
                :focus-within { border-color: #112233; }
                :focus { background-color: #223344; }
                :focus-visible { background-color: #334455; }
                """));
            assertTrue(runtime.focus(button));
            assertEquals(0xff223344, button.style().backgroundColor());
            assertTrue(runtime.keyDown(UiKey.TAB));
            assertEquals(0xff334455, button.style().backgroundColor());
            assertEquals(0xff112233, root.style().borderColor());
            Button dialog = Ui.button("dialog");
            try (UiOverlay modal = runtime.showModal(dialog, 0, 0)) {
                assertNull(root.style().borderColor());
                assertTrue(runtime.focus(dialog));
                assertEquals(0xff223344, dialog.style().backgroundColor());
            }
            assertEquals(0xff334455, button.style().backgroundColor());
            assertEquals(0xff112233, branch.style().borderColor());
            root.remove(branch);
            assertNull(root.style().borderColor());
            root.add(branch);
            assertNull(branch.style().borderColor());
            assertNull(button.style().backgroundColor());
        }
    }

    @Test
    void captureTracksPressedBoundsAndClearsOnDisableOrDetach() {
        Button button = Ui.button("press").style(s -> s.size(50, 20));
        UiNode root = Ui.column(button);
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 100, 60)) {
            runtime.styleSheet(CssStyleSheet.parse("""
                :active { background-color: #123456; }
                :hover { border-color: #654321; }
                """));
            assertTrue(runtime.mouseDown(5, 5, 0));
            assertEquals(0xff123456, button.style().backgroundColor());
            runtime.mouseDrag(90, 50, 0, 85, 45);
            assertNull(button.style().backgroundColor());
            runtime.mouseMove(5, 5);
            assertEquals(0xff123456, button.style().backgroundColor());
            button.disabled(true);
            assertNull(button.style().backgroundColor());
            button.disabled(false);
            assertTrue(runtime.mouseDown(5, 5, 0));
            assertEquals(0xff654321, root.style().borderColor());
            root.remove(button);
            assertNull(root.style().borderColor());
            root.add(button);
            assertNull(button.style().backgroundColor());
            assertTrue(runtime.mouseDown(5, 5, 0));
            assertTrue(runtime.mouseUp(5, 5, 0));
            assertNull(button.style().backgroundColor());
        }
    }

    @Test
    void checkedReflectsInitialValueBindingAndActivationBeforeChangeCallback() {
        Checkbox initial = Ui.checkbox("box").checked(true);
        AtomicReference<State<Boolean>> value = new AtomicReference<>();
        Checkbox bound = Ui.checkbox("bound");
        try (UiRuntime runtime = new UiRuntime(scope -> {
            value.set(scope.state(false));
            return Ui.column(initial, bound.checked(value.get())).styleSheet(CssStyleSheet.parse(
                ":checked { background-color: #123456; }"));
        }, HOST, 100, 80)) {
            assertEquals(0xff123456, initial.style().backgroundColor());
            initial.checked(false);
            assertNull(initial.style().backgroundColor());
            value.get().set(true);
            assertEquals(0xff123456, bound.style().backgroundColor());
            bound.onChange(checked -> assertNull(bound.style().backgroundColor()));
            assertTrue(runtime.focus(bound));
            assertTrue(runtime.keyDown(UiKey.SPACE));
            assertFalse(value.get().get());
            assertNull(bound.style().backgroundColor());
        }
    }

    @Test
    void hoverThatShrinksItsOwnHitAreaSettlesUntilPointerMoves() {
        UiNode child = Ui.row().addClass("item");
        UiNode root = Ui.column(child).styleSheet(CssStyleSheet.parse("""
            .item { width: 40px; height: 20px; }
            .item:hover { width: 10px; }
            """));
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 80, 60)) {
            runtime.mouseMove(25, 5);
            assertEquals(40, child.bounds().width());
            runtime.mouseMove(25, 5);
            assertEquals(40, child.bounds().width());
            runtime.mouseMove(5, 5);
            assertEquals(10, child.bounds().width());
        }
    }
}
