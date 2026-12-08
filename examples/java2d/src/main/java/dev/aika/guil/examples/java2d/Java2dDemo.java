package dev.aika.guil.examples.java2d;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import java.awt.Dimension;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

/** Swing host for the portable GUIL runtime, painted with Java2D. */
public final class Java2dDemo {
    private Java2dDemo() {
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            // Swing decorations avoid AWT's native frame reparenting on XWayland.
            JFrame.setDefaultLookAndFeelDecorated(true);
            DemoPanel panel = new DemoPanel();
            JFrame frame = new JFrame("Gizmo's UI Library - Java2D Demo");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setContentPane(panel);
            frame.setMinimumSize(new Dimension(720, 480));
            frame.setSize(1000, 680);
            frame.setLocationRelativeTo(null);
            frame.addWindowListener(new WindowAdapter() {
                @Override
                public void windowClosing(WindowEvent event) {
                    panel.close();
                }
            });
            frame.setVisible(true);
            SwingUtilities.invokeLater(panel::requestFocusInWindow);
        });
    }
}
