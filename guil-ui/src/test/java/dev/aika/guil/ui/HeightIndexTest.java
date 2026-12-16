package dev.aika.guil.ui;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HeightIndexTest {
    @Test
    void searchesHalfOpenWindowsAcrossGapsEmptyBlocksAndHeightCorrections() {
        var sizes = List.of(12, 0, 8, 17, 3);
        var index = new HeightIndex(sizes, Integer::doubleValue);
        index.add(2, -4);
        index.add(3, 6);
        for (float gap : new float[]{0, 2.5f}) {
            double[] starts = {0, 12 + gap, 12 + 2 * gap, 16 + 3 * gap, 39 + 4 * gap};
            double[] ends = {12, 12 + gap, 16 + 2 * gap, 39 + 3 * gap, 42 + 4 * gap};
            assertEquals(ends[4], index.extent(gap));
            for (int i = 0; i < starts.length; i++) assertEquals(starts[i], index.offset(i, gap));
            for (double y = -1; y <= 54; y += 0.5) {
                int first = 0, end = 0;
                while (first < ends.length && ends[first] <= y) first++;
                while (end < starts.length && starts[end] < y) end++;
                assertEquals(first, index.firstVisible(y, gap));
                assertEquals(end, index.endVisible(y, gap));
            }
        }
    }
}
