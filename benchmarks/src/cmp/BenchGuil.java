package cmp;

import dev.aika.guil.AvailableSpace;
import dev.aika.guil.Layout;
import dev.aika.guil.Node;
import dev.aika.guil.Size;
import dev.aika.guil.Track;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

// Match GuilLayoutBenchmark's sample, or use eight Flexbox rows for the Yoga comparison.
final class BenchGuil implements Sample {
    private final AtomicInteger measureCalls = new AtomicInteger();
    private final int height;
    private final Node rootNode;
    private Node dirtyLeaf;
    private boolean toggle;

    BenchGuil(boolean grid) {
        height = grid ? 720 : 960;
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
                measureCalls.incrementAndGet();
                float maxWidth = input.availableWidth() instanceof AvailableSpace.Definite d
                        ? d.value()
                        : 180f;
                float extra = (index == 0 && toggle) ? 20f : 0f;
                return new Size(Math.min(180f, maxWidth), 20f + extra);
            });
            Node badge = Node.leaf().size(48, 20);
            if (i == 0) {
                dirtyLeaf = title;
            }
            cards[i] = Node.column(
                    Node.row(title, badge).gap(8),
                    Node.leaf().height(40)
            ).gap(8).padding(12, 12);
        }

        Node body;
        if (grid) {
            Node gridNode = Node.grid(cards)
                    .columnTracks(Track.fr(1), Track.fr(1), Track.fr(1))
                    .gap(12)
                    .padding(12, 12)
                    .grow(1);

            body = Node.grid(sidebar, gridNode)
                    .columnTracks(Track.px(240), Track.fr(1))
                    .grow(1);
        } else {
            Node[] rows = new Node[8];
            for (Node card : cards) {
                card.width(328);
            }
            for (int r = 0; r < rows.length; r++) {
                int i = r * 3;
                rows[r] = Node.row(cards[i], cards[i + 1], cards[i + 2]).gap(12);
            }

            Node flexGrid = Node.column(rows)
                    .gap(12)
                    .padding(12, 12)
                    .grow(1);

            body = Node.row(sidebar.width(240), flexGrid)
                    .grow(1);
        }

        rootNode = Node.column(header, body).size(1280, height);
    }

    @Override
    public void run(boolean dirty) {
        if (dirty) {
            toggle = !toggle;
            dirtyLeaf.invalidateMeasure();
        }
        rootNode.computeLayout(1280, height);
    }

    @Override
    public Object root() {
        return rootNode.layout();
    }

    @Override
    public List<Rect> rectangles() {
        List<Rect> result = new ArrayList<>();
        collect(rootNode, result);
        return result;
    }

    private static void collect(Node node, List<Rect> result) {
        Layout l = node.layout();
        result.add(new Rect(Math.round(l.x()), Math.round(l.y()), Math.round(l.width()), Math.round(l.height())));
        for (Node child : node.children()) {
            collect(child, result);
        }
    }

    @Override
    public int calls() {
        return measureCalls.getAndSet(0);
    }
}
