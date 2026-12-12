package cmp;

import org.appliedenergistics.yoga.*;
import org.appliedenergistics.yoga.style.*;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

public final class BenchYoga implements Sample {
    private final AtomicInteger calls = new AtomicInteger();
    private final YogaNode root;
    private YogaNode firstTitle;
    private boolean tallTitle;

    public BenchYoga() {
        var header = box(false, 12, 12, 16, 0, 60, node(160, 36), grow(node(0, 36)), node(96, 36));
        var sidebar = box(true, 8, 12, 12, 240, 0,
                node(0, 32), node(0, 32), node(0, 32), node(0, 32), grow(node(0, 0)));

        var cards = new YogaNode[24];
        for (int i = 0; i < cards.length; i++) {
            final int index = i;
            var title = node(0, 0);
            title.setMeasureFunction((node, width, widthMode, height, heightMode) -> {
                calls.incrementAndGet();
                return new YogaSize(
                        widthMode == YogaMeasureMode.UNDEFINED ? 180 : Math.min(180, width),
                        index == 0 && tallTitle ? 40 : 20);
            });
            if (i == 0) {
                firstTitle = title;
            }
            var row = box(false, 8, 0, 0, 0, 0, title, node(48, 20));
            cards[i] = box(true, 8, 12, 12, 328, 0, row, node(0, 40));
        }

        var rows = new YogaNode[8];
        for (int i = 0; i < rows.length; i++) {
            rows[i] = box(false, 12, 0, 0, 0, 0, cards[3 * i], cards[3 * i + 1], cards[3 * i + 2]);
        }
        var content = grow(box(true, 12, 12, 12, 0, 0, rows));
        var body = grow(box(false, 0, 0, 0, 0, 0, sidebar, content));
        root = box(true, 0, 0, 0, 1280, 960, header, body);
    }

    private static YogaNode node(int width, int height) {
        var node = new YogaNode();
        node.setFlexDirection(YogaFlexDirection.ROW);
        node.setFlexShrink(1);
        if (width > 0) {
            node.setWidth(StyleSizeLength.points(width));
        }
        if (height > 0) {
            node.setHeight(StyleSizeLength.points(height));
        }
        return node;
    }

    private static YogaNode grow(YogaNode node) {
        node.setFlexGrow(1);
        node.setFlexBasisPercent(0);
        return node;
    }

    private static YogaNode box(
            boolean column, int gap, int paddingY, int paddingX, int width, int height, YogaNode... children) {
        var node = node(width, height);
        if (column) {
            node.setFlexDirection(YogaFlexDirection.COLUMN);
        }
        if (gap > 0) {
            node.setGap(YogaGutter.ALL, StyleLength.points(gap));
        }
        if (paddingY > 0) {
            node.setPadding(YogaEdge.VERTICAL, StyleLength.points(paddingY));
        }
        if (paddingX > 0) {
            node.setPadding(YogaEdge.HORIZONTAL, StyleLength.points(paddingX));
        }
        for (int i = 0; i < children.length; i++) {
            node.addChildAt(children[i], i);
        }
        return node;
    }

    @Override
    public void run(boolean dirty) {
        if (dirty) {
            tallTitle = !tallTitle;
            firstTitle.markDirtyAndPropagate();
        }
        root.calculateLayout(1280, 960, YogaDirection.LTR);
    }

    @Override
    public Object root() {
        return root.getLayout();
    }

    @Override
    public List<Rect> rectangles() {
        List<Rect> rectangles = new ArrayList<>();
        collectRectangles(root, rectangles);
        return rectangles;
    }

    private void collectRectangles(YogaNode node, List<Rect> rectangles) {
        rectangles.add(new Rect(
                Math.round(node.getLayoutX()), Math.round(node.getLayoutY()),
                Math.round(node.getLayoutWidth()), Math.round(node.getLayoutHeight())));
        for (int i = 0; i < node.getChildCount(); i++) {
            collectRectangles(node.getChild(i), rectangles);
        }
    }

    @Override
    public int calls() {
        return calls.getAndSet(0);
    }
}
