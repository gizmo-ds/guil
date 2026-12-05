package dev.aika.guil;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StyleTest {

    @Test
    void defaultsMatchSpec() {
        Style s = Style.DEFAULT;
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
        assertThrows(IllegalArgumentException.class, () -> Style.builder().padding(Length.auto()));
        assertThrows(IllegalArgumentException.class, () -> Style.builder().border(Length.auto()));
        assertThrows(IllegalArgumentException.class, () -> Style.builder().gap(Length.auto()));
        assertThrows(IllegalArgumentException.class, () -> Style.builder().width(-1));
        assertThrows(IllegalArgumentException.class, () -> Style.builder().padding(-1));
        assertThrows(IllegalArgumentException.class, () -> Style.builder().aspectRatio(0));
        assertThrows(IllegalArgumentException.class, () -> Style.builder().scrollbarWidth(-1));
        assertThrows(IllegalArgumentException.class, () -> Style.builder().flexGrow(-1));
        assertThrows(IllegalArgumentException.class, () -> Style.builder().flexShrink(-1));

        // Negative margin and inset are allowed
        Style s = Style.builder()
            .margin(-10)
            .inset(-5, 0, 5, 10)
            .grow(1)
            .gridArea("content")
            .gridColumn(GridPlacement.line(2), GridPlacement.span(2))
            .build();
        assertEquals(Length.px(-10), s.marginTop());
        assertEquals(Length.px(-5), s.insetTop());
        assertEquals(1.0f, s.flexGrow());
        assertEquals(Length.percent(0), s.flexBasis());
        assertEquals(GridPlacement.namedLine("content", 1), s.gridRowStart());
        assertEquals(GridPlacement.line(2), s.gridColumnStart());
        assertEquals(GridPlacement.span(2), s.gridColumnEnd());

        assertThrows(UnsupportedOperationException.class, () -> s.autoColumns().add(Track.px(10)));
        assertThrows(UnsupportedOperationException.class, () -> s.gridAreas().add(new GridArea("a", 1, 2, 1, 2)));
    }
}
