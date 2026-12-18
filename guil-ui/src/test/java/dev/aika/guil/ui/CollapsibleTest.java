package dev.aika.guil.ui;

import dev.aika.guil.Node;
import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CollapsibleTest {
    @Test
    void clearingFocusColorRestoresThemeOnHeader() {
        Collapsible section = Ui.collapsible("Title", Ui.text("Body"));
        UiNode header = section.children().get(0);
        section.style(s -> s.focusOutlineColor(0));
        assertEquals(0, header.style().focusOutlineColor());
        section.style(s -> s.focusOutlineColor(null));
        assertNull(header.style().focusOutlineColor());
    }

    private static UiHost host() {
        return () -> text -> new Size(text.length() * 6f, 10f);
    }

    private static UiNode fixed(float width, float height) {
        return new UiNode(Node.leaf().size(width, height), List.of(), false);
    }

    private static void click(UiRuntime runtime, UiRect bounds) {
        double x = bounds.left() + Math.max(1, bounds.width() / 2.0);
        double y = bounds.top() + Math.max(1, bounds.height() / 2.0);
        assertTrue(runtime.mouseDown(x, y, 0));
        assertTrue(runtime.mouseUp(x, y, 0));
    }

    private static TextNode indicator(Collapsible collapsible) {
        return (TextNode) collapsible.children().get(0).children().get(0).children().get(0);
    }

    @Test
    void defaultsToCollapsedAndExcludesContentFromLayout() {
        UiNode content = fixed(40, 30);
        AtomicReference<Collapsible> ref = new AtomicReference<>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            Collapsible collapsible = Ui.collapsible("Details", content);
            ref.set(collapsible);
            return collapsible;
        }, host(), 300, 200)) {
            Collapsible collapsible = ref.get();
            assertFalse(collapsible.expanded());
            assertTrue(content.bounds().isEmpty());
            assertEquals("▸", indicator(collapsible).text());

            UiNode header = collapsible.children().get(0);
            assertTrue(indicator(collapsible).visibleBounds().isEmpty());
            assertEquals(header.children().get(1).bounds().height(), header.bounds().height());
            assertEquals(header.bounds().height(), collapsible.bounds().height());
            collapsible.expanded(true);
            runtime.layout();
            assertEquals(header.bounds().bottom(), content.bounds().top());
            assertEquals(content.bounds().bottom(), collapsible.bounds().bottom());
        }
    }

    @Test
    void disclosurePartsFollowOpenStateAndKeepTheHeaderActionWhenAListenerIsAdded() {
        UiNode content = fixed(10, 10);
        Collapsible section = Ui.collapsible("Details", content);
        Button header = (Button) section.children().get(0);
        List<Boolean> clicks = new ArrayList<>();
        header.onClick(() -> clicks.add(section.expanded()));
        section.styleSheet(CssStyleSheet.parse("""
            collapsible::part(header) { padding: 3px; }
            collapsible::part(indicator) { color: #123456; }
            collapsible[open]::part(indicator) { color: #abcdef; }
            collapsible::part(content) { padding: 5px; }
            """));
        try (UiRuntime runtime = new UiRuntime(scope -> section, host(), 200, 90)) {
            assertEquals(16, header.bounds().height());
            assertEquals(0xff123456, indicator(section).style().textColor());
            assertFalse(indicator(section).visibleBounds().isEmpty());
            click(runtime, header.bounds());
            runtime.layout();
            assertEquals(List.of(true), clicks);
            assertEquals(0xffabcdef, indicator(section).style().textColor());
            assertEquals(header.bounds().bottom() + 5, content.bounds().top());
            section.styleSheet(null);
            runtime.layout();
            assertTrue(indicator(section).visibleBounds().isEmpty());
            assertEquals(header.bounds().bottom(), content.bounds().top());
        }
    }

    @Test
    void headerButtonAndKeyboardToggleExpanded() {
        UiNode content = fixed(40, 30);
        AtomicReference<Collapsible> ref = new AtomicReference<>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            Collapsible collapsible = new Collapsible("Details", content);
            ref.set(collapsible);
            return collapsible;
        }, host(), 300, 200)) {
            Collapsible collapsible = ref.get();
            UiNode header = collapsible.children().get(0);
            int headerHeight = header.bounds().height();

            click(runtime, header.bounds());
            assertTrue(collapsible.expanded());
            assertSame(header, runtime.focused());
            assertEquals("▾", indicator(collapsible).text());
            runtime.hitTest(0, 0);
            assertFalse(content.bounds().isEmpty());
            assertTrue(collapsible.bounds().height() > headerHeight);

            click(runtime, header.bounds());
            assertFalse(collapsible.expanded());
            assertEquals("▸", indicator(collapsible).text());
            runtime.hitTest(0, 0);
            assertTrue(content.bounds().isEmpty());

            runtime.keyDown(UiKey.TAB, 0);
            assertSame(header, runtime.focused());

            assertTrue(runtime.keyDown(UiKey.ENTER, 0));
            assertTrue(collapsible.expanded());
            assertTrue(runtime.keyDown(UiKey.SPACE, 0));
            assertFalse(collapsible.expanded());
        }
    }

    @Test
    void bindingAndOnChangeReportOnlyUserChanges() {
        List<Boolean> changes = new ArrayList<>();
        AtomicReference<Collapsible> ref = new AtomicReference<>();
        AtomicReference<State<Boolean>> stateRef = new AtomicReference<>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            State<Boolean> expanded = scope.state(false);
            stateRef.set(expanded);
            Collapsible collapsible = new Collapsible("More", fixed(20, 20))
                .expanded(expanded)
                .onChange(changes::add);
            ref.set(collapsible);
            return collapsible;
        }, host(), 300, 200)) {
            Collapsible collapsible = ref.get();
            UiNode header = collapsible.children().get(0);

            click(runtime, header.bounds());
            assertTrue(collapsible.expanded());
            assertEquals(Boolean.TRUE, stateRef.get().get());
            assertEquals(List.of(true), changes);

            stateRef.get().set(false);
            runtime.hitTest(0, 0);
            assertFalse(collapsible.expanded());
            assertEquals("▸", indicator(collapsible).text());
            assertEquals(List.of(true), changes);

            stateRef.get().set(true);
            runtime.hitTest(0, 0);
            assertTrue(collapsible.expanded());
            assertEquals("▾", indicator(collapsible).text());
            assertEquals(List.of(true), changes);
        }
    }

    @Test
    void collapsedContentRetainsStateAndIsExcludedFromFocus() {
        AtomicReference<Collapsible> ref = new AtomicReference<>();
        AtomicReference<Checkbox> boxRef = new AtomicReference<>();
        AtomicReference<State<Boolean>> checkedRef = new AtomicReference<>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            State<Boolean> checked = scope.state(false);
            checkedRef.set(checked);
            Checkbox box = new Checkbox("Keep").checked(checked);
            boxRef.set(box);
            Collapsible collapsible = new Collapsible("More", box).expanded(true);
            ref.set(collapsible);
            return collapsible;
        }, host(), 300, 200)) {
            Collapsible collapsible = ref.get();
            Checkbox box = boxRef.get();
            UiNode header = collapsible.children().get(0);
            runtime.hitTest(0, 0);
            click(runtime, box.bounds());
            assertTrue(box.checked());

            collapsible.expanded(false);
            runtime.hitTest(0, 0);
            assertTrue(box.bounds().isEmpty());

            runtime.keyDown(UiKey.TAB, 0);
            assertSame(header, runtime.focused());
            runtime.keyDown(UiKey.TAB, 0);
            assertSame(header, runtime.focused());

            collapsible.expanded(true);
            runtime.hitTest(0, 0);
            assertTrue(box.checked());
            runtime.keyDown(UiKey.TAB, 0);
            assertSame(box, runtime.focused());
        }
    }

    @Test
    void rejectsNullParts() {
        assertThrows(NullPointerException.class, () -> new Collapsible((TextContent) null, fixed(1, 1)));
        assertThrows(NullPointerException.class, () -> new Collapsible("x", null));
    }
}
