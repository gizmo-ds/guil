package dev.aika.guil.ui;

import dev.aika.guil.Node;
import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Covers the default subtree hooks on {@link PaintCanvas} and their use by {@link UiRuntime}. */
class SubtreePaintingTest {
    private static final UiHost HOST = () -> text -> new Size(text.length(), 10);
    private static final UiRect VIEWPORT = new UiRect(0, 0, 100, 100);

    @Test
    void defaultsAreTransparent() {
        PaintCanvas canvas = new MinimalCanvas();
        UiNode node = Ui.column();
        assertFalse(canvas.interceptsSubtree(node));
        int[] runs = {0};
        canvas.paintSubtree(node, () -> runs[0]++);
        assertEquals(1, runs[0]);
        IllegalStateException failure = assertThrows(IllegalStateException.class,
            () -> canvas.paintSubtree(node, () -> { throw new IllegalStateException("boom"); }));
        assertEquals("boom", failure.getMessage());
    }

    @Test
    void sceneRootIsNeverAskedWhileDirectAndTransparentChildrenAreStillAsked() {
        List<String> events = new ArrayList<>();
        Recorder canvas = new Recorder(events, true);
        Probe a = probe(events, "a", 20);
        Probe b = probe(events, "b", 20);
        Probe ghost = probe(events, "ghost", 20);
        ghost.visual(visual -> visual.opacity(0));
        UiNode root = root(a, b, ghost);
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 100, 100)) { runtime.render(canvas); }
        assertEquals(List.of(a, b, ghost), canvas.asked);
        assertEquals(List.of("self:a", "overlay:a", "self:b", "overlay:b"), events);
        assertEquals(0, canvas.openWrappers);
    }

    @Test
    void overlayRootIsNotAskedButItsInteriorIs() {
        List<String> events = new ArrayList<>();
        Recorder canvas = new Recorder(events, false);
        Probe inside = probe(events, "inside", 10);
        Probe sheet = probe(events, "sheet", 20, inside);
        UiNode root = root();
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 100, 100);
             UiOverlay overlay = runtime.showOverlay(sheet, 5, 5)) {
            assertSame(sheet, overlay.root());
            runtime.render(canvas);
        }
        assertEquals(List.of(inside), canvas.asked);
        assertEquals(List.of("self:sheet", "self:inside", "overlay:inside", "overlay:sheet"), events);
    }

    @Test
    void wrappersNestAroundSelfDescendantsAndForeground() {
        List<String> events = new ArrayList<>();
        Recorder canvas = new Recorder(events, false);
        Probe inner = probe(events, "inner", 10);
        Probe outer = probe(events, "outer", 20, inner);
        canvas.selected.add(outer);
        canvas.selected.add(inner);
        UiNode root = root(outer);
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 100, 100)) { runtime.render(canvas); }
        assertEquals(List.of(outer, inner), canvas.asked);
        assertEquals(List.of("enter:outer", "self:outer", "enter:inner", "self:inner",
            "overlay:inner", "exit:inner", "overlay:outer", "exit:outer"), events);
        assertEquals(0, canvas.openWrappers);
    }

    @Test
    void failingSubtreeUnwindsWrapperClipAndTransformThenRecovers() {
        List<String> events = new ArrayList<>();
        Recorder canvas = new Recorder(events, true);
        Probe target = probe(events, "target", 20);
        target.failOverlay = true;
        target.visual(visual -> visual.translateX(5));
        UiNode clipBox = Ui.column(target);
        clipBox.style(style -> style.size(40, 40).clip());
        clipBox.visual(visual -> visual.translateX(7));
        UiNode root = root(clipBox);
        canvas.selected.add(target);
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 100, 100)) {
            assertThrows(IllegalStateException.class, () -> runtime.render(canvas));
            assertEquals(expectedSequence(clipBox), events);
            assertEquals(0, canvas.openWrappers);
            assertTrue(canvas.clipStack.isEmpty());
            target.failOverlay = false;
            events.clear();
            runtime.render(canvas);
            assertEquals(expectedSequence(clipBox), events);
            assertEquals(0, canvas.openWrappers);
        }
    }

    private static List<String> expectedSequence(UiNode clipBox) {
        return List.of("clip+" + VIEWPORT, "tf+7.0", "clip+" + clipBox.childClip,
            "enter:target", "tf+5.0", "self:target", "overlay:target", "tf-", "exit:target",
            "clip-" + clipBox.childClip, "tf-", "clip-" + VIEWPORT);
    }

    private static Probe probe(List<String> events, String name, int size, UiNode... children) {
        Probe probe = new Probe(events, name, children);
        probe.style(style -> style.size(size, size));
        return probe;
    }

    private static UiNode root(UiNode... children) {
        UiNode root = Ui.column(children);
        root.style(style -> style.size(100, 100));
        return root;
    }

    /** Logs its own paint and foreground, optionally failing from the foreground. */
    private static final class Probe extends UiNode {
        final String name;
        private final List<String> events;
        boolean failOverlay;

        Probe(List<String> events, String name, UiNode... children) {
            super(Node.column(Arrays.stream(children).map(child -> child.layout).toArray(Node[]::new)),
                Arrays.asList(children), true);
            this.events = events;
            this.name = name;
        }

        @Override void paintSelf(PaintContext context) { events.add("self:" + name); }
        @Override void paintOverlay(PaintContext context) {
            events.add("overlay:" + name);
            if (failOverlay) throw new IllegalStateException("boom");
        }
    }

    /** Records wrappers, clips and transforms into the same event list the probes write to. */
    private static final class Recorder implements PaintCanvas {
        final List<String> events;
        final List<UiNode> asked = new ArrayList<>();
        final Set<UiNode> selected = Collections.newSetFromMap(new IdentityHashMap<>());
        final List<UiRect> clipStack = new ArrayList<>();
        private final boolean transforms;
        int openWrappers;

        Recorder(List<String> events, boolean transforms) {
            this.events = events;
            this.transforms = transforms;
        }

        @Override public boolean interceptsSubtree(UiNode node) { asked.add(node); return selected.contains(node); }
        @Override public void paintSubtree(UiNode node, Runnable paint) {
            openWrappers++;
            events.add("enter:" + nameOf(node));
            try { paint.run(); } finally { events.add("exit:" + nameOf(node)); openWrappers--; }
        }

        @Override public void pushClip(int left, int top, int right, int bottom) {
            UiRect clip = new UiRect(left, top, right, bottom);
            clipStack.add(clip);
            events.add("clip+" + clip);
        }

        @Override public void popClip() { events.add("clip-" + clipStack.remove(clipStack.size() - 1)); }
        @Override public void pushTransform(double x, double y, double scale, double opacity) { events.add("tf+" + x); }
        @Override public void popTransform() { events.add("tf-"); }
        @Override public boolean supportsTransforms() { return transforms; }
        @Override public void fillRect(int left, int top, int right, int bottom, int argb) { }
        @Override public void drawText(String text, int x, int y, int argb, boolean shadow) { }

        private static String nameOf(UiNode node) {
            return node instanceof Probe probe ? probe.name : node.getClass().getSimpleName();
        }
    }

    /** Implements only the required drawing primitives so the interface defaults stay in play. */
    private static final class MinimalCanvas implements PaintCanvas {
        @Override public void fillRect(int left, int top, int right, int bottom, int argb) { }
        @Override public void drawText(String text, int x, int y, int argb, boolean shadow) { }
        @Override public void pushClip(int left, int top, int right, int bottom) { }
        @Override public void popClip() { }
    }
}
