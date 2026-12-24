package dev.aika.guil.ui;

import dev.aika.guil.Direction;
import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class SwitchTest {
    private static final UiHost HOST = () -> text -> new Size(text.length() * 6, 10);

    @Test
    void keyboardChangesOnlyUpdateTheCurrentBindingAndNotifyAfterWriteback() {
        AtomicReference<State<Boolean>> first = new AtomicReference<>();
        AtomicReference<State<Boolean>> second = new AtomicReference<>();
        List<Boolean> changes = new ArrayList<>();
        Switch toggle = Ui.toggleSwitch().onChange(value -> {
            assertEquals(value, second.get().get());
            changes.add(value);
        });
        try (UiRuntime runtime = new UiRuntime(scope -> {
            first.set(scope.state(false));
            second.set(scope.state(true));
            return toggle.checked(first.get());
        }, HOST, 100, 30)) {
            toggle.checked(second.get());
            assertTrue(toggle.checked());
            first.get().set(true);
            first.get().set(false);
            assertTrue(toggle.checked());
            second.get().set(false);
            assertFalse(toggle.checked());
            assertTrue(changes.isEmpty());

            assertTrue(runtime.focus(toggle));
            assertTrue(runtime.keyDown(UiKey.SPACE));
            assertTrue(toggle.checked());
            assertFalse(first.get().get());
            assertTrue(runtime.keyDown(UiKey.ENTER));
            assertFalse(toggle.checked());
            assertEquals(List.of(true, false), changes);
        }
    }

    @Test
    void labelClickTogglesOnceButCancelledAndDisabledPressesStaySilent() {
        List<UiHost.Feedback> feedback = new ArrayList<>();
        UiHost host = new UiHost() {
            @Override public TextMeasurer textMeasurer() { return HOST.textMeasurer(); }
            @Override public void onFeedback(Feedback event, UiNode node) { feedback.add(event); }
        };
        List<Boolean> changes = new ArrayList<>();
        Switch toggle = Ui.toggleSwitch("Alerts").onChange(changes::add);
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.column(toggle), host, 120, 60)) {
            UiRect label = toggle.children().get(1).bounds();
            int x = label.left() + 2;
            int y = label.top() + 2;
            assertTrue(runtime.mouseDown(x, y, 0));
            runtime.mouseUp(x, toggle.bounds().bottom() + 1, 0);
            assertTrue(runtime.mouseDown(x, y, 0));
            toggle.disabled(true);
            runtime.mouseUp(x, y, 0);
            runtime.mouseDown(x, y, 0);
            runtime.mouseUp(x, y, 0);
            assertFalse(toggle.checked());
            assertTrue(changes.isEmpty());
            assertTrue(feedback.isEmpty());

            toggle.disabled(false);
            assertTrue(runtime.mouseDown(x, y, 0));
            assertFalse(toggle.checked());
            assertTrue(runtime.mouseUp(x, y, 0));
            assertTrue(toggle.checked());
            assertEquals(List.of(true), changes);
            assertEquals(List.of(UiHost.Feedback.CHECKBOX_TOGGLE), feedback);
        }
    }

    @Test
    void autoWidthReservesTheWiderStateAndFollowsOnlyItsCurrentBinding() {
        var first = new AtomicReference<State<String>>();
        var second = new AtomicReference<State<String>>();
        Switch toggle = Ui.toggleSwitch().uncheckedLabel("Off");
        try (UiRuntime runtime = new UiRuntime(scope -> {
            first.set(scope.state("Connected"));
            second.set(scope.state("On"));
            return Ui.row(toggle.checkedLabel(first.get(), text -> text));
        }, HOST, 180, 32)) {
            UiRect track = toggle.trackBounds();
            assertTrue(track.right() - toggle.thumbBounds().right() >= HOST.textMeasurer().measure("Connected").width());
            toggle.checked(true);
            runtime.layout();
            assertEquals(track, toggle.trackBounds());

            toggle.checkedLabelContent(second.get(), RichText::plain);
            first.get().set("No longer bound");
            runtime.layout();
            assertTrue(toggle.trackBounds().width() < track.width());
            toggle.checked(false);
            second.get().set("Reconnecting");
            runtime.layout();
            assertTrue(toggle.trackBounds().width() > track.width());
        }
    }

    @Test
    void checkedPartStylesSurviveRemountAndThumbMirrorsWithInheritedDirection() {
        Switch toggle = Ui.toggleSwitch().checkedLabel("Connected").checked(true);
        UiNode root = Ui.column(toggle).styleSheet(CssStyleSheet.parse("""
            switch::part(track) { width: 44px; height: 20px; }
            switch:checked::part(thumb) { background-color: #123456; }
            """));
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 100, 40)) {
            UiRect track = toggle.trackBounds();
            assertEquals(44, track.width());
            assertEquals(20, track.height());
            assertEquals(track.right() - 2, toggle.thumbBounds().right());
            assertEquals(0xff123456, toggle.partStyle("thumb").backgroundColor());

            root.remove(toggle);
            root.style(s -> s.direction(Direction.RTL));
            root.add(toggle);
            runtime.layout();
            assertEquals(0xff123456, toggle.partStyle("thumb").backgroundColor());
            assertEquals(toggle.trackBounds().left() + 2, toggle.thumbBounds().left());
            toggle.checked(false);
            assertNull(toggle.partStyle("thumb").backgroundColor());
            assertEquals(toggle.trackBounds().right() - 2, toggle.thumbBounds().right());
        }
    }
}
