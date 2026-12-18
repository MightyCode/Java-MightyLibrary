package io.github.mightycode.mightylib.resources.svg;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static io.github.mightycode.mightylib.resources.svg.SVGStyleCascadeTest.read;
import static io.github.mightycode.mightylib.resources.svg.SVGStyleCascadeTest.readFile;
import static org.junit.jupiter.api.Assertions.*;

// What a file uses that is not supported: counted by kind for the one WARNING of the file, the editors' extras silent
class SVGUnsupportedTest {
    @Test
    void unsupportedElementsAttributesAndPropertiesAreCounted() {
        SVGDocument document = read("<text>a</text><text>b</text><filter id='f'/><mask id='m'/>"
                + "<marker id='k'/><image href='a.png'/><pattern id='p'/><switch/><svg/>"
                + "<rect width='1' height='1' filter='url(#f)' onclick='x()' pathLength='10'>"
                + "<animate attributeName='font-size'/></rect>"
                + "<rect width='1' height='1' style='mask: url(#m); marker-end: url(#k); unknown-thing: 1'/>");
        Map<String, Integer> problems = document.problems();
        assertEquals(2, (int) problems.get("element <text>"));
        assertEquals(1, (int) problems.get("element <filter>"));
        assertEquals(1, (int) problems.get("element <mask>"));
        assertEquals(1, (int) problems.get("element <marker>"));
        assertEquals(1, (int) problems.get("element <image>"));
        assertEquals(1, (int) problems.get("element <pattern>"));
        assertEquals(1, (int) problems.get("element <switch>"));
        assertEquals(1, (int) problems.get("element <svg>"));
        // An animation is read; one of an attribute not supported is reported by its attribute
        assertNull(problems.get("element <animate>"));
        assertEquals(1, (int) problems.get("animated attribute font-size"));
        assertEquals(1, (int) problems.get("property filter"));
        assertEquals(1, (int) problems.get("property mask"));
        assertEquals(1, (int) problems.get("property marker-end"));
        assertEquals(1, (int) problems.get("property unknown-thing"));
        assertEquals(1, (int) problems.get("attribute onclick"));
        assertEquals(1, (int) problems.get("attribute pathLength"));
        // The shapes are kept
        assertEquals(2, document.pathCount());
        assertTrue(document.problemSummary().startsWith("element <text> (x2), element <filter>, "),
                document.problemSummary());
        assertEquals("", read("<rect width='1' height='1'/>").problemSummary());
    }

    @Test
    void summaryListsEachKindOnce() {
        SVGProblems problems = new SVGProblems();
        problems.report("element <text>");
        problems.report("property filter");
        problems.report("element <text>");
        assertEquals("element <text> (x2), property filter", problems.summary());
        assertEquals(2, problems.kinds());
    }

    @Test
    void editorsExtrasAreSilent() {
        SVGDocument document = readFile("<?xml version='1.0' encoding='UTF-8' standalone='no'?>"
                + "<svg width='24' height='24' viewBox='0 0 24 24' version='1.1' id='svg1'"
                + " xml:space='preserve' enable-background='new 0 0 24 24'"
                + " xmlns:inkscape='http://www.inkscape.org/namespaces/inkscape'"
                + " xmlns:sodipodi='http://sodipodi.sourceforge.net/DTD/sodipodi-0.dtd'"
                + " xmlns='http://www.w3.org/2000/svg' xmlns:svg='http://www.w3.org/2000/svg'"
                + " xmlns:rdf='http://www.w3.org/1999/02/22-rdf-syntax-ns#'>"
                + "<title>Icon</title><desc>An icon</desc>"
                + "<sodipodi:namedview id='nv' pagecolor='#ffffff' inkscape:zoom='8'/>"
                + "<metadata><rdf:RDF/></metadata>"
                + "<defs id='defs1'/>"
                + "<g inkscape:label='Layer 1' inkscape:groupmode='layer' id='layer1' data-name='x'"
                + " style='font-family:sans-serif;font-variation-settings:normal;display:inline'>"
                + "<path style='fill:#000000;fill-opacity:1;stroke:none;stroke-width:0.264583;"
                + "stroke-linecap:butt;stroke-linejoin:miter;stroke-dasharray:none;stroke-opacity:1;"
                + "paint-order:markers stroke fill;-inkscape-stroke:none;marker:none;mix-blend-mode:normal;"
                + "filter:none;shape-rendering:auto;color-interpolation:sRGB;stop-color:#000000;stop-opacity:1'"
                + " d='M 1,1 H 23 V 23 H 1 Z' id='path1' sodipodi:nodetypes='ccccc'/>"
                + "</g></svg>");
        assertTrue(document.problems().isEmpty(), document.problems().toString());
        assertNotNull(document.find("path1"));
    }
}
