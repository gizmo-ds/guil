package dev.aika.guil.examples.java2d;

import dev.aika.guil.examples.shared.DemoKeys;
import dev.aika.guil.examples.shared.DemoScenes;
import dev.aika.guil.examples.shared.DemoStyles;
import dev.aika.guil.ui.CustomPainter;
import dev.aika.guil.ui.Easing;
import dev.aika.guil.ui.Element;
import dev.aika.guil.ui.KeyModifiers;
import dev.aika.guil.ui.Motion;
import dev.aika.guil.ui.PaintCanvas;
import dev.aika.guil.ui.PaintContext;
import dev.aika.guil.ui.State;
import dev.aika.guil.ui.Switch;
import dev.aika.guil.ui.TextSpan;
import dev.aika.guil.ui.Ui;
import dev.aika.guil.ui.UiKey;
import dev.aika.guil.ui.UiKeyEvent;
import dev.aika.guil.ui.UiRect;
import dev.aika.guil.ui.UiRuntime;

import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.font.TextLayout;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;

/** Draws a GUIL tree into a Swing component and forwards pointer and keyboard input to it. */
final class DemoPanel extends JPanel implements PaintCanvas {
    private final Java2dText host;
    private final Switch lightMode;
    private final Timer nextFrame = new Timer(16, event -> repaint());
    // Plain labels use one font, direction and FontRenderContext for the life of the panel.
    private final Java2dText.Line[] plainLines = new Java2dText.Line[16];
    private int paintedLines;
    private final List<Shape> clipStack = new ArrayList<>();
    private final Ellipse2D.Double circle = new Ellipse2D.Double();
    private final Path2D.Double ring = new Path2D.Double(Path2D.WIND_EVEN_ODD);
    private final ArrayDeque<Graphics2D> transforms = new ArrayDeque<>();
    private final List<OpacityLayer> layers = new ArrayList<>();
    private int layerDepth;
    private AffineTransform viewport;
    private final ComponentAdapter resizeListener;
    final UiRuntime runtime;

    private Graphics2D graphics;
    private double mouseX = Double.NaN;
    private double mouseY = Double.NaN;

    DemoPanel() {
        this(System::nanoTime);
    }

    DemoPanel(LongSupplier clock) {
        this(null, new Java2dText(clock));
    }

    private static Element demo(Switch lightMode) {
        return scope -> {
            State<Integer> count = scope.state(0);
            var light = scope.state(false);
            String greeting = "Hello שלום 123 world";
            var message = scope.state(greeting);
            return Ui.column(
                Ui.row(
                    Ui.column(
                        Ui.button("Increment").onClick(() -> count.set(count.get() + 1)),
                        Ui.button("Reset").onClick(() -> count.set(0))
                    ).addClass("group", "vertical", "round-start"),
                    Ui.text(count, value -> "Count: " + value),
                    lightMode.checked(light)
                ).addClass("controls"),
                Ui.row(
                    Ui.text("Message").addClass("addon"),
                    Ui.textField(message).placeholder("Type here to test text input")
                        .prefix("“").suffix("”").clearable(true).style(s -> s.grow(1)),
                    Ui.button("Restore").onClick(() -> message.set(greeting))
                ).addClass("group", "round-end"),
                Ui.row(
                    Ui.custom(CustomPainter.clipped(context -> paintShape(context, 48 + count.get() * 8.0)))
                        .addClass("preview"),
                    DemoScenes.tree(scope).style(s -> s.widthPercent(45))
                ).style(s -> s.fillWidth().flexBasis(0).grow(1).minHeight(0).gap(12))
            ).addClass("desktop").bindClass("light", light).style(style -> style.fill());
        };
    }

    private static void paintSun(PaintContext context) {
        context.paintDefault();
        UiRect thumb = context.bounds();
        int x = (thumb.left() + thumb.right()) / 2;
        int y = (thumb.top() + thumb.bottom()) / 2;
        PaintCanvas canvas = context.canvas();
        int ink = 0xff172236;
        canvas.fillRect(x - 3, y - 2, x + 3, y + 2, ink);
        canvas.fillRect(x - 2, y - 3, x + 2, y + 3, ink);
        for (int side = -1; side <= 1; side += 2) {
            int ray = side * 6;
            canvas.fillRect(x + ray - 1, y - 1, x + ray + 1, y + 1, ink);
            canvas.fillRect(x - 1, y + ray - 1, x + 1, y + ray + 1, ink);
            int diagonal = side * 4;
            canvas.fillRect(x + diagonal - 1, y - 5, x + diagonal + 1, y - 3, ink);
            canvas.fillRect(x + diagonal - 1, y + 3, x + diagonal + 1, y + 5, ink);
        }
    }

