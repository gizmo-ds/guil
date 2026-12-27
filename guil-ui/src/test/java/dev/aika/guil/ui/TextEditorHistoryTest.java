package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static dev.aika.guil.ui.KeyModifiers.*;
import static org.junit.jupiter.api.Assertions.*;

class TextEditorHistoryTest {
    private static final UiHost HOST = () -> text -> new Size(text.codePointCount(0, text.length()) * 6, 10);

    @Test
    void undoRestoresReversedSelectionAndRedoReplaysOnlyAcceptedText() {
        for (TextEditor<?> editor : List.<TextEditor<?>>of(Ui.textField(), Ui.textArea())) {
            editor.text("a😀").maxLength(2);
            try (UiRuntime runtime = new UiRuntime(scope -> editor, HOST, 120, 40)) {
                assertTrue(runtime.focus(editor));
                runtime.keyDown(UiKey.END);
                runtime.keyDown(UiKey.LEFT, SHIFT);
                TextCaret before = editor.caret(), anchor = editor.anchor;
                assertEquals(1, before.index());
                assertEquals(3, anchor.index());
                runtime.clipboardText("xy");
                assertTrue(runtime.keyDown(UiKey.V, CONTROL));
                assertEquals("ax", editor.text());
                TextCaret after = editor.caret();
                assertEquals(new TextCaret(2, TextAffinity.UPSTREAM), after);
                runtime.keyDown(UiKey.HOME);
                assertTrue(runtime.keyDown(UiKey.Z, CONTROL));
                assertEquals("a😀", editor.text());
                assertEquals(before, editor.caret());
                assertEquals(anchor, editor.anchor);
                assertFalse(runtime.keyUp(UiKey.Z, CONTROL));
                assertEquals("a😀", editor.text());
                runtime.clipboardText("changed");
                assertTrue(runtime.keyDown(UiKey.Z, META | SHIFT));
                assertEquals("ax", editor.text());
                assertEquals(after, editor.caret());
                assertEquals(after, editor.anchor);
                assertTrue(runtime.keyDown(UiKey.Z, META));
                assertTrue(runtime.keyDown(UiKey.Y, CONTROL));
                assertEquals("ax", editor.text());
            }
        }
    }

    @Test
    void multilineEditsRestoreLineBreaksAndCaretVisibilityWithoutReplayingClipboardWrites() {
        TextArea area = Ui.textArea().style(s -> s.size(120, 20));
        try (UiRuntime runtime = new UiRuntime(scope -> area, HOST, 120, 20)) {
            assertTrue(runtime.focus(area));
            runtime.clipboardText("a\r\nb\rc");
            runtime.keyDown(UiKey.V, META);
            runtime.keyDown(UiKey.ENTER);
            assertEquals(4, area.lineCount());
            assertTrue(area.scrollY() > 0);
            runtime.keyDown(UiKey.A, META);
            runtime.keyDown(UiKey.X, META);
            assertEquals("a\nb\nc\n", runtime.clipboardText());
            runtime.clipboardText("keep");
            assertTrue(runtime.keyDown(UiKey.Z, META));
            assertEquals("a\nb\nc\n", area.text());
            assertEquals(4, area.lineCount());
            assertTrue(area.scrollY() > 0);
            assertEquals(0, area.anchor.index());
            assertEquals(6, area.cursor());
            runtime.keyDown(UiKey.Z, CONTROL);
            assertEquals(3, area.lineCount());
            assertEquals("a\nb\nc", area.text());
            runtime.keyDown(UiKey.Z, CONTROL);
            assertEquals("", area.text());
            assertEquals(1, area.lineCount());
            assertEquals(0, area.scrollY());
            runtime.keyDown(UiKey.Z, CONTROL | SHIFT);
            runtime.keyDown(UiKey.Y, META);
            assertEquals(new TextCaret(6), area.caret());
            runtime.keyDown(UiKey.Y, CONTROL);
            assertEquals("", area.text());
            assertEquals("keep", runtime.clipboardText());
        }
    }

