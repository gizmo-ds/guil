package cmp;

import java.util.List;

import static cmp.Compare.Engine.*;

public class Verify {
    public static void main(String[] args) {
        verify(133, GuilGrid, TaffyGrid);
        verify(141, GuilFlex, TaffyFlex, YogaFlex);
    }

    private static void verify(int nodes, Compare.Engine... engines) {
        Sample reference = engines[0].build();
        reference.run(false);
        List<Sample.Rect> initial = reference.rectangles();
        reference.run(true);
        List<Sample.Rect> changed = reference.rectangles();
        if (initial.size() != nodes || changed.size() != nodes || initial.equals(changed)) {
            throw new AssertionError("Invalid sample for " + engines[0]);
        }

        for (Compare.Engine engine : engines) {
            Sample sample = engine.build();
            boolean tall = false;
            for (int pass = 0; pass < 129; pass++) {
                boolean dirty = pass % 2 == 1;
                if (dirty) tall = !tall;
                sample.run(dirty);
                boolean measured = sample.calls() > 0;
                if (measured != (pass == 0 || dirty)) {
                    throw new AssertionError(engine + " unexpected measurement behavior on pass " + pass);
                }
                List<Sample.Rect> expected = tall ? changed : initial;
                List<Sample.Rect> actual = sample.rectangles();
                if (actual.size() != nodes) throw new AssertionError(engine + " node count: " + actual.size());
                for (int i = 0; i < nodes; i++) {
                    if (!actual.get(i).equals(expected.get(i))) {
                        throw new AssertionError(engine + " pass " + pass + " node " + i + ": expected "
                                + expected.get(i) + ", got " + actual.get(i));
                    }
                }
            }
            System.out.println(engine + ": verified " + nodes + " nodes over 129 passes");
        }
    }
}