    DemoPanel(Element content) {
        this(content, new Java2dText());
    }

    private DemoPanel(Element content, Java2dText host) {
        this.host = host;
        if (content == null) {
            lightMode = Ui.toggleSwitch("Light mode")
                .checkedLabel("On").uncheckedLabel("Off")
                .partPainter("thumb", DemoPanel::paintSun)
                .thumbMotion(Motion.tween(Duration.ofMillis(160), Easing.EASE_IN_OUT));
            content = demo(lightMode);
        } else {
            lightMode = null;
        }
        nextFrame.setRepeats(false);
        setFocusable(true);
        setFocusTraversalKeysEnabled(false);

        runtime = new UiRuntime(content, host, 800, 500);
        runtime.styleSheet(DemoStyles.SHEET);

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
        addMouseWheelListener(event -> {
            if (runtime.mouseScroll(event.getX(), event.getY(), 0, -event.getPreciseWheelRotation())) repaint();
        });

        addKeyListener(new KeyAdapter() {
            private char highSurrogate;

            @Override
            public void keyPressed(KeyEvent event) { dispatchKey(event, true); }

            @Override
            public void keyReleased(KeyEvent event) { dispatchKey(event, false); }

            private void dispatchKey(KeyEvent event, boolean pressed) {
                int modifiers = (event.isShiftDown() ? KeyModifiers.SHIFT : 0)
                    | (event.isControlDown() ? KeyModifiers.CONTROL : 0)
                    | (event.isAltDown() || event.isAltGraphDown() ? KeyModifiers.ALT : 0)
                    | (event.isMetaDown() ? KeyModifiers.META : 0);
                int code = event.getKeyCode();
                var key = new UiKeyEvent(mapKey(code, event.getKeyLocation()), code, UiKeyEvent.NO_CODE, modifiers, false);
                if (pressed ? runtime.keyDown(key) : runtime.keyUp(key)) {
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

    private static UiKey mapKey(int code, int location) {
        if (code >= KeyEvent.VK_A && code <= KeyEvent.VK_Z) return DemoKeys.LETTERS.get(code - KeyEvent.VK_A);
        if (code >= KeyEvent.VK_0 && code <= KeyEvent.VK_9) return DemoKeys.DIGITS.get(code - KeyEvent.VK_0);
        if (code >= KeyEvent.VK_NUMPAD0 && code <= KeyEvent.VK_NUMPAD9) return DemoKeys.NUMPAD.get(code - KeyEvent.VK_NUMPAD0);
        if (code >= KeyEvent.VK_F1 && code <= KeyEvent.VK_F12) return DemoKeys.FUNCTION_KEYS.get(code - KeyEvent.VK_F1);
        if (code >= KeyEvent.VK_F13 && code <= KeyEvent.VK_F24) return DemoKeys.FUNCTION_KEYS.get(12 + code - KeyEvent.VK_F13);

        boolean right = location == KeyEvent.KEY_LOCATION_RIGHT;
        boolean numpad = location == KeyEvent.KEY_LOCATION_NUMPAD;
        return switch (code) {
            case KeyEvent.VK_TAB -> UiKey.TAB;
            case KeyEvent.VK_ENTER -> numpad ? UiKey.KP_ENTER : UiKey.ENTER;
            case KeyEvent.VK_SPACE -> UiKey.SPACE;
            case KeyEvent.VK_ESCAPE -> UiKey.ESCAPE;
            case KeyEvent.VK_BACK_SPACE -> UiKey.BACKSPACE;
            case KeyEvent.VK_DELETE -> UiKey.DELETE;
            case KeyEvent.VK_INSERT -> UiKey.INSERT;
            case KeyEvent.VK_LEFT, KeyEvent.VK_KP_LEFT -> UiKey.LEFT;
            case KeyEvent.VK_RIGHT, KeyEvent.VK_KP_RIGHT -> UiKey.RIGHT;
            case KeyEvent.VK_UP, KeyEvent.VK_KP_UP -> UiKey.UP;
            case KeyEvent.VK_DOWN, KeyEvent.VK_KP_DOWN -> UiKey.DOWN;
            case KeyEvent.VK_HOME -> UiKey.HOME;
            case KeyEvent.VK_END -> UiKey.END;
            case KeyEvent.VK_PAGE_UP -> UiKey.PAGE_UP;
            case KeyEvent.VK_PAGE_DOWN -> UiKey.PAGE_DOWN;
            case KeyEvent.VK_QUOTE -> UiKey.APOSTROPHE;
            case KeyEvent.VK_COMMA -> UiKey.COMMA;
            case KeyEvent.VK_MINUS -> UiKey.MINUS;
            case KeyEvent.VK_PERIOD -> UiKey.PERIOD;
            case KeyEvent.VK_SLASH -> UiKey.SLASH;
            case KeyEvent.VK_SEMICOLON -> UiKey.SEMICOLON;
            case KeyEvent.VK_EQUALS -> numpad ? UiKey.KP_EQUAL : UiKey.EQUAL;
            case KeyEvent.VK_OPEN_BRACKET -> UiKey.LEFT_BRACKET;
            case KeyEvent.VK_BACK_SLASH -> UiKey.BACKSLASH;
            case KeyEvent.VK_CLOSE_BRACKET -> UiKey.RIGHT_BRACKET;
            case KeyEvent.VK_BACK_QUOTE -> UiKey.GRAVE_ACCENT;
            case KeyEvent.VK_CAPS_LOCK -> UiKey.CAPS_LOCK;
            case KeyEvent.VK_SCROLL_LOCK -> UiKey.SCROLL_LOCK;
            case KeyEvent.VK_NUM_LOCK -> UiKey.NUM_LOCK;
            case KeyEvent.VK_PRINTSCREEN -> UiKey.PRINT_SCREEN;
            case KeyEvent.VK_PAUSE -> UiKey.PAUSE;
            case KeyEvent.VK_DECIMAL, KeyEvent.VK_SEPARATOR -> UiKey.KP_DECIMAL;
            case KeyEvent.VK_DIVIDE -> UiKey.KP_DIVIDE;
            case KeyEvent.VK_MULTIPLY -> UiKey.KP_MULTIPLY;
            case KeyEvent.VK_SUBTRACT -> UiKey.KP_SUBTRACT;
            case KeyEvent.VK_ADD -> UiKey.KP_ADD;
            case KeyEvent.VK_SHIFT -> right ? UiKey.RIGHT_SHIFT : UiKey.LEFT_SHIFT;
            case KeyEvent.VK_CONTROL -> right ? UiKey.RIGHT_CONTROL : UiKey.LEFT_CONTROL;
            case KeyEvent.VK_ALT -> right ? UiKey.RIGHT_ALT : UiKey.LEFT_ALT;
            case KeyEvent.VK_ALT_GRAPH -> UiKey.RIGHT_ALT;
            case KeyEvent.VK_META, KeyEvent.VK_WINDOWS -> right ? UiKey.RIGHT_META : UiKey.LEFT_META;
            case KeyEvent.VK_CONTEXT_MENU -> UiKey.MENU;
            default -> UiKey.UNKNOWN;
        };
    }

    void close() {
        nextFrame.stop();
        removeComponentListener(resizeListener);
        runtime.close();
    }

    private static void paintShape(PaintContext context, double size) {
        UiRect bounds = context.bounds();
        double radius = Math.min(Math.min(bounds.width(), bounds.height()), size) / 2;
        double cx = bounds.left() + bounds.width() / 2.0;
        double cy = bounds.top() + bounds.height() / 2.0;
        context.canvas().fillCircle(cx, cy, radius * .65, context.textColor());
        context.canvas().fillRing(cx, cy, radius * .85, radius, context.textColor());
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
        viewport = g.getTransform();
        try {
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
            runtime.render(this, mouseX, mouseY);
            if (lightMode != null && lightMode.isAnimating()) nextFrame.start();
            else if (nextFrame.isRunning()) nextFrame.stop();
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
            // Don't retain old field contents or labels from a previous viewport.
            for (int i = 0; i < plainLines.length; i++) {
                if ((paintedLines & (1 << i)) == 0) plainLines[i] = null;
            }
            paintedLines = 0;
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
    public void fillRing(double cx, double cy, double inner, double outer, int argb) {
        if (!(inner >= 0 && inner <= outer
                && cx - outer >= Integer.MIN_VALUE && cx + outer <= Integer.MAX_VALUE
                && cy - outer >= Integer.MIN_VALUE && cy + outer <= Integer.MAX_VALUE)) {
            throw new IllegalArgumentException("Invalid radii or circle outside integer canvas range");
        }
        if (inner == outer || (argb >>> 24) == 0) return;

        circle.setFrame(cx - outer, cy - outer, 2 * outer, 2 * outer);
        if (inner > 0) {
            // Even-odd fill leaves the hole untouched, including any content already behind it.
            ring.reset();
            ring.append(circle, false);
            circle.setFrame(cx - inner, cy - inner, 2 * inner, 2 * inner);
            ring.append(circle, false);
        }
        Object antialiasing = graphics.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        try {
            graphics.setColor(new Color(argb, true));
            graphics.fill(inner > 0 ? ring : circle);
        } finally {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, antialiasing);
        }
    }

    @Override
    public void drawText(String text, int x, int y, int argb, boolean shadow) {
        if (text.isEmpty()) return;
        if (text.length() > 64) {
            drawLayout(host.layoutLine(text, host.defaultDirection()).layout(), x, y, argb, shadow);
            return;
        }
        int hash = text.hashCode();
        int slot = (hash ^ (hash >>> 16)) & (plainLines.length - 1);
        Java2dText.Line line = plainLines[slot];
        if (line == null || !line.text().equals(text)) {
            line = host.layoutLine(text, host.defaultDirection());
            plainLines[slot] = line;
        }
        paintedLines |= 1 << slot;
        drawLayout(line.layout(), x, y, argb, shadow);
    }

    @Override
    public void drawSpan(TextSpan span, int x, int y, int fallbackArgb, boolean shadow) {
        if (span.text().isEmpty()) return;
        drawLayout(host.layoutSpan(span), x, y, span.color() != null ? span.color() : fallbackArgb, shadow);
    }

    private void drawLayout(TextLayout layout, int x, int y, int argb, boolean shadow) {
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
        // PaintCanvas clips are already mapped to the viewport by the runtime.
        AffineTransform current = graphics.getTransform();
        graphics.setTransform(viewport);
        graphics.clipRect(left, top, right - left, bottom - top);
        graphics.setTransform(current);
    }

    @Override
    public void popClip() {
        graphics.setClip(clipStack.remove(clipStack.size() - 1));
    }

    @Override public boolean supportsTransforms() { return true; }

    @Override
    public void pushTransform(double translateX, double translateY, double scale, double opacity) {
        transforms.push(graphics);
        graphics = (Graphics2D) graphics.create();
        graphics.translate(translateX, translateY);
        graphics.scale(scale, scale);
        if (opacity != 1) {
            AlphaComposite parent = (AlphaComposite) graphics.getComposite();
            graphics.setComposite(parent.derive((float) (opacity * parent.getAlpha())));
        }
    }

    @Override
    public void popTransform() {
        graphics.dispose();
        graphics = transforms.pop();
    }

    @Override public boolean supportsOpacityLayers() { return true; }

    // Reuse the device-pixel buffer at each nesting depth; never retain a parent Graphics2D across frames.
    private static final class OpacityLayer {
        BufferedImage image;
        Rectangle bounds;
        Graphics2D parent;
        AffineTransform parentViewport;
        float alpha;
    }

    @Override
    public void pushOpacityLayer(double opacity) {
        if (layerDepth == layers.size()) layers.add(new OpacityLayer());
        OpacityLayer layer = layers.get(layerDepth++);
        layer.parent = graphics;
        layer.parentViewport = viewport;
        layer.alpha = (float) opacity;
        Shape clip = graphics.getClip();
        AffineTransform current = graphics.getTransform();
        Rectangle bounds = viewport.createTransformedShape(new Rectangle(getWidth(), getHeight())).getBounds();
        if (clip != null) bounds = bounds.intersection(current.createTransformedShape(clip).getBounds());
        layer.bounds = bounds;
        int width = Math.max(1, bounds.width), height = Math.max(1, bounds.height);
        if (layer.image == null || layer.image.getWidth() < width || layer.image.getHeight() < height) {
            layer.image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB_PRE);
        }
        graphics = layer.image.createGraphics();
        graphics.setComposite(AlphaComposite.Clear);
        graphics.fillRect(0, 0, width, height);
        graphics.setComposite(AlphaComposite.SrcOver);
        graphics.setRenderingHints(layer.parent.getRenderingHints());
        graphics.translate(-bounds.x, -bounds.y);
        viewport = graphics.getTransform();
        viewport.concatenate(layer.parentViewport);
        graphics.transform(current);
        graphics.setClip(clip);
    }

    @Override
    public void popOpacityLayer() {
        graphics.dispose();
        OpacityLayer layer = layers.get(--layerDepth);
        graphics = layer.parent;
        layer.parent = null;
        viewport = layer.parentViewport;
        Rectangle r = layer.bounds;
        if (r.isEmpty()) return;
        Graphics2D target = (Graphics2D) graphics.create();
        try {
            // The offscreen image already includes the full transform, including HiDPI scaling.
            target.setTransform(new AffineTransform());
            target.setComposite(AlphaComposite.SrcOver.derive(layer.alpha));
            target.drawImage(layer.image, r.x, r.y, r.x + r.width, r.y + r.height,
                0, 0, r.width, r.height, null);
        } finally {
            target.dispose();
        }
    }
}
