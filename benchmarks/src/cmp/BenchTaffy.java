package cmp;

import dev.vfyjxf.taffy.geometry.*;
import dev.vfyjxf.taffy.style.*;
import dev.vfyjxf.taffy.tree.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

public final class BenchTaffy implements Sample {
    private final TaffyTree tree = new TaffyTree();
    private final AtomicInteger calls = new AtomicInteger();
    private final int height;
    private final NodeId root;
    private NodeId firstTitle;
    private boolean tallTitle;

    public BenchTaffy(boolean mix) {
        height = mix ? 720 : 960;
        var header = tree.newWithChildren(
                box(false, 12, 12, 16, 0, 60),
                leaf(160, 36), tree.newLeaf(grow(style(0, 36))), leaf(96, 36));
        var sidebar = tree.newWithChildren(
                box(true, 8, 12, 12, mix ? 0 : 240, 0),
                leaf(0, 32), leaf(0, 32), leaf(0, 32), leaf(0, 32), tree.newLeaf(grow(style(0, 0))));

        var cards = new NodeId[24];
        for (int i = 0; i < cards.length; i++) {
            final int index = i;
            var title = tree.newLeafWithMeasure(style(0, 0), (known, space) -> {
                calls.incrementAndGet();
                return FloatSize.of(Math.min(180, space.width.unwrapOr(180)), index == 0 && tallTitle ? 40 : 20);
            });
            if (i == 0) {
                firstTitle = title;
            }
            var row = tree.newWithChildren(box(false, 8, 0, 0, 0, 0), title, leaf(48, 20));
            cards[i] = tree.newWithChildren(box(true, 8, 12, 12, mix ? 0 : 328, 0), row, leaf(0, 40));
        }

        NodeId body;
        if (mix) {
            var content = tree.newWithChildren(
                    grid(12, TrackSizingFunction.fr(1), TrackSizingFunction.fr(1), TrackSizingFunction.fr(1)),
                    cards);
            body = tree.newWithChildren(
                    grid(0, TrackSizingFunction.fixed(240), TrackSizingFunction.fr(1)), sidebar, content);
        } else {
            var rows = new NodeId[8];
            for (int i = 0; i < rows.length; i++) {
                rows[i] = tree.newWithChildren(
                        box(false, 12, 0, 0, 0, 0), cards[3 * i], cards[3 * i + 1], cards[3 * i + 2]);
            }
            var content = tree.newWithChildren(grow(box(true, 12, 12, 12, 0, 0)), rows);
            body = tree.newWithChildren(grow(box(false, 0, 0, 0, 0, 0)), sidebar, content);
        }
        root = tree.newWithChildren(box(true, 0, 0, 0, 1280, height), header, body);
    }

    private static TaffyStyle style(int width, int height) {
        var style = new TaffyStyle();
        if (width > 0) {
            style.size.width = TaffyDimension.length(width);
        }
        if (height > 0) {
            style.size.height = TaffyDimension.length(height);
        }
        return style;
    }

    private static TaffyStyle grow(TaffyStyle style) {
        style.flexGrow = 1;
        style.flexBasis = TaffyDimension.percent(0);
        return style;
    }

    private static TaffyStyle box(boolean column, int gap, int paddingY, int paddingX, int width, int height) {
        var style = style(width, height);
        style.alignItems = AlignItems.STRETCH;
        style.flexDirection = column ? FlexDirection.COLUMN : FlexDirection.ROW;
        style.gap = TaffySize.all(LengthPercentage.length(gap));
        style.padding = TaffyRect.of(
                LengthPercentage.length(paddingX), LengthPercentage.length(paddingX),
                LengthPercentage.length(paddingY), LengthPercentage.length(paddingY));
        return style;
    }

    private static TaffyStyle grid(int gap, TrackSizingFunction... columns) {
        var style = grow(style(0, 0));
        style.display = TaffyDisplay.GRID;
        style.gap = TaffySize.all(LengthPercentage.length(gap));
        style.padding = TaffyRect.all(LengthPercentage.length(gap));
        style.gridTemplateColumns.addAll(Arrays.asList(columns));
        return style;
    }

    private NodeId leaf(int width, int height) {
        return tree.newLeaf(style(width, height));
    }

    @Override
    public void run(boolean dirty) {
        if (dirty) {
            tallTitle = !tallTitle;
            tree.markDirty(firstTitle);
        }
        tree.computeLayout(root, TaffySize.of(AvailableSpace.definite(1280), AvailableSpace.definite(height)));
    }

    @Override
    public Object root() {
        return tree.getLayout(root);
    }

    @Override
    public List<Rect> rectangles() {
        List<Rect> rectangles = new ArrayList<>();
        collectRectangles(root, rectangles);
        return rectangles;
    }

    private void collectRectangles(NodeId node, List<Rect> rectangles) {
        var layout = tree.getLayout(node);
        rectangles.add(new Rect(
                Math.round(layout.location().x), Math.round(layout.location().y),
                Math.round(layout.size().width), Math.round(layout.size().height)));
        for (var child : tree.getChildren(node)) {
            collectRectangles(child, rectangles);
        }
    }

    @Override
    public int calls() {
        return calls.getAndSet(0);
    }
}
