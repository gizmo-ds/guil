package dev.aika.guil.ui;

import java.util.Objects;
import java.util.function.BiConsumer;

final class VirtualRow<T> {
    private T value;
    final UiNode wrapper;

    VirtualRow(T value, UiNode child) {
        this.value = value;
        wrapper = UiNode.container(false, Objects.requireNonNull(child, "item builder returned null"));
    }

    Throwable update(T next, BiConsumer<T, UiNode> updater, Throwable failure) {
        if (Objects.equals(value, next)) return failure;
        try {
            updater.accept(next, wrapper.children.get(0));
            value = next;
        } catch (RuntimeException | Error ex) {
            if (failure == null) return ex;
            if (failure != ex) failure.addSuppressed(ex);
        }
        return failure;
    }
}
