package io.github.mightycode.mightylibdemo.main;

import io.github.mightycode.mightylib.main.ProjectVersion;
import io.github.mightycode.mightylib.test.MightyEngineTest;
import io.github.mightycode.mightylib.test.TestEngine;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.File;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The version of the pom reaches the game: META-INF/mightylib/game.properties filtered by mightylib-game-parent
@MightyEngineTest(config = DemoTestConfig.class)
class DemoVersionTest {
    @Test
    void theVersionIsThatOfThePom(TestEngine engine) throws Exception {
        Element project = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(new File("pom.xml"))
                .getDocumentElement();
        // Its own, else the one of its parent
        Element version = child(project, "version");
        if (version == null)
            version = child(child(project, "parent"), "version");
        assertNotNull(version);

        ProjectVersion read = engine.engine().projectVersion();
        assertTrue(read.isKnown());
        assertEquals(version.getTextContent().trim(), read.full());
    }

    private static Element child(Element parent, String name) {
        for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element && node.getNodeName().equals(name))
                return (Element) node;
        }
        return null;
    }
}
