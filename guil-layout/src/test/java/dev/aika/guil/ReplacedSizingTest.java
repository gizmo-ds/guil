package dev.aika.guil;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ReplacedSizingTest {
    @Test
    void normalAlignmentDistinguishesReplacedElementsFromControls() {
        Node image = Node.leaf(input -> new Size(30, 20)).editStyle(style -> style.itemIsReplaced(true));
        Node control = Node.leaf(input -> new Size(30, 20)).editStyle(style -> style.itemIsCompressibleReplaced(true));
        Node block = Node.block(image, control).size(100, 100);
        block.computeLayout(100, 100);
        assertEquals(30f, image.layout().width());
        assertEquals(30f, control.layout().width());

        block.editStyle(style -> style.display(Display.GRID));
        block.computeLayout(100, 100);
        assertEquals(30f, image.layout().width());
        assertEquals(100f, control.layout().width());
        image.justifySelf(Align.STRETCH);
        block.computeLayout(100, 100);
        assertEquals(100f, image.layout().width());

        image.justifySelf(Align.AUTO).absolute().left(0).right(0);
        control.absolute().left(0).right(0);
        block.relative().computeLayout(100, 100);
        assertEquals(30f, image.layout().width());
        assertEquals(100f, control.layout().width());
    }

    @Test
    void compressibleBlockChildWithCyclicPercentageWidthContributesZeroToMinContent() {
        Node control = Node.leaf(input -> new Size(30, 20)).widthPercent(100)
            .editStyle(style -> style.itemIsCompressibleReplaced(true));
        Node block = Node.block(control);
        block.computeLayout(AvailableSpace.minContent(), AvailableSpace.maxContent());
        assertEquals(0f, block.layout().width());
        block.computeLayout(AvailableSpace.maxContent(), AvailableSpace.maxContent());
        assertEquals(30f, block.layout().width());
    }

    @Test
    void percentageMaximumCompressesOnlyReplacedItemsWithDefiniteGridWidth() {
        Node child = Node.leaf().size(100, 20).minWidth(0).maxWidth(Length.percent(100));
        Node grid = Node.grid(child).width(0).columnTracks(Track.fr(1));

        child.editStyle(style -> style.itemIsCompressibleReplaced(true));
        grid.computeLayout();
        assertEquals(100f, child.layout().width());
        child.editStyle(style -> style.itemIsReplaced(true));
        grid.computeLayout();
        assertEquals(0f, child.layout().width());
    }
}
