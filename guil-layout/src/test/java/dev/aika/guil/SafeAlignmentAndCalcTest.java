package dev.aika.guil;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SafeAlignmentAndCalcTest {

    @Test
    void absoluteSelfAlignmentPositionsTheChildBetweenDefiniteInsets() {
        for (Display display : new Display[] { Display.BLOCK, Display.FLEX, Display.GRID }) {
            Node child = Node.leaf(input -> new Size(20, 20)).absolute()
                .left(10).right(20).top(10).bottom(20)
                .justifySelf(Align.END).alignSelf(Align.CENTER);
            Node parent = Node.block(child).editStyle(b -> b.display(display)).size(100, 100);
            parent.computeLayout(100, 100);

            assertEquals(20f, child.layout().width(), display.name());
            assertEquals(20f, child.layout().height(), display.name());
            assertEquals(60f, child.layout().x(), display.name());
            assertEquals(35f, child.layout().y(), display.name());
        }
    }

    @Test
    void safeCenterFallsBackToStartOnOverflow() {
        Node child = Node.leaf().size(150, 20).flexShrink(0);
        Node unsafeRoot = Node.row(child).size(100, 40).justifyContent(Justify.CENTER);
        unsafeRoot.computeLayout(100, 40);
        assertEquals(-25f, child.layout().x());

        Node child2 = Node.leaf().size(150, 20).flexShrink(0);
        Node safeRoot = Node.row(child2).size(100, 40).justifyContent(Justify.SAFE_CENTER);
        safeRoot.computeLayout(100, 40);
        assertEquals(0f, child2.layout().x());
    }

    @Test
    void calcWithDefiniteAndIndefiniteBasis() {
        Node child = Node.leaf().width(Length.calc(20, 50)).height(30);
        Node definiteRoot = Node.row(child).size(200, 100);
        definiteRoot.computeLayout(200, 100);
        assertEquals(120f, child.layout().width()); // 20 + 200 * 0.5

        // An indefinite preferred size falls back to the measured width.
        Node child2 = Node.leaf(in -> new Size(40, 30)).width(Length.calc(20, 50));
        Node indefRoot = Node.row(child2);
        indefRoot.computeLayout();
        assertEquals(40f, child2.layout().width());
    }

    @Test
    void indefiniteCalcMarginAndPaddingKeepTheirPixelComponent() {
        Length calc = Length.calc(100, 10);
        Node blockMargin = Node.block(Node.block(Node.leaf().size(50, 10)).marginLeft(calc));
        Node blockPadding = Node.block(Node.block(Node.leaf().size(50, 10)).paddingLeft(calc));
        Node flexPadding = Node.row(Node.leaf(input -> new Size(50, 10)).paddingLeft(calc));

        for (Node root : new Node[] {blockMargin, blockPadding, flexPadding}) {
            root.computeLayout();
            assertEquals(150f, root.layout().width());
        }
    }

    @Test
    void directionInheritanceAndOverride() {
        Node a = Node.leaf().size(30, 20);
        Node b = Node.leaf().size(30, 20);
        Node inner = Node.row(a, b).width(100);
        Node root = Node.column(inner).width(100).editStyle(s -> s.direction(Direction.RTL));

        root.computeLayout(100, 100);
        // Inherited RTL: first item `a` is on the right (x=70), `b` is at x=40
        assertEquals(70f, a.layout().x());
        assertEquals(40f, b.layout().x());

        // Override inner to LTR
        inner.editStyle(s -> s.direction(Direction.LTR));
        root.computeLayout(100, 100);
        assertEquals(0f, a.layout().x());
        assertEquals(30f, b.layout().x());
    }
}
