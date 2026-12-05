package io.github.mightycode.mightylib.resources.svg;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import java.io.ByteArrayInputStream;
import java.io.StringReader;

// StAX reader of an SVG file that reads nothing outside of it: the internal DTD subset (entities declared in the file,
// as Illustrator writes them) is read, an external DTD or entity is replaced by an empty text without being fetched.
// The JDK of the platform (newDefaultFactory, never a StAX provider of the class path) keeps its limits on the
// expansion of entities (jdk.xml.* properties).
final class SVGXml {
    private SVGXml() {
    }

    static XMLStreamReader open(String content) throws XMLStreamException {
        XMLInputFactory factory = XMLInputFactory.newDefaultFactory();
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, Boolean.FALSE);
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, Boolean.TRUE);
        factory.setProperty(XMLInputFactory.IS_COALESCING, Boolean.TRUE);
        factory.setProperty(XMLInputFactory.IS_NAMESPACE_AWARE, Boolean.TRUE);
        factory.setXMLResolver((publicId, systemId, baseUri, namespace) -> new ByteArrayInputStream(new byte[0]));
        return factory.createXMLStreamReader(new StringReader(content));
    }
}
