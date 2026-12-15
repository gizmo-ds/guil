package dev.aika.guil.examples.java2d;

import dev.aika.guil.Align;
import dev.aika.guil.ui.CustomPainter;
import dev.aika.guil.ui.Element;
import dev.aika.guil.ui.KeyModifiers;
import dev.aika.guil.ui.PaintCanvas;
import dev.aika.guil.ui.PaintContext;
import dev.aika.guil.ui.State;
import dev.aika.guil.ui.Ui;
import dev.aika.guil.ui.UiKey;
import dev.aika.guil.ui.UiRect;
import dev.aika.guil.ui.UiRuntime;

import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.util.ArrayList;
import java.util.List;

/** Draws a GUIL tree into a Swing component and forwards pointer and keyboard input to it. */
final class DemoPanel extends JPanel implements PaintCanvas {
    private static final int BACKGROUND = 0xFF0D1117;
    private static final int SURFACE = 0xFF161D27;
    private static final int ACCENT = 0xFF5B9BD5;

    private final Java2dText host = new Java2dText();
    private final List<Shape> clipStack = new ArrayList<>();
    private final ComponentAdapter resizeListener;
    private final UiRuntime runtime;

    private Graphics2D graphics;
    private double mouseX = Double.NaN;
    private double mouseY = Double.NaN;

