package dev.aika.guil.generator;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Generates GUIL-native JSON layout test suites from an external Taffy v0.12.2 checkout.
 * Apply the changes to existing Flexbox XML fixtures from Taffy #1189 before generating:
 * {@code git diff --diff-filter=M 887a8474^ 887a8474 -- tests/xml/flex | git apply}
 * <p>
 * Usage: {@code ./gradlew generateLayoutTests -PtaffyReferenceDir=/path/to/taffy}
 */
public final class LayoutTestGenerator {

    private static final String UPSTREAM_COMMIT = "bb351fcc056c93dbb967292acc4242a5d1c46b3c";
    private static final List<String> GROUPS = List.of(
        "leaf", "flex", "block", "grid", "blockflex", "blockgrid", "gridflex"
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

        Files.createDirectories(outputDir);
        Gson gson = new GsonBuilder().disableHtmlEscaping().create();
        Gson prettyGson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        dbf.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        DocumentBuilder db = dbf.newDocumentBuilder();

        Map<String, Integer> groupCounts = new LinkedHashMap<>();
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
                cases.add(convertTest(doc.getDocumentElement()));
            }

            Path outFile = outputDir.resolve(group + ".json");
            try (Writer w = Files.newBufferedWriter(outFile, StandardCharsets.UTF_8)) {
                gson.toJson(cases, w);
            }
            groupCounts.put(group, cases.size());
            totalCases += cases.size();
        }

        Map<String, Object> manifest = new LinkedHashMap<>();
        manifest.put("command", "./gradlew generateLayoutTests -PtaffyReferenceDir=/path/to/taffy");
        manifest.put("upstreamCommit", UPSTREAM_COMMIT);
        manifest.put("upstreamVersion", "0.12.2");
        manifest.put("fixturePatch", "Taffy #1189 (887a8474), changes to existing tests/xml/flex fixtures");
        manifest.put("totalCases", totalCases);
        manifest.put("groups", groupCounts);

        Map<String, String> excluded = new LinkedHashMap<>();
        excluded.put("float", "CSS float/clear layout is out of scope for GUIL");
        excluded.put("serde", "Serialization tests are Rust-specific");
        manifest.put("excludedGroups", excluded);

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

        Map<String, Float> expect = new LinkedHashMap<>();
        expect.put("x", Float.parseFloat(expectEl.getAttribute("x")));
        expect.put("y", Float.parseFloat(expectEl.getAttribute("y")));
        expect.put("width", Float.parseFloat(expectEl.getAttribute("width")));
        expect.put("height", Float.parseFloat(expectEl.getAttribute("height")));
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
