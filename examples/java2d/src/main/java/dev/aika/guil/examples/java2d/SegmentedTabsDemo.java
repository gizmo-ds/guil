package dev.aika.guil.examples.java2d;

import dev.aika.guil.ui.GcssParser;
import dev.aika.guil.ui.GcssStyleSheet;
import dev.aika.guil.ui.Easing;
import dev.aika.guil.ui.Motion;
import dev.aika.guil.ui.Tabs;
import dev.aika.guil.ui.Ui;
import dev.aika.guil.ui.UiNode;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.time.Duration;

/** Segmented and underlined tabs sharing the same sliding indicator. */
public final class SegmentedTabsDemo {
    private static final GcssStyleSheet SHEET = new GcssParser().strict(true).parse("""
        .page { background: #18181c; color: #e6e6e9; padding: 24px; gap: 24px; }
        tabs { width: 100%; focus-outline-color: transparent; }
        tabs:focus-visible { focus-outline-color: #a8a8b3; }
        tabs::part(tab) { padding: 6px 12px; cursor: pointer; }
        /* The shared demo skin fills hovered and selected tabs, which would cover the segmented surface. */
        tabs::part(tab), tabs::part(tab):hover, tabs [role="tab"][aria-selected="true"] { background: transparent; }
        tabs::part(content) { padding-top: 14px; }

        .segmented::part(list) { background: #2c2c32; border-radius: 4px; padding: 3px; }
        .segmented::part(tab) { flex-grow: 1; flex-basis: 0; justify-content: center; }
        .segmented::part(indicator) { z-index: -1; height: 100%; border-radius: 3px; background: #6b6b73; }
        """);

    private SegmentedTabsDemo() { }

    private static Tabs tabs() {
        return Ui.tabs(
            new Tabs.Tab("第一章", Ui.multilineText("选中块会从当前位置滑到新标签。")),
            new Tabs.Tab("比较长的第二章", Ui.multilineText("滑到一半再点别的标签，会从半路直接转向，不会跳回起点。")),
            new Tabs.Tab("第三章", Ui.multilineText("键盘也能用：左右方向键切换，Home 和 End 跳到两端。"))
        ).indicatorMotion(Motion.tween(Duration.ofMillis(200), Easing.EASE_IN_OUT));
    }

    static UiNode page(Tabs segmented, Tabs underlined) {
        return Ui.column(segmented.addClass("segmented"), underlined)
            .addClass("page").styleSheet(SHEET).style(style -> style.fill());
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            JFrame.setDefaultLookAndFeelDecorated(true);
            Tabs segmented = tabs();
            Tabs underlined = tabs();
            DemoPanel panel = new DemoPanel(scope -> page(segmented, underlined));
            JFrame frame = new JFrame("GUIL - Segmented Tabs");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setContentPane(panel);
            frame.setSize(620, 280);
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
            panel.requestFocusInWindow();
            // DemoPanel repaints on input, so only the slide needs extra frames.
            new Timer(16, event -> {
                if (segmented.isAnimating() || underlined.isAnimating()) panel.repaint();
            }).start();
        });
    }
}
