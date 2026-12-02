package dev.aika.guil.bench;

import dev.aika.guil.AvailableSpace;
import dev.aika.guil.Layout;
import dev.aika.guil.Node;
import dev.aika.guil.Size;
import dev.aika.guil.Track;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.TearDown;
import org.openjdk.jmh.infra.Blackhole;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@State(Scope.Thread)
public class GuilLayoutBenchmark {

    @State(Scope.Thread)
    public static class FreshTreeState {
        Node freshRoot;

        @Setup(Level.Invocation)
        public void setupInvocation() {
            freshRoot = createSampleTree(new AtomicInteger(), null, () -> false);
        }
    }

    private Node unchangedRoot;
    private AtomicInteger unchangedMeasureCalls;
    private Layout initialUnchangedLayout;
    private long initialUnchangedRevision;

    private Node dirtyRoot;
    private Node dirtyLeaf;
    private boolean toggle;

    @Setup(Level.Trial)
    public void setupTrial() {
        unchangedMeasureCalls = new AtomicInteger();
        unchangedRoot = createSampleTree(unchangedMeasureCalls, null, () -> false);
        unchangedRoot.computeLayout(1280, 720);
        initialUnchangedLayout = unchangedRoot.layout();
        initialUnchangedRevision = unchangedRoot.layoutRevision();
        unchangedMeasureCalls.set(0);

        Node[] leafHolder = new Node[1];
        dirtyRoot = createSampleTree(new AtomicInteger(), leafHolder, () -> toggle);
        dirtyLeaf = leafHolder[0];
        dirtyRoot.computeLayout(1280, 720);
    }

    @TearDown(Level.Trial)
    public void tearDownTrial() {
        if (unchangedMeasureCalls.get() != 0) {
            throw new IllegalStateException("Expected 0 measure calls on unchanged relayout, got "
                    + unchangedMeasureCalls.get());
        }
        if (unchangedRoot.layout() != initialUnchangedLayout) {
            throw new IllegalStateException("Expected unchanged relayout to reuse the published Layout snapshot");
        }
        if (unchangedRoot.layoutRevision() != initialUnchangedRevision) {
            throw new IllegalStateException("Expected unchanged relayout to preserve layoutRevision "
                    + initialUnchangedRevision + ", got " + unchangedRoot.layoutRevision());
        }
    }

    @Benchmark
    public Node buildTree() {
        return createSampleTree(new AtomicInteger(), null, () -> false);
    }

    @Benchmark
    public void firstLayout(FreshTreeState state, Blackhole bh) {
        state.freshRoot.computeLayout(1280, 720);
        bh.consume(state.freshRoot.layout());
    }

    @Benchmark
    public void relayoutUnchanged(Blackhole bh) {
        unchangedRoot.computeLayout(1280, 720);
        bh.consume(unchangedRoot.layout());
    }

    @Benchmark
    public void relayoutSingleLeafDirty(Blackhole bh) {
        toggle = !toggle;
        dirtyLeaf.invalidateMeasure();
        dirtyRoot.computeLayout(1280, 720);
        bh.consume(dirtyRoot.layout());
    }

    private static Node createSampleTree(AtomicInteger measureCounter, Node[] leafHolder, BooleanSupplier toggleSupplier) {
        Node header = Node.row(
                Node.leaf().size(160, 36),
                Node.leaf().grow(1).height(36),
                Node.leaf().size(96, 36)
        ).gap(12).padding(12, 16).height(60);

        Node sidebar = Node.column(
                Node.leaf().height(32),
                Node.leaf().height(32),
                Node.leaf().height(32),
                Node.leaf().height(32),
                Node.leaf().grow(1)
        ).gap(8).padding(12, 12);

        Node[] cards = new Node[24];
        for (int i = 0; i < cards.length; i++) {
            final int index = i;
            Node title = Node.leaf(input -> {
                measureCounter.incrementAndGet();
                float maxWidth = input.availableWidth() instanceof AvailableSpace.Definite d
                        ? d.value()
                        : 180f;
                float extra = (leafHolder != null && index == 0 && toggleSupplier.getAsBoolean()) ? 20f : 0f;
                return new Size(Math.min(180f, maxWidth), 20f + extra);
            });
            Node badge = Node.leaf().size(48, 20);
            if (leafHolder != null && i == 0) {
                leafHolder[0] = title;
            }
            cards[i] = Node.column(
                    Node.row(title, badge).gap(8),
                    Node.leaf().height(40)
            ).gap(8).padding(12, 12);
        }

        Node grid = Node.grid(cards)
                .columnTracks(Track.fr(1), Track.fr(1), Track.fr(1))
                .gap(12)
                .padding(12, 12)
                .grow(1);

        Node body = Node.grid(sidebar, grid)
                .columnTracks(Track.px(240), Track.fr(1))
                .grow(1);

        return Node.column(header, body).size(1280, 720);
    }
}
