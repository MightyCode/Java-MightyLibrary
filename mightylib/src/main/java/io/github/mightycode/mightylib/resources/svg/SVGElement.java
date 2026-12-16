package io.github.mightycode.mightylib.resources.svg;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// Element of the file as read, before the tree is resolved: its name, its attributes without the foreign namespaces
// (xlink:href kept under that name), its children, the text of a <style>
final class SVGElement {
    final String name;
    final SVGElement parent;
    final int depth;
    final Map<String, String> attributes = new LinkedHashMap<>();
    final List<SVGElement> children = new ArrayList<>();
    private StringBuilder text;
    private String[] classes;

    SVGElement(String name, SVGElement parent) {
        this.name = name;
        this.parent = parent;
        this.depth = parent == null ? 0 : parent.depth + 1;
    }

    String attribute(String key) {
        return attributes.get(key);
    }

    String id() {
        return attributes.get("id");
    }

    // href of SVG 2, else xlink:href
    String href() {
        String href = attributes.get("href");
        return href != null ? href : attributes.get("xlink:href");
    }

    void appendText(String characters) {
        if (text == null)
            text = new StringBuilder();
        text.append(characters);
    }

    String text() {
        return text == null ? "" : text.toString();
    }

    String[] classes() {
        if (classes == null) {
            String value = attributes.get("class");
            classes = value == null || value.trim().isEmpty() ? new String[0] : value.trim().split("\\s+");
        }
        return classes;
    }

    boolean hasClass(String name) {
        for (String c : classes()) {
            if (c.equals(name))
                return true;
        }
        return false;
    }

    // True when this element is other or one of its descendants
    boolean isInside(SVGElement other) {
        for (SVGElement current = this; current != null; current = current.parent) {
            if (current == other)
                return true;
        }
        return false;
    }
}
