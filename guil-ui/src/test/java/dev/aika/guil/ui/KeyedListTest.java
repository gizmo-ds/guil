package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class KeyedListTest {
    private record Item(int id, String label) { }

    @Test
    void keyedItemsKeepTheirNodesAcrossReorderingAndUpdate() {
        AtomicReference<State<List<Item>>> state = new AtomicReference<>();
        UiRuntime runtime = new UiRuntime(scope -> {
            State<List<Item>> items = scope.useState(List.of(new Item(1, "one"), new Item(2, "two")));
            state.set(items);
            return Ui.list(items, Item::id, item -> Ui.button(item.label()),
                (item, node) -> ((Button) node).label(item.label()));
        }, () -> text -> new Size(8, 10), 120, 40);

        List<UiNode> before = List.copyOf(runtime.root().children);
        Button focusedItem = (Button) before.get(0);
        assertTrue(runtime.mouseDown(2, 2, 0));
        assertSame(focusedItem, runtime.focused());
        state.get().set(List.of(new Item(2, "second"), new Item(1, "first")));

        assertSame(before.get(1), runtime.root().children.get(0));
        assertSame(focusedItem, runtime.root().children.get(1));
        assertSame(focusedItem, runtime.focused());
        runtime.close();
    }
}
