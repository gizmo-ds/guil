package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class ColorFieldTest {
    private static final int ORIGINAL = 0x8032dfcf;
    private final List<Integer> previews = new ArrayList<>();
    private final List<Integer> commits = new ArrayList<>();
    private final AtomicReference<State<Integer>> state = new AtomicReference<>();
    private final ColorField field = Ui.colorField(ORIGINAL).onPreview(previews::add).onCommit(commits::add);

    private UiRuntime mount() {
        return new UiRuntime(scope -> {
            state.set(scope.state(ORIGINAL));
            return Ui.column(field.value(state.get())).style(s -> s.width(120));
        }, () -> text -> new Size(text.length() * 6, 10), 360, 320);
    }

    private UiNode openFocused(UiRuntime runtime) {
        assertTrue(runtime.focus(field.button(), true));
        assertTrue(runtime.keyDown(UiKey.ENTER));
        assertTrue(field.isOpen());
        assertEquals("true", field.attribute("aria-expanded"));
        assertFalse(runtime.focused().visibleBounds().isEmpty());
        return runtime.focused();
    }

    private UiNode open(UiRuntime runtime) {
        UiNode panel = assertInstanceOf(ColorArea.class, openFocused(runtime));
        while (panel.parent() != null) panel = panel.parent();
        return panel;
    }

    private static void click(UiRuntime runtime, UiNode node) {
        runtime.layout();
        UiRect b = node.visibleBounds();
        assertFalse(b.isEmpty());
        double x = b.left() + b.width() * .5, y = b.top() + b.height() * .5;
        assertTrue(runtime.mouseDown(x, y, 0));
        assertTrue(runtime.mouseUp(x, y, 0));
    }

    @Test
    void presetOnlyPopupTabsBetweenPresetsAndActionsAndPreservesAlpha() {
        field.showArea(false).showHue(false).alpha(false).showPreview(false)
            .showHex(false).presets(0xff112233, 0xff445566);
        try (UiRuntime runtime = mount()) {
            UiNode first = openFocused(runtime);
            assertEquals("preset", first.partName);
            assertSame(first.parent().children().get(0), first);
            assertTrue(runtime.keyDown(UiKey.TAB));
            assertSame(first.parent().children().get(1), runtime.focused());
            assertTrue(runtime.keyDown(UiKey.SPACE));
            assertEquals(List.of(0x80445566), previews);
            assertEquals(ORIGINAL, state.get().get());
            assertTrue(runtime.keyDown(UiKey.TAB));
            assertEquals("cancel", runtime.focused().partName);
            assertTrue(runtime.keyDown(UiKey.TAB));
            assertEquals("accept", runtime.focused().partName);
            assertTrue(runtime.keyDown(UiKey.TAB));
            assertSame(first, runtime.focused());
            assertTrue(runtime.keyDown(UiKey.TAB, KeyModifiers.SHIFT));
            assertTrue(runtime.keyDown(UiKey.ENTER));
            assertFalse(field.isOpen());
            assertEquals(List.of(0x80445566), commits);
            assertEquals(0x80445566, state.get().get());
        }
    }

    @Test
    void initialFocusSkipsHiddenEditorsAndPrefersPresetsOverRestore() {
        field.showArea(false);
        try (UiRuntime runtime = mount()) {
            assertEquals("hue", openFocused(runtime).partName);
            assertTrue(runtime.keyDown(UiKey.ESCAPE));
            field.showHue(false);
            assertEquals("alpha", openFocused(runtime).partName);
            assertTrue(runtime.keyDown(UiKey.ESCAPE));
            field.alpha(false).presets(0xff112233);
            assertEquals("hex", openFocused(runtime).partName);
            assertTrue(runtime.keyDown(UiKey.ESCAPE));
            field.showHex(false);
            assertEquals("preset", openFocused(runtime).partName);
            assertTrue(runtime.keyDown(UiKey.ESCAPE));
            field.presets();
            assertEquals("original", openFocused(runtime).partName);
            assertTrue(runtime.keyDown(UiKey.ESCAPE));
            field.showPreview(false);
            assertEquals("cancel", openFocused(runtime).partName);
        }
    }

    @Test
    void invalidHexStillBlocksAcceptAfterTabbingToActions() {
        field.showArea(false).showHue(false).alpha(false).showPreview(false);
        try (UiRuntime runtime = mount()) {
            assertEquals("hex", openFocused(runtime).partName);
            assertTrue(runtime.keyDown(UiKey.A, KeyModifiers.CONTROL));
            assertTrue(runtime.charTyped('#'));
            assertTrue(runtime.keyDown(UiKey.TAB));
            assertEquals("cancel", runtime.focused().partName);
            assertTrue(runtime.keyDown(UiKey.TAB));
            assertEquals("accept", runtime.focused().partName);
            assertTrue(runtime.keyDown(UiKey.ENTER));
            assertTrue(field.isOpen());
            assertEquals(ORIGINAL, state.get().get());
            assertTrue(commits.isEmpty());
        }
    }

    @Test
    void acceptingOnlyWritesTheFinalDraftOnce() {
        try (UiRuntime runtime = mount()) {
            UiNode panel = open(runtime);
            assertTrue(runtime.keyDown(UiKey.LEFT));
            assertTrue(runtime.keyDown(UiKey.DOWN));
            assertEquals(2, previews.size());
            int draft = previews.get(1);
            assertNotEquals(ORIGINAL, draft);
            assertEquals(ORIGINAL, state.get().get());
            assertEquals(ORIGINAL, field.value());
            assertTrue(commits.isEmpty());
            click(runtime, panel.children().get(1).children().get(1));
            assertFalse(field.isOpen());
            assertEquals(draft, field.value());
            assertEquals(draft, state.get().get());
            assertEquals(List.of(draft), commits);
            assertEquals(2, previews.size());
            assertSame(field.button(), runtime.focused());
            click(runtime, open(runtime).children().get(1).children().get(1));
            assertEquals(List.of(draft), commits);
        }
    }

    @Test
    void dismissalRestoresPreviewWithoutWritingState() {
        try (UiRuntime runtime = mount()) {
            for (int i = 0; i < 4; i++) {
                UiNode panel = open(runtime);
                click(runtime, runtime.focused());
                assertNotEquals(ORIGINAL, previews.get(previews.size() - 1));
                switch (i) {
                    case 0 -> assertTrue(runtime.keyDown(UiKey.ESCAPE));
                    case 1 -> click(runtime, panel.children().get(1).children().get(0));
                    case 2 -> { runtime.mouseDown(350, 300, 0); runtime.mouseUp(350, 300, 0); }
                    case 3 -> field.disabled(true);
                }
                assertFalse(field.isOpen());
                assertEquals("false", field.attribute("aria-expanded"));
                assertEquals(ORIGINAL, previews.get(previews.size() - 1));
                assertEquals(ORIGINAL, state.get().get());
                assertTrue(commits.isEmpty());
            }
        }
    }

    @Test
    void newerExternalValueSupersedesDraftAndHexUsesGcssOrder() {
        try (UiRuntime runtime = mount()) {
            var label = (TextNode) field.button().children().get(1);
            assertEquals("#32DFCF80", label.text());
            open(runtime);
            runtime.keyDown(UiKey.LEFT);
            state.get().set(0x12003456);
            assertFalse(field.isOpen());
            assertEquals(0x12003456, previews.get(previews.size() - 1));
            assertEquals("#00345612", label.text());
            field.alpha(false);
            assertEquals("#003456", label.text());
            assertTrue(commits.isEmpty());
        }
    }

    @Test
    void smallViewportKeepsActionsReachableAndPartStylesApply() {
        try (UiRuntime runtime = mount()) {
            runtime.root().styleSheet(GcssStyleSheet.parse("color-field::part(popup) { padding: 5px; }"));
            runtime.resize(180, 110);
            UiNode panel = open(runtime);
            assertEquals(panel.bounds(), panel.visibleBounds());
            assertEquals(5, panel.children().get(0).bounds().left() - panel.bounds().left());
            assertTrue(((ScrollView) panel.children().get(0)).maxScrollY() > 0);
            click(runtime, panel.children().get(1).children().get(0));
            assertFalse(field.isOpen());
        }
    }
}
