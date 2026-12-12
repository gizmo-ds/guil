package dev.aika.guil.graph;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GraphStyleTest {
    @Test
    void partialOverridesInheritWireStyleAndValidateMetrics() {
        var metrics = GraphMetrics.builder().nodeWidth(240).build();
        var elbow = WireStyle.builder().path(WirePath.ORTHOGONAL).build();
        var builder = GraphTheme.DEFAULT.toBuilder().metrics(metrics).wire(elbow);
        var theme = builder.build();
        assertSame(elbow, theme.previewWire());
        assertSame(WireStyle.DEFAULT, theme.toBuilder().wire(WireStyle.DEFAULT).build().previewWire());
        assertSame(WireStyle.DEFAULT, builder.previewWire(WireStyle.DEFAULT).build().previewWire());
        assertSame(elbow, builder.previewWire(null).build().previewWire());
        assertEquals(240, metrics.toBuilder().socketInset(0).build().nodeWidth());
        assertThrows(IllegalArgumentException.class, () -> GraphMetrics.builder().socketSize(0).build());
        assertThrows(IllegalArgumentException.class, () -> GraphMetrics.builder().rowGap(-1).build());
    }
}
