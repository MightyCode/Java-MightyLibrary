package io.github.mightycode.mightylib.resources.svg;

import io.github.mightycode.mightylib.resources.ResourceException;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import static io.github.mightycode.mightylib.resources.svg.SVGStyleCascadeTest.read;
import static org.junit.jupiter.api.Assertions.*;

// <defs>, <use> and <symbol>: expanded copies, ids, order, cycles and the bound of the nodes
class SVGReferencesTest {
    private static final float EPSILON = 1e-4f;

    @Test
    void useIsAGroupHoldingACopy() {
        SVGDocument document = read("<defs><rect id='r' class='c' width='2' height='3' transform='scale(2)'/></defs>"
                + "<use id='u' href='#r' x='10' y='20' fill='red'/>"
                + "<use id='v' xlink:href='#r' xmlns:xlink='http://www.w3.org/1999/xlink'/>");
        SVGGroup use = (SVGGroup) document.find("u");
        assertEquals("use", use.element());
        assertEquals(1, use.children().size());
        SVGShape copy = (SVGShape) use.children().get(0);
        assertEquals("rect", copy.element());
        assertEquals("r", copy.id());
        // x and y move the copy; its own transform stays on it
        assertEquals(10, use.transform().m20(), EPSILON);
        assertEquals(20, use.transform().m21(), EPSILON);
        assertEquals(2, copy.transform().m00(), EPSILON);
        // The style of the <use> is inherited by the copy
        assertEquals(0xFF0000FF, copy.style().fill().rgba());
        // Defined in <defs>: neither the original nor the copy is found by its id
        assertNull(document.find("r"));
        assertEquals(1, ((SVGGroup) document.find("v")).children().size());
        assertTrue(document.problems().isEmpty(), document.problems().toString());
    }

    @Test
    void forwardReferencesAndDrawnOriginals() {
        SVGDocument document = read("<use id='u' href='#g'/><g id='g'><circle id='c' r='1'/></g>");
        assertSame(document.find("g"), document.root().children().get(1));
        // The copy is not found, the original is
        SVGGroup copy = (SVGGroup) ((SVGGroup) document.find("u")).children().get(0);
        assertNotSame(document.find("c"), copy.children().get(0));
        assertSame(document.find("c"), ((SVGGroup) document.find("g")).children().get(0));
        assertEquals(6, document.nodeCount());
    }

    @Test
    void symbolFittedToTheUse() {
        SVGDocument document = read("<symbol id='s' viewBox='0 0 10 10'><rect width='10' height='10'/></symbol>"
                + "<use id='u' href='#s' x='5' width='20' height='40'/>");
        SVGGroup use = (SVGGroup) document.find("u");
        SVGGroup symbol = (SVGGroup) use.children().get(0);
        assertEquals("symbol", symbol.element());
        // 10 x 10 into 20 x 40, xMidYMid meet: scale 2, centered vertically
        Vector2f corner = symbol.transform().transformPosition(new Vector2f(10, 10), new Vector2f());
        assertEquals(20, corner.x, EPSILON);
        assertEquals(30, corner.y, EPSILON);
        // A symbol is drawn only through a <use>
        assertEquals(4, document.nodeCount());
    }

    @Test
    void unknownOrUndrawableReferences() {
        SVGDocument document = read("<use id='a' href='#missing'/><use id='b' href='other.svg#x'/>"
                + "<linearGradient id='g'/><use id='c' href='#g'/>");
        assertTrue(((SVGGroup) document.find("a")).children().isEmpty());
        assertEquals(1, (int) document.problems().get("<use> of an unknown or unsupported id"));
        assertEquals(1, (int) document.problems().get("<use> of another file"));
        assertEquals(1, (int) document.problems().get("<use> of a <linearGradient>"));
    }

    @Test
    void cyclesAreRefused() {
        SVGDocument self = read("<use id='u' href='#u'/>");
        assertTrue(((SVGGroup) self.find("u")).children().isEmpty());
        assertEquals(1, (int) self.problems().get("<use> cycle"));

        SVGDocument ancestor = read("<g id='g'><rect width='1' height='1'/><use id='u' href='#g'/></g>");
        assertTrue(((SVGGroup) ancestor.find("u")).children().isEmpty());
        assertEquals(1, (int) ancestor.problems().get("<use> cycle"));

        // Two <use> that show each other's group
        SVGDocument indirect = read("<g id='a'><use href='#b'/></g><g id='b'><use href='#a'/></g>");
        assertTrue(indirect.problems().get("<use> cycle") >= 1);
    }

    @Test
    void duplicateIdsKeepTheFirst() {
        SVGDocument document = read("<rect id='x' width='1' height='1'/><circle id='x' r='1'/>");
        assertEquals("rect", document.find("x").element());
        assertEquals(1, (int) document.problems().get("duplicate id"));
    }

    @Test
    void useBombStoppedByTheBound() {
        // Each level doubles the copies: 2^30 nodes once expanded
        StringBuilder body = new StringBuilder("<defs><rect id='l0' width='1' height='1'/>");
        for (int i = 1; i <= 30; i++)
            body.append("<g id='l").append(i).append("'><use href='#l").append(i - 1).append("'/><use href='#l")
                    .append(i - 1).append("'/></g>");
        body.append("</defs><use href='#l30'/>");
        String content = "<svg xmlns='http://www.w3.org/2000/svg'>" + body + "</svg>";
        ResourceException exception = assertThrows(ResourceException.class, () -> SVGReader.read(content));
        assertTrue(exception.getMessage().contains(String.valueOf(SVGReader.MAX_NODES)), exception.getMessage());
    }

    @Test
    void boundExceededInAClipPathFailsTheFile() {
        StringBuilder body = new StringBuilder("<clipPath id='c'>");
        for (int i = 0; i <= SVGReader.MAX_NODES; i++)
            body.append("<rect/>");
        body.append("</clipPath><rect width='1' height='1' clip-path='url(#c)'/>");
        String content = "<svg xmlns='http://www.w3.org/2000/svg'>" + body + "</svg>";
        ResourceException exception = assertThrows(ResourceException.class, () -> SVGReader.read(content));
        assertTrue(exception.getMessage().contains(String.valueOf(SVGReader.MAX_NODES)), exception.getMessage());
    }

    @Test
    void deepUseChainsStoppedByTheDepth() {
        StringBuilder body = new StringBuilder("<defs><rect id='l0' width='1' height='1'/>");
        for (int i = 1; i <= 400; i++)
            body.append("<use id='l").append(i).append("' href='#l").append(i - 1).append("'/>");
        body.append("</defs><use href='#l400'/>");
        String content = "<svg xmlns='http://www.w3.org/2000/svg'>" + body + "</svg>";
        ResourceException exception = assertThrows(ResourceException.class, () -> SVGReader.read(content));
        assertTrue(exception.getMessage().contains(String.valueOf(SVGReader.MAX_DEPTH)), exception.getMessage());
    }
}
