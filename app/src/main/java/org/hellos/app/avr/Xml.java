// SPDX-License-Identifier: GPL-3.0-or-later
package org.hellos.app.avr;

import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

import java.io.IOException;
import java.io.StringReader;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;

/** Reading and writing the small XML documents of the ACT service. */
final class Xml {

    private Xml() {
    }

    /** Parses a document and checks the name of its root element. */
    static Element root(String document, String rootName) throws AvrException {
        // the device never sends a DTD; refusing one keeps entity tricks out of the parser
        if (document.contains("<!DOCTYPE") || document.contains("<!ENTITY")) {
            throw new AvrException("Unexpected DTD in " + rootName);
        }
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setExpandEntityReferences(false);
            Element root = factory.newDocumentBuilder()
                    .parse(new InputSource(new StringReader(document)))
                    .getDocumentElement();
            if (!rootName.equals(root.getTagName())) {
                throw new AvrException("Expected " + rootName + ", got " + root.getTagName());
            }
            return root;
        } catch (ParserConfigurationException | SAXException | IOException e) {
            throw new AvrException("Invalid " + rootName + ": " + e.getMessage());
        }
    }

    /** The first direct child element with this name (not a deeper one: Center contains Center). */
    static Element child(Element parent, String name) {
        if (parent == null) {
            return null;
        }
        for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element element && name.equals(element.getTagName())) {
                return element;
            }
        }
        return null;
    }

    static String text(Element element) {
        return element == null ? null : element.getTextContent().trim();
    }

    static Integer number(Element element) {
        String text = text(element);
        if (text == null) {
            return null;
        }
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Writes an element as the device sends it: no declaration, no whitespace, no self-closing tags. */
    static void write(Node node, StringBuilder out) {
        if (node instanceof Element element) {
            out.append('<').append(element.getTagName());
            NamedNodeMap attributes = element.getAttributes();
            for (int i = 0; i < attributes.getLength(); i++) {
                Node attribute = attributes.item(i);
                out.append(' ').append(attribute.getNodeName()).append("=\"")
                        .append(ActClient.escape(attribute.getNodeValue()).replace("\"", "&quot;")).append('"');
            }
            out.append('>');
            for (Node child = element.getFirstChild(); child != null; child = child.getNextSibling()) {
                write(child, out);
            }
            out.append("</").append(element.getTagName()).append('>');
        } else if (node.getNodeType() == Node.TEXT_NODE || node.getNodeType() == Node.CDATA_SECTION_NODE) {
            out.append(ActClient.escape(node.getNodeValue()));
        }
    }
}