    @Test
    void stateEchoPreservesHistoryAndExternalChangesStartANewHistory() {
        var state = new AtomicReference<State<String>>();
        var changes = new ArrayList<String>();
        TextField field = Ui.textField().onChange(changes::add).validator(s -> !s.isEmpty());
        try (UiRuntime runtime = new UiRuntime(scope -> {
            state.set(scope.state(""));
            return field.text(state.get());
        }, HOST, 120, 40)) {
            assertTrue(runtime.focus(field));
            runtime.charTyped(0x1f600);
            assertEquals("😀", state.get().get());
            assertTrue(field.valid());
            runtime.keyDown(UiKey.Z, CONTROL);
            assertEquals("", state.get().get());
            assertFalse(field.valid());
            assertTrue(runtime.keyDown(UiKey.Z, CONTROL));
            runtime.keyDown(UiKey.Y, CONTROL);
            assertTrue(field.valid());
            assertEquals("😀", state.get().get());
            runtime.keyDown(UiKey.BACKSPACE);
            runtime.keyDown(UiKey.Z, CONTROL);
            assertEquals(List.of("😀", "", "😀", "", "😀"), changes);
            state.get().set("external");
            runtime.keyDown(UiKey.Z, CONTROL);
            runtime.keyDown(UiKey.Y, CONTROL);
            assertEquals("external", field.text());
            assertEquals(5, changes.size());
        }
    }

    @Test
    void equalReplacementSyncsOnlyADivergentModelWithoutBranchingHistory() {
        for (TextEditor<?> editor : List.<TextEditor<?>>of(Ui.textField(), Ui.textArea())) {
            var state = new AtomicReference<State<String>>();
            var changes = new ArrayList<String>();
            var submissions = new ArrayList<String>();
            try (UiRuntime runtime = new UiRuntime(scope -> {
                state.set(scope.state("ab"));
                return editor.text(state.get()).maxLength(1).onChange(changes::add).onSubmit(submissions::add);
            }, HOST, 120, 40)) {
                assertTrue(runtime.focus(editor));
                runtime.keyDown(UiKey.A, CONTROL);
                runtime.charTyped('a');
                runtime.keyDown(UiKey.ENTER, CONTROL);
                assertEquals(List.of("a"), submissions);
                assertEquals("a", state.get().get());
                runtime.keyDown(UiKey.Z, CONTROL);
                assertEquals(List.of("a"), changes);

                runtime.keyDown(UiKey.A, CONTROL);
                runtime.charTyped('b');
                runtime.keyDown(UiKey.Z, CONTROL);
                state.get().set("ab");
                for (int i = 0; i < 2; i++) {
                    runtime.keyDown(UiKey.A, CONTROL);
                    runtime.charTyped('a');
                }
                runtime.keyDown(UiKey.Y, CONTROL);
                assertEquals("b", state.get().get());
                assertEquals(List.of("a", "b", "a", "a", "b"), changes);
            }
        }
    }

    @Test
    void onlyRealEditsBranchHistoryAndLowerLimitsCannotBeUndone() {
        TextField field = Ui.textField().text("ab");
        try (UiRuntime runtime = new UiRuntime(scope -> field, HOST, 120, 40)) {
            assertTrue(runtime.focus(field));
            runtime.keyDown(UiKey.DELETE);
            assertEquals("b", field.text());
            assertFalse(runtime.keyDown(UiKey.Z));
            assertFalse(runtime.keyDown(UiKey.Z, CONTROL | ALT));
            field.readOnly(true);
            assertFalse(runtime.keyDown(UiKey.Z, META));
            assertEquals("b", field.text());
            field.readOnly(false);
            runtime.keyDown(UiKey.Z, CONTROL);
            assertEquals("ab", field.text());
            runtime.keyDown(UiKey.A, CONTROL);
            runtime.clipboardText("ab");
            runtime.keyDown(UiKey.V, CONTROL);
            runtime.keyDown(UiKey.Y, CONTROL);
            assertEquals("b", field.text());
            runtime.keyDown(UiKey.Z, CONTROL);
            runtime.charTyped('x');
            runtime.keyDown(UiKey.Y, CONTROL);
            assertEquals("xab", field.text());
            runtime.keyDown(UiKey.BACKSPACE);
            field.maxLength(2);
            runtime.keyDown(UiKey.Z, CONTROL);
            assertEquals("ab", field.text());
        }
    }

