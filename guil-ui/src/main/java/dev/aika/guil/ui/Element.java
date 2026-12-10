package dev.aika.guil.ui;

/** A UI description mounted as a runtime root or scoped subtree. */
@FunctionalInterface
public interface Element {
    UiNode mount(UiScope scope);
}
