package cmp;

import java.util.List;

interface Sample {
    record Rect(int x, int y, int width, int height) {}

    void run(boolean dirty);
    Object root();
    List<Rect> rectangles();
    int calls();
}