    DemoPanel() {
        setBackground(new Color(BACKGROUND, true));
        setFocusable(true);
        setFocusTraversalKeysEnabled(false);

        runtime = new UiRuntime(buildRoot(), host, 800, 500);

        resizeListener = new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent event) {
                runtime.resize(getWidth(), getHeight());
                repaint();
            }
        };
        addComponentListener(resizeListener);

        MouseAdapter pointer = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent event) {
                if (!SwingUtilities.isLeftMouseButton(event)) return;
                updatePointer(event);
                requestFocusInWindow();
                runtime.mouseDown(event.getX(), event.getY(), 0);
                repaint();
            }

            @Override
            public void mouseReleased(MouseEvent event) {
                if (!SwingUtilities.isLeftMouseButton(event)) return;
                updatePointer(event);
                runtime.mouseUp(event.getX(), event.getY(), 0);
                repaint();
            }

            @Override
            public void mouseMoved(MouseEvent event) {
                updatePointer(event);
                runtime.mouseMove(event.getX(), event.getY());
                repaint();
            }

            @Override
            public void mouseDragged(MouseEvent event) {
                if (!SwingUtilities.isLeftMouseButton(event)) return;
                runtime.mouseDrag(event.getX(), event.getY(), 0, event.getX() - mouseX, event.getY() - mouseY);
                updatePointer(event);
                repaint();
            }

            @Override
            public void mouseExited(MouseEvent event) {
                mouseX = Double.NaN;
                mouseY = Double.NaN;
                repaint();
            }
        };
        addMouseListener(pointer);
        addMouseMotionListener(pointer);

        addKeyListener(new KeyAdapter() {
            private char highSurrogate;

            @Override
            public void keyPressed(KeyEvent event) {
                UiKey key = switch (event.getKeyCode()) {
                    case KeyEvent.VK_TAB -> UiKey.TAB;
                    case KeyEvent.VK_ENTER -> UiKey.ENTER;
                    case KeyEvent.VK_SPACE -> UiKey.SPACE;
                    case KeyEvent.VK_BACK_SPACE -> UiKey.BACKSPACE;
                    case KeyEvent.VK_DELETE -> UiKey.DELETE;
                    case KeyEvent.VK_LEFT -> UiKey.LEFT;
                    case KeyEvent.VK_RIGHT -> UiKey.RIGHT;
                    default -> null;
                };
                if (key == null) return;
                int modifiers = (event.isShiftDown() ? KeyModifiers.SHIFT : 0)
                    | (event.isControlDown() ? KeyModifiers.CONTROL : 0)
                    | (event.isAltDown() ? KeyModifiers.ALT : 0)
                    | (event.isMetaDown() ? KeyModifiers.META : 0);
                if (runtime.keyDown(key, modifiers)) {
                    event.consume();
                    repaint();
                }
            }

            @Override
            public void keyTyped(KeyEvent event) {
                char typed = event.getKeyChar();
                if (Character.isHighSurrogate(typed)) {
                    highSurrogate = typed;
                    return;
                }
                int codePoint = Character.isSurrogatePair(highSurrogate, typed)
                    ? Character.toCodePoint(highSurrogate, typed)
                    : typed;
                highSurrogate = 0;
                if (typed != KeyEvent.CHAR_UNDEFINED && runtime.charTyped(codePoint)) {
                    event.consume();
                    repaint();
                }
            }
        });
    }

    void close() {
        removeComponentListener(resizeListener);
        runtime.close();
    }

    private Element buildRoot() {
        return scope -> {
            State<Integer> count = scope.state(0);
            return Ui.column(
                Ui.row(
                    Ui.button("Increment").onClick(() -> count.set(count.get() + 1)),
                    Ui.text(count, value -> "Count: " + value)
                ).style(style -> style.gap(10).alignItems(Align.CENTER)),
                Ui.textField(scope.state("Hello שלום 123 world")).placeholder("Type here to test text input")
                    .style(style -> style.height(28)),
                Ui.custom(CustomPainter.clipped(context -> paintShape(context, count)))
                    .style(style -> style.grow(1).fillHeight().backgroundColor(SURFACE))
            ).style(style -> style.padding(16).gap(12).fill().backgroundColor(BACKGROUND));
        };
    }

    private void paintShape(PaintContext context, State<Integer> count) {
        Graphics2D g = (Graphics2D) context.canvas().unwrap(Graphics2D.class).create();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            UiRect bounds = context.bounds();
            int diameter = Math.min(Math.min(bounds.width(), bounds.height()), 48 + count.get() * 8);
            int x = bounds.left() + (bounds.width() - diameter) / 2;
            int y = bounds.top() + (bounds.height() - diameter) / 2;
            g.setColor(new Color(ACCENT, true));
            g.fill(new Ellipse2D.Double(x, y, diameter, diameter));
        } finally {
            g.dispose();
        }
    }

    private void updatePointer(MouseEvent event) {
        mouseX = event.getX();
        mouseY = event.getY();
    }

    @Override
    protected void paintComponent(Graphics source) {
        super.paintComponent(source);
        Graphics2D g = (Graphics2D) source.create();
        graphics = g;
        try {
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
            runtime.render(this, mouseX, mouseY);
            int cursor = switch (runtime.cursorAt(mouseX, mouseY)) {
                case POINTER, GRAB -> Cursor.HAND_CURSOR;
                case GRABBING -> Cursor.MOVE_CURSOR;
                case TEXT -> Cursor.TEXT_CURSOR;
                case RESIZE_EW -> Cursor.E_RESIZE_CURSOR;
                case RESIZE_NS -> Cursor.N_RESIZE_CURSOR;
                default -> Cursor.DEFAULT_CURSOR;
            };
            if (getCursor().getType() != cursor) setCursor(Cursor.getPredefinedCursor(cursor));
        } finally {
            graphics = null;
            g.dispose();
        }
    }

    @Override
    public <T> T unwrap(Class<T> type) {
        return type == Graphics2D.class ? type.cast(graphics) : null;
    }

    @Override
    public void fillRect(int left, int top, int right, int bottom, int argb) {
        graphics.setColor(new Color(argb, true));
        graphics.fillRect(left, top, right - left, bottom - top);
    }

    @Override
    public void drawText(String text, int x, int y, int argb, boolean shadow) {
        if (text.isEmpty()) return;
        var layout = host.layoutLine(text, host.defaultDirection()).layout();
        float baseline = y + layout.getAscent();
        if (shadow) {
            graphics.setColor(new Color(argb & 0xFF000000, true));
            layout.draw(graphics, x + 1, baseline + 1);
        }
        graphics.setColor(new Color(argb, true));
        layout.draw(graphics, x, baseline);
    }

    @Override
    public void pushClip(int left, int top, int right, int bottom) {
        clipStack.add(graphics.getClip());
        graphics.clipRect(left, top, right - left, bottom - top);
    }

    @Override
    public void popClip() {
        graphics.setClip(clipStack.remove(clipStack.size() - 1));
    }
}
