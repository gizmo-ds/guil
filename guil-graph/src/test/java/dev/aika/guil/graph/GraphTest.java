package dev.aika.guil.graph;

import dev.aika.guil.graph.Graph.Edge;
import dev.aika.guil.graph.Graph.Endpoint;
import dev.aika.guil.graph.NodeType.Parameter;
import dev.aika.guil.graph.NodeType.PortType;
import dev.aika.guil.ui.RichText;
import dev.aika.guil.ui.Ui;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.*;

class GraphTest {
    private static final PortType NUMBER = new PortType("number", 0xFF21C8A1);
    private static final Parameter<Double> VALUE = new Parameter<>("value", 1.0, s -> scope -> Ui.slider(0, 10, s));
    private static final NodeType TYPE = NodeType.builder("test").input("in", "In", NUMBER, VALUE)
        .output("out", NUMBER).output("other", new PortType("bool", 0)).build();

    @Test
    void parameterLabelsCanRepeatButIdsMustBeUnique() {
        var low = new Parameter<>("low", "Level", 1.0, VALUE.editor());
        var high = new Parameter<>("high", "Level", 9.0, VALUE.editor());
        var builder = NodeType.builder("range").parameter(low).parameter(high);
        assertThrows(IllegalArgumentException.class, () -> builder.parameter(
            new Parameter<>("low", "Minimum", 0.0, VALUE.editor())));
        Graph graph = new Graph();
        long id = graph.add(builder.build(), 0, 0);
        graph.set(id, low, 2.0);
        assertEquals(2.0, graph.node(id).value(low));
        assertEquals(9.0, graph.node(id).value(high));
        assertEquals(RichText.plain("Level"), low.label());
        assertEquals(RichText.plain("value"), VALUE.label());
    }

    @Test
    void subscriptionChangesDuringDispatchApplyOnlyToTheNextEdit() {
        Graph graph = new Graph();
        var calls = new ArrayList<String>();
        Runnable[] stop = new Runnable[2];
        stop[0] = graph.onChange(snapshot -> {
            calls.add("first");
            stop[0].run();
            stop[1].run();
            graph.onChange(next -> calls.add("new"));
        });
        stop[1] = graph.onChange(snapshot -> calls.add("second"));
        graph.onChange(snapshot -> calls.add("last"));
        long id = graph.add(TYPE, 0, 0);
        stop[1].run();
        graph.move(id, 1, 0);
        assertEquals(java.util.List.of("first", "second", "last", "last", "new"), calls);
    }

    @Test
    void snapshotsDoNotDriftAndRemovalPublishesOneConsistentChange() {
        Graph g = new Graph();
        long a = g.add(TYPE, 0, 0), b = g.add(TYPE, 40, 0);
        assertTrue(g.connect(g.node(a).port("out"), g.node(b).port("in")));
        var initial = g.snapshot();
        var changes = new ArrayList<Graph.Snapshot>();
        Runnable off = g.onChange(changes::add);
        g.set(b, VALUE, 2.0);
        g.move(b, 10.5, -5);
        g.remove(a);
        off.run();
        assertTrue(g.add(TYPE, 0, 0) > b);
        assertEquals(3, changes.size());
        assertTrue(changes.get(2).edges().isEmpty());
        assertEquals(2.0, g.node(b).value(VALUE));
        assertEquals(1.0, initial.nodes().get(b).value(VALUE));
        assertEquals(40, initial.nodes().get(b).x());
        assertEquals(1, initial.edges().size());
        assertThrows(UnsupportedOperationException.class, () -> initial.edges().clear());
        assertThrows(UnsupportedOperationException.class, () -> g.node(b).values().clear());
    }

    @Test
    void replacementValidatesDirectionExistenceTypeCapacityAndOldEdgeBeforeCommit() {
        Graph g = new Graph();
        long a = g.add(TYPE, 0, 0), b = g.add(TYPE, 0, 0), c = g.add(TYPE, 0, 0);
        Edge old = new Edge(g.node(a).port("out"), g.node(b).port("in"));
        assertTrue(g.connect(old.output(), old.input()));
        var before = g.snapshot();
        var events = new ArrayList<Graph.Snapshot>();
        g.onChange(events::add);
        Endpoint next = g.node(c).port("out");
        assertFalse(g.connect(next, old.input()));
        assertFalse(g.reconnect(old, old.input(), next));
        assertFalse(g.reconnect(old, g.node(b).port("out"), old.input()));
        assertFalse(g.reconnect(old, g.node(c).port("other"), old.input()));
        assertFalse(g.reconnect(old, new Endpoint(99, "out"), old.input()));
        assertFalse(g.reconnect(old, next, g.node(a).port("bad")));
        assertEquals(before, g.snapshot());
        assertTrue(events.isEmpty());
        assertTrue(g.reconnect(old, next, old.input()));
        assertFalse(g.reconnect(old, next, g.node(a).port("in")));
        assertEquals(1, events.size());
        assertEquals(java.util.Set.of(new Edge(next, old.input())), events.get(0).edges());
    }

    @Test
    void customPolicyControlsTypesMultiplicityAndSelfLinksButCannotBypassDirectionOrMutate() {
        Graph g = new Graph((snapshot, candidate) -> snapshot.edges().size() < 2);
        long id = g.add(TYPE, 0, 0);
        Endpoint to = g.node(id).port("in");
        assertTrue(g.connect(g.node(id).port("other"), to));
        assertFalse(g.connect(to, to));
        assertTrue(g.connect(g.node(id).port("out"), to));
        assertFalse(g.connect(g.node(id).port("out"), to));
        assertFalse(g.connect(g.node(g.add(TYPE, 1, 1)).port("out"), to));
        g.onChange(s -> assertThrows(IllegalStateException.class, () -> g.remove(id)));
        assertTrue(g.disconnect(new Edge(g.node(id).port("out"), to)));
        assertThrows(IllegalArgumentException.class, () -> NodeType.builder("x").input("p", NUMBER).output("p", NUMBER));
        assertThrows(IllegalArgumentException.class, () -> g.move(id, Double.NaN, 0));
    }
}