    @Test
    void altGrLeavesSelectionAndClipboardForCharacterInput() {
        for (TextEditor<?> editor : List.<TextEditor<?>>of(Ui.textField(), Ui.textArea())) {
            editor.text("abc");
            try (UiRuntime runtime = new UiRuntime(scope -> editor, HOST, 120, 40)) {
                assertTrue(runtime.focus(editor));
                runtime.keyDown(UiKey.END);
                runtime.keyDown(UiKey.LEFT, SHIFT);
                runtime.clipboardText("keep");
                for (UiKey key : List.of(UiKey.A, UiKey.C, UiKey.X, UiKey.V, UiKey.Y, UiKey.Z)) {
                    assertFalse(runtime.keyDown(key, CONTROL | ALT));
                }
                assertEquals("keep", runtime.clipboardText());
                assertEquals("abc", editor.text());
                assertTrue(runtime.charTyped('ą'));
                assertEquals("abą", editor.text());
                assertTrue(runtime.keyDown(UiKey.Z, CONTROL));
                assertEquals("abc", editor.text());
            }
        }
    }

    @Test
    void tighteningLimitKeepsReachableHistoryAndStopsBeforeOversizedRedo() {
        TextField field = Ui.textField();
        try (UiRuntime runtime = new UiRuntime(scope -> field, HOST, 120, 40)) {
            assertTrue(runtime.focus(field));
            runtime.charTyped(0x1f600);
            runtime.charTyped('b');
            runtime.charTyped('c');
            runtime.keyDown(UiKey.Z, CONTROL);
            field.maxLength(2);
            runtime.keyDown(UiKey.Z, CONTROL);
            assertEquals("😀", field.text());
            runtime.keyDown(UiKey.Y, CONTROL);
            assertEquals("😀b", field.text());
            runtime.keyDown(UiKey.Y, CONTROL);
            assertEquals("😀b", field.text());
            runtime.keyDown(UiKey.Z, CONTROL);
            assertEquals("😀", field.text());
        }
    }

    @Test
    void bindingThatNormalizesAnEditCannotRestoreAStaleEcho() {
        for (boolean bindFirst : List.of(false, true)) {
            var changes = new ArrayList<String>();
            var field = Ui.textField().onChange(changes::add);
            try (UiRuntime runtime = new UiRuntime(scope -> {
                State<String> state = scope.state("");
                if (bindFirst) field.text(state);
                field.bind(state, value -> { if ("a".equals(value)) state.set("A"); });
                if (!bindFirst) field.text(state);
                return field;
            }, HOST, 120, 40)) {
                assertTrue(runtime.focus(field));
                runtime.charTyped('a');
                assertEquals("A", field.text());
                assertEquals(List.of("A"), changes);
                runtime.keyDown(UiKey.Z, CONTROL);
                assertEquals("A", field.text());
            }
        }
    }

    @Test
    void historyIsBoundedAndLocalToTheFocusedEditor() {
        TextField first = Ui.textField(), second = Ui.textField();
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.column(first, second), HOST, 120, 40)) {
            assertTrue(runtime.focus(first));
            for (int i = 0; i < 101; i++) runtime.charTyped('a');
            assertTrue(runtime.focus(second));
            runtime.charTyped('b');
            assertTrue(runtime.focus(first));
            for (int i = 0; i < 101; i++) runtime.keyDown(UiKey.Z, CONTROL);
            assertEquals("a", first.text());
            assertEquals("b", second.text());
        }
    }
}
