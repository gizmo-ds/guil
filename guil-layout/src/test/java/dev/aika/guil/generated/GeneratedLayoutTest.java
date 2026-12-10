package dev.aika.guil.generated;

import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;
import com.google.gson.reflect.TypeToken;
import dev.aika.guil.*;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class GeneratedLayoutTest {

    private static final float TOLERANCE = 0.1f;
    private static final List<String> GROUPS = List.of(
        "leaf", "flex", "block", "grid", "blockflex", "blockgrid", "gridflex", "contain"
    );

    static final class TestCase {
        String name;
        boolean useRounding;
        Map<String, String> viewport;
        NodeSpec root;
    }

    static final class NodeSpec {
        Map<String, String> attrs;
        String text;
        ExpectSpec expect;
        List<NodeSpec> children;
    }

    static final class ExpectSpec {
        float x, y, width, height;
        @SerializedName("scroll_width") Float scrollWidth;
        @SerializedName("scroll_height") Float scrollHeight;
        @SerializedName("resolved-columns") String resolvedColumns;
        @SerializedName("resolved-rows") String resolvedRows;
    }

    @TestFactory
    Stream<DynamicTest> generatedSuites() {
        Gson gson = new Gson();
        Type listType = new TypeToken<List<TestCase>>() {}.getType();
        List<DynamicTest> tests = new ArrayList<>();

        for (String group : GROUPS) {
            String path = "/dev/aika/guil/generated/" + group + ".json";
            try (InputStream is = GeneratedLayoutTest.class.getResourceAsStream(path)) {
                assertNotNull(is, "Missing generated test resource: " + path);
                List<TestCase> cases = gson.fromJson(new InputStreamReader(is, StandardCharsets.UTF_8), listType);
                for (TestCase tc : cases) {
                    tests.add(DynamicTest.dynamicTest(group + "::" + tc.name, () -> runCase(tc)));
                }
            } catch (Exception e) {
                throw new RuntimeException("Failed loading " + path, e);
            }
        }
        return tests.stream();
    }

    private static void runCase(TestCase tc) {
        List<Runnable> assertions = new ArrayList<>();
        Node root = buildNode(tc.root, assertions);

        AvailableSpace availW = parseAvailableSpace(tc.viewport.get("width"));
        AvailableSpace availH = parseAvailableSpace(tc.viewport.get("height"));
        LayoutOptions opts = tc.useRounding ? LayoutOptions.DEFAULT : LayoutOptions.UNROUNDED;

        root.computeLayout(availW, availH, opts);
        for (Runnable check : assertions) {
            check.run();
        }
    }

    private static Node buildNode(NodeSpec spec, List<Runnable> assertions) {
        boolean hasChildren = spec.children != null && !spec.children.isEmpty();
        Node node;
        if (!hasChildren && spec.text != null && !spec.text.isEmpty()) {
            boolean vertical = spec.attrs != null
                && spec.attrs.getOrDefault("writing-mode", "").contains("vertical");
            node = Node.leaf(new AhemTextMeasure(spec.text, vertical));
        } else {
            node = Node.leaf();
        }

        if (spec.attrs != null && !spec.attrs.isEmpty()) {
            node.editStyle(b -> applyAttributes(b, spec.attrs));
        }

        if (hasChildren) {
            Node[] childNodes = new Node[spec.children.size()];
            for (int i = 0; i < spec.children.size(); i++) {
                childNodes[i] = buildNode(spec.children.get(i), assertions);
            }
            node.add(childNodes);
        }

        ExpectSpec exp = spec.expect;
        assertions.add(() -> {
            Layout actual = node.layout();
            float x = actual.x();
            float y = actual.y();
            Position position = node.style().position();
            // Taffy serializes out-of-flow positions relative to the containing block.
            for (Node parent = node.parent(); position.isOutOfFlow() && parent != null && parent.parent() != null;
                 parent = parent.parent()) {
                if (position == Position.ABSOLUTE && parent.style().position() != Position.STATIC) break;
                x += parent.layout().x();
                y += parent.layout().y();
            }
            final float fixtureX = x;
            final float fixtureY = y;
            assertTrue(
                Math.abs(fixtureX - exp.x) < TOLERANCE
                    && Math.abs(fixtureY - exp.y) < TOLERANCE
                    && Math.abs(actual.width() - exp.width) < TOLERANCE
                    && Math.abs(actual.height() - exp.height) < TOLERANCE,
                () -> String.format(
                    "Expected [x=%.2f, y=%.2f, w=%.2f, h=%.2f] but got [x=%.2f, y=%.2f, w=%.2f, h=%.2f]",
                    exp.x, exp.y, exp.width, exp.height,
                    fixtureX, fixtureY, actual.width(), actual.height()
                )
            );
            if (exp.scrollWidth != null) {
                assertEquals(exp.scrollWidth, actual.scrollWidth(), TOLERANCE, "scroll_width");
            }
            if (exp.scrollHeight != null) {
                assertEquals(exp.scrollHeight, actual.scrollHeight(), TOLERANCE, "scroll_height");
            }
            if (exp.resolvedColumns != null || exp.resolvedRows != null) {
                DetailedGridInfo grid = node.detailedGridInfo();
                if (exp.resolvedColumns != null) {
                    assertTrackList(exp.resolvedColumns, grid == null ? "none" : grid.gridTemplateColumns(), "resolved-columns");
                }
                if (exp.resolvedRows != null) {
                    assertTrackList(exp.resolvedRows, grid == null ? "none" : grid.gridTemplateRows(), "resolved-rows");
                }
            }
        });
        return node;
    }

    private static void assertTrackList(String expected, String actual, String attribute) {
        List<String> expectedTokens = tokenizeTopLevel(expected);
        List<String> actualTokens = tokenizeTopLevel(actual);
        assertEquals(expectedTokens.size(), actualTokens.size(), () -> attribute + " expected " + expected + " but was " + actual);
        for (int i = 0; i < expectedTokens.size(); i++) {
            String expectedToken = expectedTokens.get(i);
            String actualToken = actualTokens.get(i);
            if (expectedToken.endsWith("px") && actualToken.endsWith("px")) {
                float expectedSize = Float.parseFloat(expectedToken.substring(0, expectedToken.length() - 2));
                float actualSize = Float.parseFloat(actualToken.substring(0, actualToken.length() - 2));
                assertEquals(expectedSize, actualSize, TOLERANCE, attribute + " track token " + i);
            } else {
                assertEquals(expectedToken, actualToken, attribute + " track token " + i);
            }
        }
    }

    private static void applyAttributes(LayoutStyle.Builder b, Map<String, String> attrs) {
        String v;
        if ((v = attrs.get("display")) != null) {
            b.display(switch (v) {
                case "none" -> Display.NONE;
                case "block" -> Display.BLOCK;
                case "flow-root" -> Display.FLOW_ROOT;
                case "grid" -> Display.GRID;
                case "flex" -> Display.FLEX;
                default -> throw new IllegalArgumentException("Unsupported display: " + v);
            });
        }
        if ((v = attrs.get("direction")) != null) {
            b.direction("rtl".equals(v) ? Direction.RTL : Direction.LTR);
        }
        if ((v = attrs.get("box-sizing")) != null) {
            b.boxSizing("content-box".equals(v) ? BoxSizing.CONTENT_BOX : BoxSizing.BORDER_BOX);
        }
        if ((v = attrs.get("overflow-x")) != null) b.overflowX(parseOverflow(v));
        if ((v = attrs.get("contain")) != null) b.contain(Contain.valueOf(v.toUpperCase(java.util.Locale.ROOT)));
        if ((v = attrs.get("overflow-y")) != null) b.overflowY(parseOverflow(v));
        if ((v = attrs.get("scrollbar-width")) != null) b.scrollbarWidth(Float.parseFloat(v));
        if ((v = attrs.get("position")) != null) {
            b.position(switch (v) {
                case "absolute" -> Position.ABSOLUTE;
                case "relative" -> Position.RELATIVE;
                case "static" -> Position.STATIC;
                case "sticky" -> Position.STICKY;
                case "fixed" -> Position.FIXED;
                default -> throw new IllegalArgumentException("Unsupported position: " + v);
            });
        }

        if ((v = attrs.get("width")) != null) b.width(parseLength(v));
        if ((v = attrs.get("height")) != null) b.height(parseLength(v));
        if ((v = attrs.get("min-width")) != null) b.minWidth(parseLength(v));
        if ((v = attrs.get("min-height")) != null) b.minHeight(parseLength(v));
        if ((v = attrs.get("max-width")) != null) b.maxWidth(parseLength(v));
        if ((v = attrs.get("max-height")) != null) b.maxHeight(parseLength(v));
        if ((v = attrs.get("aspect-ratio")) != null) b.aspectRatio(Float.parseFloat(v));

        if ((v = attrs.get("top")) != null) b.top(parseLength(v));
        if ((v = attrs.get("right")) != null) b.right(parseLength(v));
        if ((v = attrs.get("bottom")) != null) b.bottom(parseLength(v));
        if ((v = attrs.get("left")) != null) b.left(parseLength(v));

        if ((v = attrs.get("margin-top")) != null) b.marginTop(parseLength(v));
        if ((v = attrs.get("margin-right")) != null) b.marginRight(parseLength(v));
        if ((v = attrs.get("margin-bottom")) != null) b.marginBottom(parseLength(v));
        if ((v = attrs.get("margin-left")) != null) b.marginLeft(parseLength(v));

        if ((v = attrs.get("padding-top")) != null) b.paddingTop(parseLength(v));
        if ((v = attrs.get("padding-right")) != null) b.paddingRight(parseLength(v));
        if ((v = attrs.get("padding-bottom")) != null) b.paddingBottom(parseLength(v));
        if ((v = attrs.get("padding-left")) != null) b.paddingLeft(parseLength(v));

        if ((v = attrs.get("border-top")) != null) b.borderTop(parseLength(v));
        if ((v = attrs.get("border-right")) != null) b.borderRight(parseLength(v));
        if ((v = attrs.get("border-bottom")) != null) b.borderBottom(parseLength(v));
        if ((v = attrs.get("border-left")) != null) b.borderLeft(parseLength(v));

        if ((v = attrs.get("column-gap")) != null) b.gapX(parseLength(v));
        if ((v = attrs.get("row-gap")) != null) b.gapY(parseLength(v));

        if ((v = attrs.get("align-items")) != null) b.alignItems(parseAlign(v));
        if ((v = attrs.get("align-self")) != null) b.alignSelf(parseAlign(v));
        if ((v = attrs.get("justify-items")) != null) b.justifyItems(parseAlign(v));
        if ((v = attrs.get("justify-self")) != null) b.justifySelf(parseAlign(v));
        if ((v = attrs.get("align-content")) != null) b.alignContent(parseJustify(v));
        if ((v = attrs.get("justify-content")) != null) b.justifyContent(parseJustify(v));

        if ((v = attrs.get("text-align")) != null) {
            b.textAlign(switch (v) {
                case "-webkit-left" -> TextAlign.LEGACY_LEFT;
                case "-webkit-right" -> TextAlign.LEGACY_RIGHT;
                case "-webkit-center" -> TextAlign.LEGACY_CENTER;
                default -> TextAlign.AUTO;
            });
        }

        if ((v = attrs.get("flex-direction")) != null) {
            b.flexDirection(switch (v) {
                case "column" -> FlexDirection.COLUMN;
                case "row-reverse" -> FlexDirection.ROW_REVERSE;
                case "column-reverse" -> FlexDirection.COLUMN_REVERSE;
                default -> FlexDirection.ROW;
            });
        }
        if ((v = attrs.get("flex-wrap")) != null) {
            b.flexWrap(switch (v) {
                case "wrap" -> FlexWrap.WRAP;
                case "wrap-reverse" -> FlexWrap.WRAP_REVERSE;
                case "nowrap" -> FlexWrap.NO_WRAP;
                case "balance" -> FlexWrap.BALANCE;
                case "wrap-reverse balance" -> FlexWrap.BALANCE_REVERSE;
                default -> throw new IllegalArgumentException("Unsupported flex-wrap: " + v);
            });
        }
        if ((v = attrs.get("flex-line-count")) != null) b.flexLineCount(Integer.parseInt(v));
        if ((v = attrs.get("flex-grow")) != null) b.flexGrow(Float.parseFloat(v));
        if ((v = attrs.get("flex-shrink")) != null) b.flexShrink(Float.parseFloat(v));
        if ((v = attrs.get("flex-basis")) != null) b.flexBasis(parseLength(v));

        if ((v = attrs.get("grid-auto-flow")) != null) {
            b.gridAutoFlow(switch (v) {
                case "column" -> GridAutoFlow.COLUMN;
                case "row dense" -> GridAutoFlow.ROW_DENSE;
                case "column dense" -> GridAutoFlow.COLUMN_DENSE;
                default -> GridAutoFlow.ROW;
            });
        }
        if ((v = attrs.get("grid-template-columns")) != null) b.columnTemplate(parseGridTemplate(v));
        if ((v = attrs.get("grid-template-rows")) != null) b.rowTemplate(parseGridTemplate(v));
        if ((v = attrs.get("grid-auto-columns")) != null) b.autoColumns(parseTrackList(v));
        if ((v = attrs.get("grid-auto-rows")) != null) b.autoRows(parseTrackList(v));

        String gcs = attrs.get("grid-column-start");
        String gce = attrs.get("grid-column-end");
        if (gcs != null || gce != null) {
            b.gridColumn(
                gcs != null ? parseGridPlacement(gcs) : GridPlacement.auto(),
                gce != null ? parseGridPlacement(gce) : GridPlacement.auto()
            );
        }
        String grs = attrs.get("grid-row-start");
        String gre = attrs.get("grid-row-end");
        if (grs != null || gre != null) {
            b.gridRow(
                grs != null ? parseGridPlacement(grs) : GridPlacement.auto(),
                gre != null ? parseGridPlacement(gre) : GridPlacement.auto()
            );
        }
    }

    private static AvailableSpace parseAvailableSpace(String v) {
        if (v == null || "max-content".equals(v)) return AvailableSpace.maxContent();
        if ("min-content".equals(v)) return AvailableSpace.minContent();
        v = v.trim();
        if (v.endsWith("px")) v = v.substring(0, v.length() - 2);
        return AvailableSpace.available(Float.parseFloat(v));
    }

    private static Overflow parseOverflow(String v) {
        return switch (v) {
            case "hidden" -> Overflow.HIDDEN;
            case "clip" -> Overflow.CLIP;
            case "scroll" -> Overflow.SCROLL;
            default -> Overflow.VISIBLE;
        };
    }

    private static Length parseLength(String v) {
        v = v.trim();
        switch (v) {
            case "auto" -> {
                return Length.auto();
            }
            case "max-content" -> { return Length.maxContent(); }
            case "min-content" -> { return Length.minContent(); }
            case "fit-content" -> { return Length.fitContent(); }
            case "stretch" -> { return Length.stretch(); }
            case "content" -> { return Length.content(); }
        }
        if (v.startsWith("fit-content(") && v.endsWith(")")) {
            return Length.fitContent(parseLength(v.substring(12, v.length() - 1)));
        }
        if (v.endsWith("%")) return Length.percent(Float.parseFloat(v.substring(0, v.length() - 1)));
        if (v.endsWith("px")) return Length.px(Float.parseFloat(v.substring(0, v.length() - 2)));
        return Length.px(Float.parseFloat(v));
    }

    private static Align parseAlign(String v) {
        v = v.trim();
        if (v.startsWith("safe ")) {
            return switch (v.substring(5).trim()) {
                case "start" -> Align.SAFE_START;
                case "end" -> Align.SAFE_END;
                case "flex-start" -> Align.SAFE_FLEX_START;
                case "flex-end" -> Align.SAFE_FLEX_END;
                case "center" -> Align.SAFE_CENTER;
                case "self-start" -> Align.SAFE_SELF_START;
                case "self-end" -> Align.SAFE_SELF_END;
                default -> throw new IllegalArgumentException("Unknown safe align: " + v);
            };
        }
        if (v.startsWith("unsafe ")) {
            return Align.valueOf("UNSAFE_" + v.substring(7).trim().replace('-', '_').toUpperCase(java.util.Locale.ROOT));
        }
        return switch (v) {
            case "auto", "normal" -> Align.AUTO;
            case "start" -> Align.START;
            case "end" -> Align.END;
            case "flex-start" -> Align.FLEX_START;
            case "flex-end" -> Align.FLEX_END;
            case "self-start" -> Align.SELF_START;
            case "self-end" -> Align.SELF_END;
            case "center" -> Align.CENTER;
            case "baseline" -> Align.BASELINE;
            case "stretch" -> Align.STRETCH;
            default -> throw new IllegalArgumentException("Unknown align: " + v);
        };
    }

    private static Justify parseJustify(String v) {
        v = v.trim();
        if (v.startsWith("safe ")) {
            return switch (v.substring(5).trim()) {
                case "start" -> Justify.SAFE_START;
                case "end" -> Justify.SAFE_END;
                case "flex-start" -> Justify.SAFE_FLEX_START;
                case "flex-end" -> Justify.SAFE_FLEX_END;
                case "center" -> Justify.SAFE_CENTER;
                default -> throw new IllegalArgumentException("Unknown safe justify: " + v);
            };
        }
        if (v.startsWith("unsafe ")) {
            v = v.substring(7).trim();
        }
        return switch (v) {
            case "auto", "normal" -> Justify.AUTO;
            case "start" -> Justify.START;
            case "end" -> Justify.END;
            case "flex-start" -> Justify.FLEX_START;
            case "flex-end" -> Justify.FLEX_END;
            case "center" -> Justify.CENTER;
            case "stretch" -> Justify.STRETCH;
            case "space-between" -> Justify.SPACE_BETWEEN;
            case "space-around" -> Justify.SPACE_AROUND;
            case "space-evenly" -> Justify.SPACE_EVENLY;
            default -> throw new IllegalArgumentException("Unknown justify: " + v);
        };
    }

    /**
     * Parses the grid placement grammar used by the Taffy fixtures: an optional {@code span } prefix,
     * then a numeric line/count, a line name, or a numeric line/count followed by a line name
     * (for example {@code 2}, {@code -1}, {@code span 2}, {@code a}, {@code 1 a}, {@code span 3 mid}).
     */
    private static GridPlacement parseGridPlacement(String v) {
        String value = v.trim();
        if ("auto".equals(value)) {
            return GridPlacement.auto();
        }
        boolean span = value.startsWith("span ");
        if (span) {
            value = value.substring("span ".length()).trim();
        }

        String[] parts = value.split("\\s+");
        String first = parts[0];
        if (parts.length == 1) {
            if (first.matches("[+-]?\\d+")) {
                int number = Integer.parseInt(first);
                return span ? GridPlacement.span(number) : GridPlacement.line(number);
            }
            return span ? GridPlacement.namedSpan(first, 1) : GridPlacement.namedLine(first);
        }
        int number = Integer.parseInt(first);
        String name = parts[1];
        return span ? GridPlacement.namedSpan(name, number) : GridPlacement.namedLine(name, number);
    }

    private static Track[] parseTrackList(String v) {
        List<String> tokens = tokenizeTopLevel(v);
        Track[] tracks = new Track[tokens.size()];
        for (int i = 0; i < tokens.size(); i++) {
            tracks[i] = parseSingleTrack(tokens.get(i));
        }
        return tracks;
    }

    private static GridTemplate parseGridTemplate(String v) {
        List<String> tokens = tokenizeTopLevel(v);
        List<GridTemplate.Entry> entries = new ArrayList<>();
        for (String tok : tokens) {
            if (tok.startsWith("[") && tok.endsWith("]")) {
                String inner = tok.substring(1, tok.length() - 1).trim();
                if (!inner.isEmpty()) {
                    entries.add(GridTemplate.line(inner.split("\\s+")));
                }
            } else if (tok.startsWith("repeat(") && tok.endsWith(")")) {
                String inner = tok.substring(7, tok.length() - 1);
                int comma = inner.indexOf(',');
                String countStr = inner.substring(0, comma).trim();
                String subStr = inner.substring(comma + 1).trim();
                GridTemplate sub = parseGridTemplate(subStr);
                if ("auto-fill".equals(countStr)) {
                    entries.add(GridTemplate.autoFill(sub));
                } else if ("auto-fit".equals(countStr)) {
                    entries.add(GridTemplate.autoFit(sub));
                } else {
                    entries.add(GridTemplate.repeat(Integer.parseInt(countStr), sub));
                }
            } else {
                entries.add(GridTemplate.track(parseSingleTrack(tok)));
            }
        }
        return GridTemplate.of(entries.toArray(GridTemplate.Entry[]::new));
    }

    private static Track parseSingleTrack(String tok) {
        tok = tok.trim();
        switch (tok) {
            case "auto" -> { return Track.auto(); }
            case "min-content" -> { return Track.minContent(); }
            case "max-content" -> { return Track.maxContent(); }
        }
        if (tok.startsWith("fit-content(") && tok.endsWith(")")) {
            return Track.fitContent(parseLength(tok.substring(12, tok.length() - 1)));
        }
        if (tok.startsWith("minmax(") && tok.endsWith(")")) {
            String inner = tok.substring(7, tok.length() - 1);
            int comma = findTopLevelComma(inner);
            Track min = parseSingleTrack(inner.substring(0, comma));
            Track max = parseSingleTrack(inner.substring(comma + 1));
            return Track.minmax(min, max);
        }
        if (tok.endsWith("%")) return Track.percent(Float.parseFloat(tok.substring(0, tok.length() - 1)));
        boolean fractional = tok.endsWith("fr");
        if (fractional || tok.endsWith("px")) {
            float value = Float.parseFloat(tok.substring(0, tok.length() - 2));
            return fractional ? Track.fr(value) : Track.px(value);
        }
        return Track.px(Float.parseFloat(tok));
    }

    private static List<String> tokenizeTopLevel(String s) {
        List<String> tokens = new ArrayList<>();
        int depth = 0;
        boolean inBracket = false;
        StringBuilder cur = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '(') depth++;
            else if (c == ')') depth--;
            else if (c == '[') inBracket = true;
            else if (c == ']') inBracket = false;

            if (Character.isWhitespace(c) && depth == 0 && !inBracket) {
                if (!cur.isEmpty()) {
                    tokens.add(cur.toString());
                    cur.setLength(0);
                }
            } else {
                cur.append(c);
            }
        }
        if (!cur.isEmpty()) {
            tokens.add(cur.toString());
        }
        return tokens;
    }

    private static int findTopLevelComma(String s) {
        int depth = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '(') depth++;
            else if (c == ')') depth--;
            else if (c == ',' && depth == 0) return i;
        }
        throw new IllegalArgumentException("Missing comma in minmax: " + s);
    }
}
