package dev.aika.guil.ui;

import dev.aika.guil.Node;
import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class GcssInteractionTest {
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
            runtime.styleSheet(GcssStyleSheet.parse("""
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
            runtime.styleSheet(GcssStyleSheet.parse("""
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
            runtime.styleSheet(GcssStyleSheet.parse("""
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
            return Ui.column(initial, bound.checked(value.get())).styleSheet(GcssStyleSheet.parse(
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
        UiNode root = Ui.column(child).styleSheet(GcssStyleSheet.parse("""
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

    @Test
    void unrelatedHoverDoesNotRefreshContainerChildrenOrAdjacentBranches() {
        StyleProbe leaf = probe("leaf");
        StyleProbe paragraph = probe("p");
        UiNode container = Ui.column(leaf).styleType("h1").style(s -> s.size(80, 10));
        UiNode root = Ui.column(container, paragraph).styleSheet(GcssStyleSheet.parse("""
            .card:hover .title { color: red; }
            h1 + p { color: blue; }
            """));
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 80, 60)) {
            int leafBefore = leaf.computations;
            int paragraphBefore = paragraph.computations;
            runtime.mouseMove(5, 5);
            assertTrue((container.gcssStates() & GcssData.HOVER) != 0);
            runtime.mouseMove(5, 55);
            assertEquals(leafBefore, leaf.computations);
            assertEquals(paragraphBefore, paragraph.computations);
            assertEquals(0xff0000ff, paragraph.style().textColor());
        }
    }

    @Test
    void hoverInsideRootSkipsSubtreesWhenScopeOrAttributesDoNotMatch() {
        StyleProbe[] leaves = new StyleProbe[64];
        for (int i = 0; i < leaves.length; i++) leaves[i] = probe("leaf");
        leaves[0].addClass("title");
        UiNode card = Ui.column(leaves).style(s -> s.size(80, 640));
        UiNode root = Ui.column(card).style(s -> s.size(80, 660)).styleSheet(GcssStyleSheet.parse("""
            :root:hover .title { color: blue; }
            [data-role=card]:hover .title { background-color: red; }
            [data-role=card]:not(:hover) .title { border-color: red; }
            :where(:root:hover, [data-role=card]:hover) .title { color: blue; }
            """));
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 80, 660)) {
            runtime.mouseMove(5, 650);
            assertEquals(0xff0000ff, leaves[0].style().textColor());
            int[] before = new int[leaves.length];
            for (int i = 0; i < leaves.length; i++) before[i] = leaves[i].computations;
            runtime.mouseMove(5, 5);
            assertTrue((leaves[0].gcssStates() & GcssData.HOVER) != 0);
            runtime.mouseMove(5, 650);
            assertEquals(0, card.gcssStates() & GcssData.HOVER);
            for (int i = 0; i < leaves.length; i++) assertEquals(before[i], leaves[i].computations);
        }
    }

    @Test
    void scopedStateTracksAttributeChangesOnAncestorsAndPartOwners() {
        StyleProbe title = probe("leaf", "title");
        UiNode card = Ui.column(title).registerParts("thumb").style(s -> s.size(80, 10))
            .styleSheet(GcssStyleSheet.parse("""
                .title:is(:root[data-role=card]:hover > .title) { color: red; }
                :root[data-role]:not(:hover)::part(thumb) { background-color: blue; }
                """));
        UiNode root = Ui.column(card).style(s -> s.size(80, 60))
            .styleSheet(GcssStyleSheet.parse(":root:hover .title { border-color: red; }"));
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 80, 60)) {
            runtime.mouseMove(5, 55);
            card.attribute("data-role", "other");
            assertEquals(0xff0000ff, card.partStyle("thumb").backgroundColor());
            int before = title.computations;
            runtime.mouseMove(5, 5);
            assertEquals(before, title.computations);
            assertNull(card.partStyle("thumb").backgroundColor());
            card.attribute("data-role", "CARD");
            assertNull(title.style().textColor());
            card.attribute("data-role", "card");
            assertEquals(0xffff0000, title.style().textColor());
            assertNull(card.partStyle("thumb").backgroundColor());
            runtime.mouseMove(5, 55);
            assertNull(title.style().textColor());
            assertEquals(0xff0000ff, card.partStyle("thumb").backgroundColor());
            runtime.mouseMove(5, 5);
            assertEquals(0xffff0000, title.style().textColor());
            assertNull(card.partStyle("thumb").backgroundColor());
            card.attribute("data-role", null);
            assertNull(title.style().textColor());
            runtime.mouseMove(5, 55);
            assertNull(card.partStyle("thumb").backgroundColor());
        }
    }

    @Test
    void adjacentStateRefreshesOnlyTheNextBranchAcrossNestedScopes() {
        UiNode source = Ui.row().addClass("source").style(s -> s.size(80, 10))
            .styleSheet(GcssStyleSheet.parse(":root:hover ~ .other { color: red; }"));
        StyleProbe label = probe("label");
        StyleProbe other = probe("other", "other");
        UiNode root = Ui.column(source, Ui.column(label), other).styleSheet(GcssStyleSheet.parse(
            ".source:not(:hover) + column label { color: blue; }"));
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 80, 60)) {
            int before = other.computations;
            assertEquals(0xff0000ff, label.style().textColor());
            runtime.mouseMove(5, 5);
            assertNull(label.style().textColor());
            runtime.mouseMove(5, 55);
            assertEquals(0xff0000ff, label.style().textColor());
            assertEquals(before, other.computations);
        }
    }

    @Test
    void hoverRefreshesMatchingDescendantsAndSiblingsOnly() {
        StyleProbe title = probe("title", "title");
        UiNode card = Ui.column(title).addClass("card").style(s -> s.size(80, 10));
        StyleProbe plus = probe("plus", "plus");
        StyleProbe tilde = probe("tilde", "tilde");
        StyleProbe h1 = probe("h1");
        StyleProbe p = probe("p");
        UiNode root = Ui.column(card, plus, tilde, h1, p).style(s -> s.size(80, 50))
            .styleSheet(GcssStyleSheet.parse("""
                .card:hover .title { background-color: #123456; }
                :is(.card:hover):not(.disabled) + :is(.plus):not(.excluded) { color: #234567; }
                :is(.card:hover):not(.disabled) ~ :is(.tilde):not(.excluded) { color: #345678; }
                h1 + p { border-color: #456789; }
                """));
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 80, 60)) {
            int h1Before = h1.computations;
            int pBefore = p.computations;

            runtime.mouseMove(5, 5);
            assertEquals(0xff123456, title.style().backgroundColor());
            assertEquals(0xff234567, plus.style().textColor());
            assertEquals(0xff345678, tilde.style().textColor());
            assertEquals(h1Before, h1.computations);
            assertEquals(pBefore, p.computations);

            runtime.mouseMove(5, 55);
            assertNull(title.style().backgroundColor());
            assertNull(plus.style().textColor());
            assertNull(tilde.style().textColor());
            assertEquals(h1Before, h1.computations);
            assertEquals(pBefore, p.computations);
        }
    }

    @Test
    void focusWithinRefreshesMatchingDescendantsOnly() {
        Button title = Ui.button("title");
        title.addClass("title").style(s -> s.size(80, 10));
        UiNode card = Ui.column(title).addClass("card").style(s -> s.size(80, 10));
        StyleProbe h1 = probe("h1");
        StyleProbe p = probe("p");
        UiNode root = Ui.column(card, h1, p).style(s -> s.size(80, 30))
            .styleSheet(GcssStyleSheet.parse("""
                .card:focus-within .title { background-color: #56789a; }
                h1 + p { border-color: #6789ab; }
                """));
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 80, 60)) {
            int h1Before = h1.computations;
            int pBefore = p.computations;

            assertTrue(runtime.focus(title));
            assertEquals(0xff56789a, title.style().backgroundColor());
            assertEquals(h1Before, h1.computations);
            assertEquals(pBefore, p.computations);

            runtime.focus(null);
            assertNull(title.style().backgroundColor());
            assertEquals(h1Before, h1.computations);
            assertEquals(pBefore, p.computations);
        }
    }

    @Test
    void hoverInLocalSheetKeepsOuterScopeDeclarations() {
        StyleProbe title = probe("title", "title");
        UiNode card = Ui.column(title).addClass("card").style(s -> s.size(80, 10));
        UiNode scoped = Ui.column(card).addClass("scope").style(s -> s.size(80, 10))
            .styleSheet(GcssStyleSheet.parse("""
                .card:hover .title { background-color: #789abc; }
                """));
        UiNode root = Ui.column(scoped).style(s -> s.size(80, 10))
            .styleSheet(GcssStyleSheet.parse(".scope .title { color: #89abcd; }"));
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 80, 60)) {
            assertEquals(0xff89abcd, title.style().textColor());
            runtime.mouseMove(5, 5);
            assertEquals(0xff789abc, title.style().backgroundColor());
            assertEquals(0xff89abcd, title.style().textColor());
            runtime.mouseMove(5, 55);
            assertNull(title.style().backgroundColor());
            assertEquals(0xff89abcd, title.style().textColor());
        }
    }

    private static StyleProbe probe(String type, String... classes) {
        StyleProbe probe = new StyleProbe();
        probe.styleType(type);
        probe.addClass(classes);
        probe.style(s -> s.size(80, 10));
        return probe;
    }

    private static final class StyleProbe extends UiNode {
        int computations;

        StyleProbe() { super(Node.column(), List.of()); }

        @Override void onComputedStyleChanged() { computations++; }
    }
}
