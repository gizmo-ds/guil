package dev.aika.guil;

import org.junit.jupiter.api.Test;

import java.util.OptionalDouble;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class StyleTest {

    @Test
    void defaultsMatchSpec() {
        LayoutStyle s = LayoutStyle.DEFAULT;
        assertEquals(Display.FLEX, s.display());
        assertEquals(Direction.INHERIT, s.direction());
        assertEquals(Position.RELATIVE, s.position());
        assertEquals(BoxSizing.BORDER_BOX, s.boxSizing());
        assertEquals(Length.AUTO, s.width());
        assertEquals(Length.AUTO, s.height());
        assertEquals(Length.ZERO, s.gapX());
        assertEquals(Length.ZERO, s.gapY());
        assertEquals(0.0f, s.flexGrow());
        assertEquals(1.0f, s.flexShrink());
        assertEquals(Length.AUTO, s.flexBasis());
        assertEquals(FlexWrap.NO_WRAP, s.flexWrap());
    }

    @Test
    void builderValidationAndImmutability() {
        assertThrows(IllegalArgumentException.class, () -> LayoutStyle.builder().padding(Length.auto()));
        assertThrows(IllegalArgumentException.class, () -> LayoutStyle.builder().border(Length.auto()));
        assertThrows(IllegalArgumentException.class, () -> LayoutStyle.builder().gap(Length.auto()));
        assertThrows(IllegalArgumentException.class, () -> LayoutStyle.builder().width(-1));
        assertThrows(IllegalArgumentException.class, () -> LayoutStyle.builder().padding(-1));
        assertThrows(IllegalArgumentException.class, () -> LayoutStyle.builder().aspectRatio(0));
        assertThrows(IllegalArgumentException.class, () -> LayoutStyle.builder().scrollbarWidth(-1));
        assertThrows(IllegalArgumentException.class, () -> LayoutStyle.builder().flexGrow(-1));
        assertThrows(IllegalArgumentException.class, () -> LayoutStyle.builder().flexShrink(-1));

        // Negative margin and inset are allowed
        LayoutStyle s = LayoutStyle.builder()
            .margin(-10)
            .inset(-5, 0, 5, 10)
            .grow(1)
            .gridArea("content")
            .gridColumn(GridPlacement.line(2), GridPlacement.span(2))
            .size(Length.percent(100), 24)
            .minSize(10, Length.percent(50))
            .maxSize(Length.percent(80), 200)
            .build();
        assertEquals(Length.px(-10), s.marginTop());
        assertEquals(Length.px(-5), s.insetTop());
        assertEquals(1.0f, s.flexGrow());
        assertEquals(Length.percent(0), s.flexBasis());
        assertEquals(GridPlacement.namedLine("content", 1), s.gridRowStart());
        assertEquals(GridPlacement.line(2), s.gridColumnStart());
        assertEquals(GridPlacement.span(2), s.gridColumnEnd());
        assertEquals(Length.percent(100), s.width());
        assertEquals(Length.px(24), s.height());
        assertEquals(Length.px(10), s.minWidth());
        assertEquals(Length.percent(50), s.minHeight());
        assertEquals(Length.percent(80), s.maxWidth());
        assertEquals(Length.px(200), s.maxHeight());

        assertThrows(UnsupportedOperationException.class, () -> s.autoColumns().add(Track.px(10)));
        assertThrows(UnsupportedOperationException.class, () -> s.gridAreas().add(new GridArea("a", 1, 2, 1, 2)));
    }

    @Test
    void dynamicMeasureSetClearAndGuards() {
        AtomicInteger calls = new AtomicInteger();
        Node leaf = Node.leaf();
        assertNull(leaf.measure());
        Node root = Node.column(leaf).width(200);
        root.computeLayout(200, 200);
        assertEquals(0f, leaf.layout().height());

        leaf.measure(input -> {
            calls.incrementAndGet();
            return new Size(50, 20);
        });
        assertNotNull(leaf.measure());
        root.computeLayout(200, 200);
        assertEquals(20f, leaf.layout().height());
        assertTrue(calls.get() >= 1);

        // Cannot add children or set Display.GRID while measurable
        assertThrows(IllegalArgumentException.class, () -> leaf.add(Node.leaf()));
        assertThrows(IllegalArgumentException.class, () -> leaf.display(Display.GRID));

        // Clearing measure re-enables children and Display.GRID
        leaf.measure(null);
        assertNull(leaf.measure());
        leaf.display(Display.GRID);
        leaf.add(Node.leaf().size(10, 10));
        assertThrows(IllegalArgumentException.class, () -> leaf.measure(input -> new Size(1, 1)));
    }

    @Test
    void absoluteBoundsAndRectHelpers() {
        Node inner = Node.leaf().size(30, 20);
        Node mid = Node.column(inner).padding(10, 15);
        Node root = Node.column(mid).padding(5, 7).size(200, 100);

        assertThrows(IllegalStateException.class, inner::absoluteBounds);
        root.computeLayout(200, 100);

        assertEquals(22f, inner.absoluteX());
        assertEquals(15f, inner.absoluteY());
        Rect bounds = inner.absoluteBounds();
        assertEquals(new Rect(22f, 15f, 30f, 20f), bounds);
        assertEquals(22f, bounds.left());
        assertEquals(15f, bounds.top());
        assertEquals(52f, bounds.right());
        assertEquals(35f, bounds.bottom());
        assertTrue(bounds.contains(22, 15));
        assertFalse(bounds.contains(52, 15));
        assertEquals(new Rect(30f, 20f, 22f, 15f), bounds.intersect(new Rect(30, 20, 100, 100)));
        assertEquals(bounds, inner.unroundedAbsoluteBounds());
    }

    @Test
    void measureInputAndAvailableSpaceHelpers() {
        AvailableSpace def = AvailableSpace.available(120f);
        assertTrue(def.isDefinite());
        assertEquals(120f, def.orElse(50f));
        assertEquals(OptionalDouble.of(120.0), def.toOptional());

        AvailableSpace intrinsic = AvailableSpace.maxContent();
        assertFalse(intrinsic.isDefinite());
        assertEquals(50f, intrinsic.orElse(50f));
        assertTrue(intrinsic.toOptional().isEmpty());

        MeasureInput withKnown = new MeasureInput(OptionalDouble.of(80), OptionalDouble.empty(), def, intrinsic);
        assertEquals(80f, withKnown.knownWidthOr(10f));
        assertEquals(10f, withKnown.knownHeightOr(10f));
        assertEquals(80f, withKnown.resolvedWidthOr(10f));
        assertEquals(10f, withKnown.resolvedHeightOr(10f));

        MeasureInput withoutKnown = new MeasureInput(OptionalDouble.empty(), OptionalDouble.empty(), def, intrinsic);
        assertEquals(120f, withoutKnown.resolvedWidthOr(10f));
        assertEquals(99f, withoutKnown.resolvedHeightOr(99f));
    }

    @Test
    void nodeFluentSettersMirrorStyleBuilder() {
        Node n = Node.leaf()
            .display(Display.FLEX)
            .flexDirection(FlexDirection.COLUMN_REVERSE)
            .flexWrap(FlexWrap.WRAP)
            .alignContent(Justify.SPACE_BETWEEN)
            .justifyItems(Align.END)
            .justifySelf(Align.CENTER)
            .border(1, 2, 3, 4)
            .overflow(Overflow.HIDDEN, Overflow.SCROLL)
            .scrollbarWidth(12)
            .aspectRatio(16f / 9f)
            .size(Length.percent(100), 40)
            .paddingLeft(6)
            .marginTop(8);

        LayoutStyle s = n.style();
        assertEquals(Display.FLEX, s.display());
        assertEquals(FlexDirection.COLUMN_REVERSE, s.flexDirection());
        assertEquals(FlexWrap.WRAP, s.flexWrap());
        assertEquals(Justify.SPACE_BETWEEN, s.alignContent());
        assertEquals(Align.END, s.justifyItems());
        assertEquals(Align.CENTER, s.justifySelf());
        assertEquals(Length.px(1), s.borderTop());
        assertEquals(Length.px(2), s.borderRight());
        assertEquals(Length.px(3), s.borderBottom());
        assertEquals(Length.px(4), s.borderLeft());
        assertEquals(Overflow.HIDDEN, s.overflowX());
        assertEquals(Overflow.SCROLL, s.overflowY());
        assertEquals(12f, s.scrollbarWidth());
        assertEquals(16f / 9f, s.aspectRatio().orElseThrow());
        assertEquals(Length.percent(100), s.width());
        assertEquals(Length.px(40), s.height());
        assertEquals(Length.px(6), s.paddingLeft());
        assertEquals(Length.px(8), s.marginTop());
    }
}
