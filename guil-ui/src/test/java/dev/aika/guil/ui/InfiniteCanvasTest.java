package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class InfiniteCanvasTest {
    private static final PaintCanvas PAINT = new PaintCanvas() {
        @Override public boolean supportsTransforms() { return true; }
        @Override public void fillRect(int l, int t, int r, int b, int argb) {}
        @Override public void drawText(String text, int x, int y, int argb, boolean shadow) {}
        @Override public void pushClip(int l, int t, int r, int b) {}
        @Override public void popClip() {}
    };

    private static UiRuntime mount(UiNode root) {
        return new UiRuntime(scope -> root, () -> text -> new Size(text.length(), 8), 100, 80);
    }

    @Test
    void wheelAnchorsNegativeWorldPointAndBackgroundDragLeavesOverlayFixed() {
        InfiniteCanvas canvas = Ui.infiniteCanvas();
        UiNode marker = Ui.row().style(s -> s.absolute().left(-25).top(-15).size(10, 10));
        UiNode overlay = Ui.row().style(s -> s.absolute().left(2).top(2).size(10, 10));
        canvas.world().add(marker);
        canvas.add(overlay);
        canvas.camera(50, 40, 1);
        UiNode outer = Ui.column(canvas).style(s -> s.fill()).visual(v -> v.translateX(10).translateY(5));
        try (UiRuntime runtime = mount(outer)) {
            runtime.render(PAINT);
            assertSame(marker, runtime.hitTest(40, 35));
            assertSame(overlay, runtime.hitTest(15, 10));
            assertTrue(runtime.mouseScroll(40, 35, 0, 1));
            runtime.render(PAINT);
            assertTrue(canvas.zoom() > 1);
            assertEquals(-20, canvas.worldX(40), 1e-8);
            assertEquals(-10, canvas.worldY(35), 1e-8);
            assertSame(marker, runtime.hitTest(40, 35));

            assertTrue(runtime.mouseDown(60, 50, 0));
            assertTrue(runtime.mouseDrag(80, 60, 0, 20, 10));
            runtime.render(PAINT);
            runtime.mouseUp(80, 60, 0);
            assertEquals(60, canvas.hostFromWorldX(-20), 1e-8);
            assertEquals(45, canvas.hostFromWorldY(-10), 1e-8);
            assertSame(marker, runtime.hitTest(60, 45));
            assertSame(overlay, runtime.hitTest(15, 10));
        }
    }

    @Test
    void cameraChangesReachProjectionsAndHitsWithoutAnInterveningPaint() {
        for (boolean virtual : new boolean[]{false, true}) {
            var canvas = virtual ? Ui.infiniteCanvas(0, new Tiles()) : Ui.infiniteCanvas();
            if (!virtual) canvas.world().add(Ui.row().style(s -> s.absolute().left(1).top(1).size(16, 16)));
            try (var ui = mount(canvas)) {
                var marker = canvas.world().children().get(0);
                canvas.camera(40, 10, 2);
                assertProjected(ui, canvas, marker, 64, 34, 12);
                ui.render(PAINT);
                canvas.panBy(-30, 20);
                assertProjected(ui, canvas, marker, 34, 54, 12);
                assertTrue(canvas.zoomOnScroll(10, 30, 1));
                assertProjected(ui, canvas, marker, 46, 66, 15);
                ui.render(PAINT);
                assertProjected(ui, canvas, marker, 46, 66, 15);
            }
        }
    }

    private static void assertProjected(UiRuntime ui, InfiniteCanvas canvas, UiNode marker,
                                        double x, double y, double coordinate) {
        assertEquals(coordinate, canvas.worldX(x), 1e-9);
        assertEquals(coordinate, canvas.worldY(y), 1e-9);
        assertEquals(x, canvas.hostFromWorldX(coordinate), 1e-9);
        assertEquals(y, canvas.hostFromWorldY(coordinate), 1e-9);
        assertSame(marker, ui.hitTest(x, y));
    }

    @Test
    void worldProjectionIncludesBoundAndGcssTransformsButNotTheViewportTransform() {
        var canvas = Ui.infiniteCanvas().visual(v -> v.translateX(3).translateY(4));
        var marker = Ui.row().style(s -> s.absolute().left(4).top(5).size(4, 4));
        canvas.world().add(marker);
        try (var ui = new UiRuntime(scope -> {
            canvas.world().bindVisual(scope.state(20), (x, v) -> v.translateX(x).scale(1.5));
            return canvas;
        }, () -> text -> new Size(text.length(), 8), 10, 9, 100, 80)) {
            double x = marker.bounds().left() + 1;
            double y = marker.bounds().top() + 1;
            assertEquals(37.5, canvas.projectX(x));
            assertEquals(18, canvas.projectY(y));
            assertSame(marker, ui.hitTest(37.5, 18));

            canvas.world().style("transform: translateY(6px)");
            ui.render(PAINT);
            canvas.camera(2, 3, 2);
            // The viewport painter already inherits the canvas's own translation.
            assertEquals(47, canvas.projectX(x));
            assertEquals(36, canvas.projectY(y));
            assertEquals(50, canvas.hostFromWorldX(5));
            assertEquals(40, canvas.hostFromWorldY(6));
            assertSame(marker, ui.hitTest(50, 40));
            ui.render(PAINT);
            assertEquals(47, canvas.projectX(x));
            assertEquals(36, canvas.projectY(y));

            canvas.world().transformOrigin(0.125, 0.125);
            assertEquals(22, canvas.projectX(x));
            assertEquals(16, canvas.projectY(y));
            assertSame(marker, ui.hitTest(25, 20));
        }
    }

    @Test
    void canvasFluentHooksPreserveTheCameraApiAndCanInterceptWheelZoom() {
        InfiniteCanvas canvas = Ui.infiniteCanvas().addClass("board").wheelZoom(0.25, 4, 2)
            .style(s -> s.fill()).focusable(true).onInput(new CustomInputHandler() {
                @Override public boolean onMouseScroll(UiNode node, double x, double y, double dx, double dy) {
                    return dy < 0;
                }
            }).onLayout(node -> assertEquals(node.bounds(), node.world().bounds()));
        try (var ui = mount(canvas)) {
            assertTrue(ui.focus(canvas));
            assertTrue(ui.mouseScroll(20, 10, 0, 1));
            assertEquals(2, canvas.zoom());
            assertTrue(ui.mouseScroll(20, 10, 0, -1));
            assertEquals(2, canvas.zoom());
        }
    }

    @Test
    void pendingOuterCameraIsIncludedWhenZoomingAnInnerCanvas() {
        var outer = Ui.infiniteCanvas();
        var inner = Ui.infiniteCanvas();
        inner.style(s -> s.absolute().left(5).top(4).size(40, 30));
        outer.world().add(inner);
        try (var ui = mount(outer)) {
            ui.render(PAINT);
            outer.camera(10, 8, 2);
            assertEquals(10, inner.worldX(40), 1e-9);
            assertEquals(10, inner.worldY(36), 1e-9);
            assertTrue(inner.zoomOnScroll(40, 36, 1));
            assertEquals(10, inner.worldX(40), 1e-9);
            assertEquals(10, inner.worldY(36), 1e-9);
            ui.render(PAINT);
            assertEquals(40, inner.hostFromWorldX(10), 1e-9);
            assertEquals(36, inner.hostFromWorldY(10), 1e-9);
        }
    }

    @Test
    void cameraProjectionAndWheelLimitsAgreeWithTheRenderedWorld() {
        var canvas = Ui.infiniteCanvas();
        try (var ui = mount(canvas)) {
            for (double zoom : new double[]{0.001, 0.25, 0.5, 1, 1.75, 2, 3, 1024}) {
                canvas.camera(10, 15, zoom);
                ui.render(PAINT);
                assertEquals(10 + 2 * zoom, canvas.hostFromWorldX(2), 1e-9);
                assertEquals(15 + 3 * zoom, canvas.hostFromWorldY(3), 1e-9);
                assertEquals(2, canvas.worldX(canvas.projectX(2)), 1e-9);
            }
            for (double invalid : new double[]{0, 0.0009, 1025, Double.NaN, Double.POSITIVE_INFINITY}) {
                assertThrows(IllegalArgumentException.class, () -> canvas.camera(0, 0, invalid));
            }
            assertTrue(ui.mouseScroll(10, 15, 0, -100));
            ui.render(PAINT);
            assertEquals(0.25, canvas.zoom());
            assertTrue(ui.mouseScroll(10, 15, 0, 100));
            ui.render(PAINT);
            assertEquals(3, canvas.zoom());
            assertEquals(10, canvas.hostFromWorldX(0), 1e-9);
            assertEquals(15, canvas.hostFromWorldY(0), 1e-9);
        }
    }

    @Test
    void outwardScrollAtOrBeyondWheelLimitsConsumesTheGestureWithoutMovingTheCamera() {
        for (var canvas : List.of(Ui.infiniteCanvas(), Ui.infiniteCanvas(0, new Items()))) {
            try (var ui = mount(canvas)) {
                ui.render(PAINT);
                for (double zoom : new double[]{5, 3, 0.25, 0.1}) {
                    canvas.camera(7, 9, zoom);
                    double outward = zoom >= 3 ? 1 : -1;
                    assertTrue(ui.mouseScroll(40, 30, 0, outward));
                    assertEquals(zoom, canvas.zoom());
                    assertEquals(7, canvas.panX());
                    assertEquals(9, canvas.panY());
                    assertTrue(ui.mouseScroll(40, 30, 0, -outward));
                    assertTrue(outward > 0 ? canvas.zoom() < zoom : canvas.zoom() > zoom);
                    assertEquals(33 / zoom, canvas.worldX(40), 1e-9);
                    assertEquals(21 / zoom, canvas.worldY(30), 1e-9);
                }
            }
        }
    }

    @Test
    void customWheelZoomKeepsThePointerFixedAcrossFractionalStepsAndExtremeScales() {
        for (var canvas : List.of(Ui.infiniteCanvas(), Ui.infiniteCanvas(0, new Items()))) {
            try (var ui = mount(canvas)) {
                ui.render(PAINT);
                canvas.wheelZoom(0.001, 1024, 4);
                assertFalse(canvas.zoomOnScroll(20, 12, 0));
                assertTrue(ui.mouseScroll(20, 12, 0, 0.5));
                assertEquals(2, canvas.zoom());
                assertTrue(ui.mouseScroll(20, 12, 0, -1000));
                assertEquals(0.001, canvas.zoom());
                assertEquals(20, canvas.worldX(20), 1e-8);
                assertTrue(ui.mouseScroll(20, 12, 0, 1000));
                assertEquals(1024, canvas.zoom());
                assertEquals(12, canvas.worldY(12), 1e-8);
                canvas.wheelZoom(InfiniteCanvas.WheelZoom.DEFAULT);
                assertEquals(1024, canvas.zoom());
                canvas.camera(0, 0, 0.01);
                assertEquals(0.01, canvas.zoom());
            }
        }
    }

    @Test
    void rejectsInvalidWheelSettingsWithoutReconfiguringTheCanvas() {
        var canvas = Ui.infiniteCanvas().wheelZoom(0.05, 8, 2);
        var settings = canvas.wheelZoom();
        for (double min : new double[]{0, 0.0009, 9, Double.NaN}) {
            assertThrows(IllegalArgumentException.class, () -> canvas.wheelZoom(min, 8, 2));
        }
        for (double max : new double[]{0, 1025, Double.NaN, Double.POSITIVE_INFINITY}) {
            assertThrows(IllegalArgumentException.class, () -> canvas.wheelZoom(0.1, max, 2));
        }
        for (double factor : new double[]{0, 0.5, 1, Double.NaN, Double.POSITIVE_INFINITY}) {
            assertThrows(IllegalArgumentException.class, () -> canvas.wheelZoom(0.1, 8, factor));
        }
        assertSame(settings, canvas.wheelZoom());
    }

    @Test
    void overscanAbsorbsSmallPansAndReusesOverlappingKeys() {
        var source = new Items() {
            @Override public void query(CanvasViewport area, Set<Integer> pinned, Sink<Integer> sink) {
                queries++;
                assertTrue(area.right() - area.left() <= 140);
                for (int x = (int) Math.ceil(area.left() / 20) * 20; x < area.right(); x += 20) {
                    sink.add(x, x, 10);
                }
            }
        };
        InfiniteCanvas canvas = Ui.infiniteCanvas(20, source);
        try (UiRuntime runtime = mount(canvas)) {
            runtime.render(PAINT);
            UiNode retained = runtime.hitTest(60, 10);
            assertTrue(canvas.world().children().contains(retained));
            int queries = source.queries;
            canvas.panBy(-1, 0);
            runtime.render(PAINT);
            assertEquals(queries, source.queries);
            canvas.panBy(-39, 0);
            runtime.render(PAINT);
            assertSame(retained, runtime.hitTest(20, 10));
            assertTrue(source.disposed.contains(0));
            assertEquals(7, canvas.world().children().size());
            assertTrue(canvas.world().children().contains(runtime.hitTest(80, 10)));
        }
    }

    @Test
    void mediaRulesFollowRecycledTilesWithoutMountingOffscreenItems() {
        var source = new Tiles();
        source.keys = List.of(500, 1);
        var canvas = Ui.infiniteCanvas(0, source);
        canvas.styleSheet(new GcssParser().strict(true).parse("""
            @media (min-width: 100px) {
                :root row[tile="2"] { min-width: 30px; }
            }
            """));
        try (var ui = mount(canvas)) {
            ui.render(PAINT);
            var world = canvas.world();
            assertEquals(1, world.children().size());
            var tile = world.children().get(0);
            assertEquals(16, tile.bounds().width());
            source.keys = List.of(500, 2);
            canvas.invalidateItems();
            ui.render(PAINT);
            assertEquals(List.of(tile), world.children());
            assertEquals("2", tile.attribute("tile"));
            assertEquals(30, tile.bounds().width());
            ui.resize(90, 80);
            ui.render(PAINT);
            assertEquals(List.of(tile), world.children());
            assertEquals(16, tile.bounds().width());
        }
        assertEquals(List.of(2), source.disposed);
    }

    @Test
    void adjacentSelectorUsesTheOffscreenPredecessorInSourceOrder() {
        var source = new Tiles();
        source.keys = List.of(500, 1);
        var canvas = Ui.infiniteCanvas(0, source);
        try (var ui = mount(canvas)) {
            var visible = canvas.world().children().get(0);
            ui.styleSheet(new GcssParser().strict(true).parse("[tile='500'] + [tile='1'] { background: red; }"));
            ui.layout();
            assertEquals(0xffff0000, visible.style().backgroundColor());
            source.keys = List.of(500, 600, 1);
            canvas.invalidateItems();
            ui.layout();
            assertNull(visible.style().backgroundColor());
        }
    }

    @Test
    void reversePositionsIncludeOffscreenItemsAfterAppendingInSourceOrder() {
        var source = new Items();
        source.keys = List.of(1, 500, 600);
        var canvas = Ui.infiniteCanvas(0, source);
        try (var ui = mount(canvas)) {
            var first = canvas.world().children().get(0);
            ui.styleSheet(new GcssParser().strict(true).parse("row:nth-last-child(3) { background: red; }"));
            ui.layout();
            assertEquals(CanvasViewport.ALL, source.lastArea);
            assertEquals(0xffff0000, first.style().backgroundColor());
            source.keys = List.of(1, 500, 600, 700);
            canvas.invalidateItems();
            ui.layout();
            assertNull(first.style().backgroundColor());
            assertEquals(0xffff0000, canvas.world().children().get(1).style().backgroundColor());
        }
    }

    @Test
    void onlyPositionsOfMatchingItemsAndEmptinessOfTheWorldRequireAllItems() {
        var source = new Items();
        source.keys = List.of(500, 1);
        var canvas = Ui.infiniteCanvas(0, source);
        var parser = new GcssParser().strict(true);
        var unrelated = parser.parse("button:first-child, row:empty { color: red; }");
        try (var ui = mount(canvas)) {
            var world = canvas.world();
            ui.styleSheet(GcssStyleSheet.combine(unrelated, parser.parse(
                "row:not(:where(:first-child)) { background: blue; }")));
            ui.layout();
            assertEquals(CanvasViewport.ALL, source.lastArea);
            assertEquals(2, world.children().size());
            assertEquals(0xff0000ff, world.children().get(1).style().backgroundColor());

            ui.styleSheet(unrelated);
            ui.layout();
            assertNotEquals(CanvasViewport.ALL, source.lastArea);
            assertEquals(1, world.children().size());

            source.keys = List.of(500);
            canvas.invalidateItems();
            ui.layout();
            assertTrue(world.children().isEmpty());
            ui.styleSheet(parser.parse("canvas-world:empty { background: red; }"));
            ui.layout();
            assertEquals(CanvasViewport.ALL, source.lastArea);
            assertEquals(1, world.children().size());
            assertNull(world.style().backgroundColor());
        }
    }

    @Test
    void combinedSheetsRestyleOnlyTheVisibleTileAcrossCameraJumps() {
        var source = new Tiles();
        source.keys = List.of(500, 1);
        var canvas = Ui.infiniteCanvas(0, source);
        var base = GcssStyleSheet.parse("canvas-world > row { min-width: 24px; }");
        var selected = GcssStyleSheet.parse("row:is([tile=\"1\"], .selected) { min-width: 30px; }");
        try (var ui = mount(canvas)) {
            var world = canvas.world();
            var tile = world.children().get(0);
            ui.styleSheet(GcssStyleSheet.combine(base, selected));
            ui.layout();
            assertEquals(List.of(tile), world.children());
            assertEquals(30, tile.bounds().width());
            canvas.panBy(-500, -500);
            ui.layout();
            assertEquals(List.of(tile), world.children());
            assertEquals("500", tile.attribute("tile"));
            assertEquals(24, tile.bounds().width());
            tile.addClass("selected");
            ui.layout();
            assertEquals(List.of(tile), world.children());
            assertEquals(30, tile.bounds().width());
            ui.styleSheet(null);
            ui.layout();
            assertEquals(List.of(tile), world.children());
            assertEquals(16, tile.bounds().width());
        }
    }

    @Test
    void duplicateAndFailedSecondMountLeaveOldWindowAliveForRetry() {
        Items source = new Items();
        InfiniteCanvas canvas = Ui.infiniteCanvas(0, source);
        try (UiRuntime runtime = mount(canvas)) {
            runtime.render(PAINT);
            UiNode original = canvas.world().children().get(0);
            source.keys = List.of(1, 1);
            canvas.invalidateItems();
            assertThrows(IllegalArgumentException.class, () -> runtime.render(PAINT));
            assertEquals(List.of(original), canvas.world().children());

            source.keys = List.of(2, 3);
            source.failAt = 3;
            canvas.invalidateItems();
            assertThrows(IllegalStateException.class, () -> runtime.render(PAINT));
            assertEquals(List.of(original), canvas.world().children());
            assertEquals(List.of(2, 3), source.disposed.stream().sorted().toList());

            source.failAt = null;
            canvas.invalidateItems();
            runtime.render(PAINT);
            assertEquals(List.of(1, 2, 3), source.disposed.stream().sorted().toList());
            assertEquals(List.of(runtime.hitTest(2, 2), runtime.hitTest(3, 3)), canvas.world().children());
        }
    }

    @Test
    void recyclingWaitsForSuccessfulMountsAndDisposesTheCurrentBinding() {
        var source = new Tiles();
        var canvas = Ui.infiniteCanvas(0, source);
        try (var ui = mount(canvas)) {
            ui.render(PAINT);
            UiNode original = ui.hitTest(14, 14);
            source.keys = List.of(30, 70);
            source.failAt = 70;
            assertThrows(IllegalStateException.class, canvas::refreshItems);
            assertEquals("1", original.attribute("tile"));
            assertEquals(List.of(70), source.disposed);

            source.failAt = null;
            ui.render(PAINT);
            assertSame(original, ui.hitTest(43, 43));
            assertEquals("30", original.attribute("tile"));
            assertEquals(List.of(70), source.disposed);
        }
        assertEquals(List.of(30, 70, 70), source.disposed.stream().sorted().toList());
    }

    @Test
    void enteringTilesCannotInheritAnOldHover() {
        var source = new Tiles();
        var canvas = Ui.infiniteCanvas(0, source);
        try (var ui = mount(canvas)) {
            ui.render(PAINT, 14, 14);
            source.keys = List.of(30);
            canvas.invalidateItems();
            ui.render(PAINT, 14, 14);
            assertEquals(List.of(1), source.disposed);
            assertEquals("30", ui.hitTest(43, 43).attribute("tile"));
        }
    }

    @Test
    void unrelatedRuntimeTransitionDoesNotPreventTileReuse() {
        var source = new Tiles();
        var canvas = Ui.infiniteCanvas(0, source);
        try (var ui = mount(canvas)) {
            ui.styleSheet(new GcssParser().strict(true).parse("button { transition: opacity 1s; }"));
            ui.render(PAINT);
            var tile = ui.hitTest(14, 14);
            source.keys = List.of(30);
            canvas.refreshItems();
            assertSame(tile, ui.hitTest(43, 43));
            assertEquals("30", tile.attribute("tile"));
        }
    }

    private static final class Clock implements UiHost {
        long now;
        @Override public long nanoTime() { return now; }
        @Override public TextMeasurer textMeasurer() { return text -> new Size(text.length(), 8); }
    }

    @Test
    void recycledTileTransitionsOnlyAfterTheNewBinding() {
        var source = new Tiles();
        var canvas = Ui.infiniteCanvas(0, source);
        canvas.styleSheet(new GcssParser().strict(true).parse("""
            [tile="2"] { transform: translateX(20px); transition: transform 1s linear; }
            [tile="2"].moved { transform: translateX(40px); }
            """));
        var clock = new Clock();
        try (var ui = new UiRuntime(scope -> canvas, clock, 100, 80)) {
            ui.render(PAINT);
            var tile = ui.hitTest(14, 14);
            source.keys = List.of(2);
            canvas.invalidateItems();
            ui.render(PAINT);
            assertSame(tile, ui.hitTest(35, 14));
            assertEquals("2", tile.attribute("tile"));

            tile.addClass("moved");
            clock.now = 500_000_000L;
            ui.render(PAINT);
            assertSame(tile, ui.hitTest(40, 14));
        }
    }

    @Test
    void transferSkipsTransitionsForScopedDescendantsAndTheirParts() {
        var sheet = new GcssParser().strict(true).parse("""
            [tile="2"] .child { transform: translateX(20px); transition: transform 1s linear; }
            [tile="2"] .child::part(thumb) { opacity: .5; transition: opacity 1s linear; }
            """);
        var source = new Tiles() {
            @Override public Element item(Integer key) {
                return scope -> {
                    var child = Ui.row().addClass("child").registerParts("thumb").style(s -> s.size(16, 16));
                    return Ui.row(child).attribute("tile", key.toString()).style(s -> s.size(16, 16)).styleSheet(sheet);
                };
            }
        };
        var canvas = Ui.infiniteCanvas(0, source);
        try (var ui = new UiRuntime(scope -> canvas, new Clock(), 100, 80)) {
            ui.render(PAINT);
            var child = ui.hitTest(14, 14);
            source.keys = List.of(2);
            canvas.invalidateItems();
            ui.render(PAINT);
            assertSame(child, ui.hitTest(35, 14));
            assertEquals(.5, GcssEffects.part(child, "thumb", ui.nanoTime(), child.bounds()).opacity());
        }
    }

    private static class Tiles extends Items implements CanvasItemSource.Recycling<Integer> {
        @Override public Object reuseGroup(Integer key) { return key == 70 ? null : this; }

        @Override public Element item(Integer key) {
            if (reuseGroup(key) == null) return super.item(key);
            return scope -> {
                var tile = Ui.row().attribute("tile", key.toString()).style(s -> s.size(16, 16));
                scope.onDispose(() -> disposed.add(Integer.valueOf(tile.attribute("tile"))));
                return tile;
            };
        }

        @Override public void rebind(Integer previous, Integer next, UiNode root) {
            root.attribute("tile", next.toString());
        }
    }

    @Test
    void failedEnteringItemDoesNotMoveRetainedItemsUntilRetry() {
        var source = new Items() {
            int x = 5;

            @Override public void query(CanvasViewport area, Set<Integer> pinned, Sink<Integer> sink) {
                sink.add(1, x, 1);
                if (x > 5) sink.add(2, 2, 2);
            }
        };
        var canvas = Ui.infiniteCanvas(0, source);
        try (var ui = mount(canvas)) {
            ui.render(PAINT);
            var retained = ui.hitTest(5, 1);
            source.x = 70;
            source.failAt = 2;
            assertThrows(IllegalStateException.class, canvas::refreshItems);
            assertEquals(5, retained.style().layoutStyle().insetLeft().pixels());
            source.failAt = null;
            assertSame(retained, ui.hitTest(70, 1));
        }
    }

    @Test
    void initialCameraDoesNotMountAnUnrelatedPageBeforeFirstRender() {
        Items source = new Items();
        source.keys = List.of(1, 5_000, 5_060);
        InfiniteCanvas canvas = Ui.infiniteCanvas(0, source);
        canvas.camera(-10_000, -10_000, 2);
        assertEquals(1, canvas.projectX(5000.5));
        assertEquals(1, canvas.hostFromWorldY(5000.5));
        try (UiRuntime runtime = mount(canvas)) {
            runtime.render(PAINT);
            assertEquals(List.of(runtime.hitTest(1, 1)), canvas.world().children());
            assertTrue(source.disposed.isEmpty());
        }
        assertEquals(List.of(5_000), source.disposed);
    }

    @Test
    void modalRetainsItsReturnFocusAcrossAnOffscreenRoundTrip() {
        Items source = new Items() {
            @Override public void query(CanvasViewport area, Set<Integer> pinned, Sink<Integer> sink) {
                if (pinned.contains(1) || area.intersects(0, 0, 40, 20)) sink.add(1, 0, 0);
            }

            @Override public Element item(Integer key) {
                return scope -> Ui.column(Ui.button("edit").style(s -> s.size(40, 20)));
            }
        };
        InfiniteCanvas canvas = Ui.infiniteCanvas(0, source);
        try (UiRuntime runtime = mount(canvas)) {
            runtime.render(PAINT);
            UiNode button = runtime.hitTest(12, 10);
            assertTrue(runtime.focus(button));
            UiOverlay modal = runtime.showModal(Ui.button("close"), 0, 0);
            canvas.panBy(1000, 0);
            runtime.render(PAINT);
            canvas.panBy(-1000, 0);
            runtime.render(PAINT);
            modal.close();
            assertSame(button, runtime.focused());
            assertSame(button, runtime.hitTest(12, 10));
        }
    }

    @Test
    void cameraJumpsPreserveAdjacentPixelsAtBothEndsOfTheWorld() {
        Items source = new Items();
        source.keys = List.of(-1_000_000_000, -999_999_999, 1_000_000_000, 1_000_000_001);
        InfiniteCanvas canvas = Ui.infiniteCanvas(0, source);
        try (UiRuntime runtime = mount(canvas)) {
            for (int base : new int[]{1_000_000_000, -1_000_000_000}) {
                canvas.camera(10 - base, 20 - base, 1);
                assertEquals(base, canvas.worldX(10));
                assertEquals(base, canvas.worldY(20));
                assertEquals(11, canvas.hostFromWorldX(base + 1));
                assertSame(runtime.hitTest(10, 20), canvas.world().children().get(0));
                var adjacent = canvas.world().children().get(1).bounds();
                assertEquals(11, canvas.projectX(adjacent.left()));
                assertEquals(21, canvas.projectY(adjacent.top()));
                runtime.render(PAINT);
                assertEquals(List.of(runtime.hitTest(10, 20), runtime.hitTest(11, 21)), canvas.world().children());
                assertEquals(base + 1, canvas.worldX(11));
                assertEquals(base + 1, canvas.worldY(21));
            }
        }
    }

    @Test
    void invalidationRemovesDeletedKeysAndReattachmentMountsFreshScopes() {
        Items source = new Items();
        InfiniteCanvas canvas = Ui.infiniteCanvas(10, source);
        UiNode root = Ui.column(canvas).style(s -> s.fill());
        InfiniteCanvas other = Ui.infiniteCanvas(10, source);
        try (UiRuntime runtime = mount(root); UiRuntime sibling = mount(other)) {
            runtime.render(PAINT);
            sibling.render(PAINT);
            UiNode untouched = sibling.hitTest(1, 1);
            source.keys = List.of(2);
            canvas.invalidateItems();
            runtime.render(PAINT);
            sibling.render(PAINT);
            assertSame(untouched, sibling.hitTest(1, 1));
            UiNode second = runtime.hitTest(2, 2);
            assertEquals(List.of(second), canvas.world().children());
            assertEquals(List.of(1), source.disposed);
            root.remove(canvas);
            assertEquals(List.of(1, 2), source.disposed);
            root.add(canvas);
            runtime.render(PAINT);
            assertNotSame(second, runtime.hitTest(2, 2));
            assertEquals(List.of(runtime.hitTest(2, 2)), canvas.world().children());
        }
        assertEquals(List.of(1, 1, 2, 2), source.disposed.stream().sorted().toList());
    }

    private static class Items implements CanvasItemSource<Integer> {
        List<Integer> keys = List.of(1);
        final List<Integer> disposed = new ArrayList<>();
        Integer failAt;
        int queries;
        CanvasViewport lastArea;

        @Override public void query(CanvasViewport area, Set<Integer> pinned, Sink<Integer> sink) {
            lastArea = area;
            for (int key : keys) {
                if (area.intersects(key, key, 1, 1)) sink.add(key, key, key);
            }
        }

        @Override public Element item(Integer key) {
            return scope -> {
                scope.onDispose(() -> disposed.add(key));
                if (key.equals(failAt)) throw new IllegalStateException("failed mount");
                return Ui.row().style(s -> s.size(1, 1));
            };
        }
    }
}
