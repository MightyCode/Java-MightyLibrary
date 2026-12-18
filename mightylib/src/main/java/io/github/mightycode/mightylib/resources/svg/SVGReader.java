package io.github.mightycode.mightylib.resources.svg;

import io.github.mightycode.mightylib.resources.ResourceException;

import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

// Reads an SVG file into its resolved tree: the XML into elements (foreign namespaces and the silent elements left
// out, the unsupported ones reported and skipped), then the tree built by SVGTreeBuilder. Malformed XML, a root that
// is not <svg> or a bound exceeded fail the file.
final class SVGReader {
    static final String SVG_NAMESPACE = "http://www.w3.org/2000/svg";
    static final String XLINK_NAMESPACE = "http://www.w3.org/1999/xlink";

    // Bounds of a file, beyond which it fails: protection against a file written to exhaust the memory
    static final int MAX_CHARACTERS = 16 * 1024 * 1024;
    static final int MAX_NODES = 100_000;
    static final long MAX_COORDINATES = 4_000_000;
    static final int MAX_DEPTH = 256;

    // Elements the reader understands
    static final Set<String> ELEMENTS = new HashSet<>(Arrays.asList(
            "svg", "g", "a", "defs", "use", "symbol", "rect", "circle", "ellipse", "line", "polyline", "polygon",
            "path", "style", "linearGradient", "radialGradient", "stop", "clipPath", "animate", "set",
            "animateTransform", "animateMotion", "mpath"));

    // Elements without effect on the drawing, left out without a report
    static final Set<String> SILENT_ELEMENTS = new HashSet<>(Arrays.asList("metadata", "title", "desc"));

    // Attributes of no use to the tree, left out without a report (besides the data-* ones)
    static final Set<String> SILENT_ATTRIBUTES = new HashSet<>(Arrays.asList(
            "version", "baseProfile", "enable-background", "zoomAndPan", "contentScriptType", "contentStyleType",
            "role", "tabindex", "focusable", "lang", "target", "type", "media", "class", "style", "id"));

    private SVGReader() {
    }

    static SVGDocument read(String content) throws ResourceException {
        if (content.length() > MAX_CHARACTERS)
            throw new ResourceException("SVG file larger than " + MAX_CHARACTERS + " characters");
        SVGProblems problems = new SVGProblems();
        SVGElement root = parse(content, problems);
        return new SVGTreeBuilder(root, problems).build();
    }

    static SVGElement parse(String content, SVGProblems problems) throws ResourceException {
        XMLStreamReader reader = null;
        try {
            reader = SVGXml.open(content);
            SVGElement root = null;
            SVGElement current = null;
            // Depth inside a subtree left out, 0 outside
            int skipped = 0;
            while (reader.hasNext()) {
                int event = reader.next();
                if (event == XMLStreamConstants.START_ELEMENT) {
                    if (skipped > 0) {
                        skipped++;
                        continue;
                    }
                    String namespace = reader.getNamespaceURI();
                    String name = reader.getLocalName();
                    boolean svg = namespace == null || namespace.isEmpty() || namespace.equals(SVG_NAMESPACE);
                    if (root == null) {
                        if (!svg || !name.equals("svg"))
                            throw new ResourceException("the root element is <" + name + ">, not <svg>");
                    } else if (!svg || SILENT_ELEMENTS.contains(name)) {
                        skipped = 1;
                        continue;
                    } else if (!ELEMENTS.contains(name) || name.equals("svg")) {
                        problems.report("element <" + name + ">");
                        skipped = 1;
                        continue;
                    }
                    SVGElement element = new SVGElement(name, current);
                    if (element.depth > MAX_DEPTH)
                        throw new ResourceException("SVG elements nested deeper than " + MAX_DEPTH);
                    readAttributes(reader, element);
                    if (current == null)
                        root = element;
                    else
                        current.children.add(element);
                    current = element;
                } else if (event == XMLStreamConstants.END_ELEMENT) {
                    if (skipped > 0)
                        skipped--;
                    else if (current != null)
                        current = current.parent;
                } else if (event == XMLStreamConstants.CHARACTERS || event == XMLStreamConstants.CDATA) {
                    if (skipped == 0 && current != null && current.name.equals("style"))
                        current.appendText(reader.getText());
                } else if (event == XMLStreamConstants.ENTITY_REFERENCE) {
                    problems.report("external entity");
                }
            }
            if (root == null)
                throw new ResourceException("no <svg> element");
            return root;
        } catch (XMLStreamException e) {
            throw new ResourceException("malformed SVG file: " + e.getMessage(), e);
        } finally {
            if (reader != null) {
                try {
                    reader.close();
                } catch (XMLStreamException ignored) {
                    // Nothing held by a reader of a string
                }
            }
        }
    }

    private static void readAttributes(XMLStreamReader reader, SVGElement element) {
        for (int i = 0; i < reader.getAttributeCount(); i++) {
            String namespace = reader.getAttributeNamespace(i);
            String name = reader.getAttributeLocalName(i);
            String value = reader.getAttributeValue(i);
            if (namespace == null || namespace.isEmpty() || namespace.equals(SVG_NAMESPACE))
                element.attributes.put(name, value);
            else if (namespace.equals(XLINK_NAMESPACE) && name.equals("href"))
                element.attributes.put("xlink:href", value);
            // Any other namespace (inkscape:, sodipodi:, xml:space...): of no use to the tree
        }
    }
}
