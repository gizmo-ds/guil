package dev.aika.guil.ui;

/** A mounted, statically composed UI description. */
@FunctionalInterface
public interface Element {
    UiNode mount(UiScope scope);
}
