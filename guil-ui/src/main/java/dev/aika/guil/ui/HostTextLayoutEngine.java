package dev.aika.guil.ui;

/** Prepares host-native geometry. A layout may be reused across paint-only style changes. */
@FunctionalInterface
public interface HostTextLayoutEngine {
    HostTextLayout layout(ResolvedText text, TextLayoutRequest request);
}
