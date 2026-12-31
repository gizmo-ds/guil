package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class ControlStatesTest {
    private static final UiHost HOST = () -> text -> new Size(text.length() * 6, 10);
    private static final int VALIDITY = GcssData.VALID | GcssData.INVALID;

    @Test
    void editorConstraintsCombineAndReadOnlyKeepsSelection() {
        AtomicReference<State<Boolean>> lock = new AtomicReference<>();
        AtomicReference<State<Boolean>> allowed = new AtomicReference<>();
        TextArea editor = Ui.textArea();
        assertEquals(0, editor.gcssStates() & VALIDITY);
        try (UiRuntime runtime = new UiRuntime(scope -> {
            lock.set(scope.state(false));
            allowed.set(scope.state(true));
            return editor.readOnly(lock.get()).valid(allowed.get()).validator(s -> !s.isEmpty());
        }, HOST, 240, 80)) {
            assertTrue(runtime.focus(editor));
            assertEquals(GcssData.INVALID, editor.gcssStates() & VALIDITY);
            runtime.charTyped('a');
            assertEquals(GcssData.VALID, editor.gcssStates() & VALIDITY);
            allowed.get().set(false);
            assertFalse(editor.valid());
            lock.get().set(true);
            assertEquals(0, editor.gcssStates() & VALIDITY);
            assertNotEquals(0, editor.gcssStates() & GcssData.READ_ONLY);
            runtime.keyDown(UiKey.A, KeyModifiers.CONTROL);
            assertNotEquals(editor.anchor.index(), editor.cursor());
            runtime.keyDown(UiKey.X, KeyModifiers.CONTROL);
            runtime.keyDown(UiKey.DELETE, 0);
            runtime.keyDown(UiKey.ENTER, 0);
            runtime.charTyped('b');
            assertEquals("a", editor.text());
            editor.text("updated");
            lock.get().set(false);
            assertEquals(GcssData.INVALID, editor.gcssStates() & VALIDITY);
            editor.disabled(true);
            assertEquals(0, editor.gcssStates() & (VALIDITY | GcssData.READ_WRITE));
        }
    }

    @Test
    void invalidNumberSurvivesReadOnlyWithoutSteppingOrCommitting() {
        NumberField number = Ui.numberField(0, 10).value(5);
        try (UiRuntime runtime = new UiRuntime(scope -> number, HOST, 240, 40)) {
            assertTrue(runtime.focus(number.textField()));
            runtime.keyDown(UiKey.A, KeyModifiers.CONTROL);
            runtime.charTyped('x');
            assertFalse(number.textField().valid());
            assertEquals(GcssData.INVALID, number.gcssStates() & VALIDITY);
            number.readOnly(true).disabled(false);
            assertTrue(number.incrementButton().disabled());
            assertTrue(number.decrementButton().disabled());
            assertFalse(number.onMouseScroll(1, 1, 0, 1));
            runtime.keyDown(UiKey.ENTER, 0);
            assertEquals("x", number.text());
            assertEquals(5.0, number.value());
            assertEquals(0, number.textField().gcssStates() & VALIDITY);
            number.readOnly(false);
            assertEquals(GcssData.INVALID, number.textField().gcssStates() & VALIDITY);
            runtime.keyDown(UiKey.ENTER, 0);
            assertEquals(GcssData.VALID, number.gcssStates() & VALIDITY);
            assertTrue(number.textField().valid());
        }
    }

    @Test
    void activationClearsMixedFlagAndTogglesTheIndependentCheckedValue() {
        Checkbox box = Ui.checkbox("All");
        AtomicReference<State<Boolean>> mixed = new AtomicReference<>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            mixed.set(scope.state(true));
            return box.indeterminate(mixed.get()).checked(true);
        }, HOST, 200, 40)) {
            assertTrue(box.indeterminate());
            assertTrue(runtime.focus(box));
            runtime.keyDown(UiKey.SPACE, 0);
            assertFalse(mixed.get().get());
            assertFalse(box.checked());
            assertEquals(0, box.gcssStates() & GcssData.INDETERMINATE);
        }
    }

    @Test
    void selectionAndExpansionKeepStableAttributes() {
        Tabs tabs = Ui.tabs(new Tabs.Tab("First", Ui.textField()), new Tabs.Tab("Second", Ui.textArea()));
        assertEquals("tab", tabs.children().get(0).children().get(1).attribute("role"));
        Collapsible section = Ui.collapsible("Section", tabs);
        assertEquals("false", section.attribute("aria-expanded"));
        assertEquals("true", section.expanded(true).attribute("aria-expanded"));
        Dropdown<String> dropdown = Ui.dropdown("One", "Two");
        try (UiRuntime runtime = new UiRuntime(scope -> dropdown, HOST, 240, 160)) {
            assertEquals("false", dropdown.attribute("aria-expanded"));
            assertTrue(runtime.focus(dropdown.button()));
            runtime.keyDown(UiKey.ENTER, 0);
            assertEquals("true", dropdown.attribute("aria-expanded"));
            assertEquals("option", runtime.focused().children().get(1).attribute("role"));
            dropdown.visible(false);
            assertEquals("false", dropdown.attribute("aria-expanded"));
        }
    }
}
