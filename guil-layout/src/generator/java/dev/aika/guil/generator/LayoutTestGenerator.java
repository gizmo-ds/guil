package dev.aika.guil.generator;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.InputStreamReader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Generates GUIL-native JSON layout test suites from the pinned Taffy Git checkout.
 * Exclusions identify a group and scenario (all direction/box-sizing variants) or a single XML fixture.
 * <p>
 * Usage: {@code ./gradlew generateLayoutTests -PtaffyReferenceDir=/path/to/taffy}
 */
public final class LayoutTestGenerator {

    private static final String UPSTREAM_COMMIT = "6d53ad8f1512974d8bdeb9d1a298702388106173";
    private static final List<String> GROUPS = List.of(
        "leaf", "flex", "block", "grid", "blockflex", "blockgrid", "gridflex"
    );
    private static final Map<String, String> EXCLUDED_GROUPS = Map.of(
        "contain", "CSS containment is unsupported",
        "float", "CSS float/clear is out of scope for GUIL"
    );
    private static final List<String> UNASSERTED_ATTRIBUTES = List.of(
        "resolved-columns", "resolved-rows"
    );

    public static void main(String[] args) throws Exception {
        if (args.length < 2) {
            throw new IllegalArgumentException("Expected <taffyReferenceDir> <outputDir>");
        }
        Path taffyDir = Path.of(args[0]);
        Path outputDir = Path.of(args[1]);
        Path xmlRoot = taffyDir.resolve("tests").resolve("xml");
        if (!Files.isDirectory(xmlRoot)) {
            throw new IllegalArgumentException("Not a valid Taffy checkout (missing tests/xml): " + taffyDir);
        }
        Process git = new ProcessBuilder("git", "-C", taffyDir.toString(), "rev-parse", "HEAD")
            .redirectError(ProcessBuilder.Redirect.INHERIT).start();
        String revision = new String(git.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
        if (git.waitFor() != 0 || !UPSTREAM_COMMIT.equals(revision)) {
            throw new IllegalArgumentException("Expected Taffy checkout at " + UPSTREAM_COMMIT + ", found " + revision);
        }

        Files.createDirectories(outputDir);
        Gson gson = new GsonBuilder().disableHtmlEscaping().create();
        Gson prettyGson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
        Map<String, List<String>> exclusions;
        try (var reader = new InputStreamReader(
            LayoutTestGenerator.class.getResourceAsStream("/fixture-exclusions.json"), StandardCharsets.UTF_8
        )) {
            exclusions = gson.fromJson(reader, new TypeToken<Map<String, List<String>>>() {}.getType());
        }
        Map<String, String> reasonsByFixture = new LinkedHashMap<>();
        exclusions.forEach((reason, fixtures) -> fixtures.forEach(fixture -> {
            if (reasonsByFixture.putIfAbsent(fixture, reason) != null) {
                throw new IllegalArgumentException("Duplicate fixture exclusion: " + fixture);
            }
        }));
        var unmatchedExclusions = new HashSet<>(reasonsByFixture.keySet());

        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        dbf.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        DocumentBuilder db = dbf.newDocumentBuilder();

        Map<String, Integer> groupCounts = new LinkedHashMap<>();
        Map<String, Integer> exclusionCounts = new TreeMap<>();
        int totalCases = 0;

        for (String group : GROUPS) {
            Path groupDir = xmlRoot.resolve(group);
            if (!Files.isDirectory(groupDir)) {
                throw new IllegalStateException("Missing XML test group: " + groupDir);
            }
            List<Path> xmlFiles;
            try (var stream = Files.list(groupDir)) {
                xmlFiles = stream
                    .filter(p -> p.toString().endsWith(".xml"))
                    .sorted()
                    .toList();
            }

            List<Map<String, Object>> cases = new ArrayList<>(xmlFiles.size());
            for (Path xmlFile : xmlFiles) {
                Document doc = db.parse(xmlFile.toFile());
                Element test = doc.getDocumentElement();
                String fixture = group + "/" + test.getAttribute("name");
                int suffix = fixture.lastIndexOf("__");
                String scenario = suffix < 0 ? fixture : fixture.substring(0, suffix);
                String exclusion = reasonsByFixture.containsKey(fixture) ? fixture : scenario;
                String reason = reasonsByFixture.get(exclusion);
                if (reason != null) {
                    unmatchedExclusions.remove(exclusion);
                    exclusionCounts.merge(reason, 1, Integer::sum);
                } else {
                    cases.add(convertTest(test));
                }
            }

            Path outFile = outputDir.resolve(group + ".json");
            try (Writer w = Files.newBufferedWriter(outFile, StandardCharsets.UTF_8)) {
                w.write("[\n");
                for (int i = 0; i < cases.size(); i++) {
                    if (i != 0) w.write(",\n");
                    gson.toJson(cases.get(i), w);
                }
                w.write("\n]\n");
            }
            groupCounts.put(group, cases.size());
            totalCases += cases.size();
        }
        if (!unmatchedExclusions.isEmpty()) {
            throw new IllegalStateException("Fixture exclusions did not match any cases: " + unmatchedExclusions);
        }

        Map<String, Integer> excludedGroupCounts = new TreeMap<>();
        for (String group : EXCLUDED_GROUPS.keySet()) {
            try (var stream = Files.list(xmlRoot.resolve(group))) {
                excludedGroupCounts.put(group, (int) stream.filter(p -> p.toString().endsWith(".xml")).count());
            }
        }

        Map<String, Object> manifest = new LinkedHashMap<>();
        manifest.put("command", "./gradlew generateLayoutTests -PtaffyReferenceDir=/path/to/taffy");
        manifest.put("upstreamCommit", UPSTREAM_COMMIT);
        manifest.put("upstreamVersion", "0.16.1 + main");
        manifest.put("totalCases", totalCases);
        manifest.put("groups", groupCounts);

        manifest.put("excludedGroups", new TreeMap<>(EXCLUDED_GROUPS));
        manifest.put("excludedGroupCaseCounts", excludedGroupCounts);
        manifest.put("excludedCaseCountsByReason", exclusionCounts);
        manifest.put("excludedFixturesByReason", exclusions);
        manifest.put("unassertedAttributes", UNASSERTED_ATTRIBUTES);

        try (Writer w = Files.newBufferedWriter(outputDir.resolve("manifest.json"), StandardCharsets.UTF_8)) {
            prettyGson.toJson(manifest, w);
        }

        System.out.println("Generated " + totalCases + " layout test cases across " + GROUPS.size() + " groups into " + outputDir);
    }

    private static Map<String, Object> convertTest(Element root) {
        Map<String, Object> test = new LinkedHashMap<>();
        test.put("name", root.getAttribute("name"));
        String useRoundingAttr = root.getAttribute("use-rounding");
        test.put("useRounding", useRoundingAttr.isEmpty() || Boolean.parseBoolean(useRoundingAttr));

        Element viewport = firstChildElement(root, "viewport");
        Map<String, String> vp = new LinkedHashMap<>();
        vp.put("width", viewport.hasAttribute("width") ? viewport.getAttribute("width") : "max-content");
        vp.put("height", viewport.hasAttribute("height") ? viewport.getAttribute("height") : "max-content");
        test.put("viewport", vp);

        Element input = firstChildElement(root, "input");
        Element expectations = firstChildElement(root, "expectations");
        Element inputRoot = firstElementChild(input);
        Element expectRoot = firstElementChild(expectations);

        test.put("root", convertNode(inputRoot, expectRoot));
        return test;
    }

    private static Map<String, Object> convertNode(Element inputEl, Element expectEl) {
        Map<String, Object> node = new LinkedHashMap<>();

        Map<String, String> attrs = new TreeMap<>();
        NamedNodeMap rawAttrs = inputEl.getAttributes();
        for (int i = 0; i < rawAttrs.getLength(); i++) {
            Node a = rawAttrs.item(i);
            attrs.put(a.getNodeName(), a.getNodeValue());
        }
        if (!attrs.isEmpty()) {
            node.put("attrs", attrs);
        }

        List<Element> inputChildren = childElements(inputEl);
        List<Element> expectChildren = childElements(expectEl);

        if (inputChildren.isEmpty()) {
            String text = extractDirectText(inputEl);
            if (!text.isEmpty()) {
                node.put("text", text);
            }
        }

        Map<String, Object> expect = new LinkedHashMap<>();
        expect.put("x", Float.parseFloat(expectEl.getAttribute("x")));
        expect.put("y", Float.parseFloat(expectEl.getAttribute("y")));
        expect.put("width", Float.parseFloat(expectEl.getAttribute("width")));
        expect.put("height", Float.parseFloat(expectEl.getAttribute("height")));
        if (expectEl.hasAttribute("scroll_width")) {
            expect.put("scroll_width", Float.parseFloat(expectEl.getAttribute("scroll_width")));
        }
        if (expectEl.hasAttribute("scroll_height")) {
            expect.put("scroll_height", Float.parseFloat(expectEl.getAttribute("scroll_height")));
        }
        for (String attribute : UNASSERTED_ATTRIBUTES) {
            if (expectEl.hasAttribute(attribute)) {
                expect.put(attribute, expectEl.getAttribute(attribute));
            }
        }
        node.put("expect", expect);

        if (!inputChildren.isEmpty()) {
            if (inputChildren.size() != expectChildren.size()) {
                throw new IllegalStateException("Input/expectation child count mismatch");
            }
            List<Map<String, Object>> children = new ArrayList<>(inputChildren.size());
            for (int i = 0; i < inputChildren.size(); i++) {
                children.add(convertNode(inputChildren.get(i), expectChildren.get(i)));
            }
            node.put("children", children);
        }

        return node;
    }

    private static Element firstChildElement(Element parent, String tagName) {
        NodeList nl = parent.getChildNodes();
        for (int i = 0; i < nl.getLength(); i++) {
            Node n = nl.item(i);
            if (n instanceof Element el && el.getTagName().equals(tagName)) {
                return el;
            }
        }
        throw new IllegalStateException("Missing element <" + tagName + ">");
    }

    private static Element firstElementChild(Element parent) {
        NodeList nl = parent.getChildNodes();
        for (int i = 0; i < nl.getLength(); i++) {
            if (nl.item(i) instanceof Element el) {
                return el;
            }
        }
        throw new IllegalStateException("Missing element child in <" + parent.getTagName() + ">");
    }

    private static List<Element> childElements(Element parent) {
        NodeList nl = parent.getChildNodes();
        List<Element> out = new ArrayList<>();
        for (int i = 0; i < nl.getLength(); i++) {
            if (nl.item(i) instanceof Element el) {
                out.add(el);
            }
        }
        return out;
    }

    private static String extractDirectText(Element el) {
        StringBuilder sb = new StringBuilder();
        NodeList nl = el.getChildNodes();
        for (int i = 0; i < nl.getLength(); i++) {
            Node n = nl.item(i);
            if (n.getNodeType() == Node.TEXT_NODE || n.getNodeType() == Node.CDATA_SECTION_NODE) {
                sb.append(n.getNodeValue());
            }
        }
        return sb.toString().trim();
    }
}
