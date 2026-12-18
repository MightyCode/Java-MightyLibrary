package io.github.mightycode.mightylib.resources.svg;

import io.github.mightycode.mightylib.graphics.path.VectorPath;
import io.github.mightycode.mightylib.resources.ResourceException;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

// Builds the resolved tree from the elements of a file: ids, style sheets, size and viewBox of the root, gradients
// (href chains), computed styles (presentation attributes < <style> rules < style attribute, !important), the drawn
// tree with the <use> expanded (references forward allowed, cycles refused) and the clip paths it refers to.
final class SVGTreeBuilder implements SVGStyleBuilder.IResolver {
    // Attributes read by the elements themselves (not style properties)
    private static final Set<String> GEOMETRY_ATTRIBUTES = new HashSet<>(Arrays.asList(
            "x", "y", "width", "height", "rx", "ry", "cx", "cy", "r", "fx", "fy", "fr", "x1", "y1", "x2", "y2",
            "points", "d", "viewBox", "preserveAspectRatio", "href", "xlink:href", "gradientUnits",
            "gradientTransform", "spreadMethod", "offset", "clipPathUnits", "transform"));

    // References resolved to nothing: styles computed only for their color, font size or visibility
    private static final SVGStyleBuilder.IResolver NO_REFERENCES = new SVGStyleBuilder.IResolver() {
        @Override
        public SVGPaint paint(SVGStyleBuilder.PaintReference reference) {
            return SVGPaint.NONE;
        }

        @Override
        public SVGClipPath clipPath(String id) {
            return null;
        }
    };

    // A declaration with its place in the cascade: importance, origin, specificity, order
    private static final class Ranked {
        final String property;
        final String value;
        final long rank;

        Ranked(String property, String value, long rank) {
            this.property = property;
            this.value = value;
            this.rank = rank;
        }
    }

    private static final long ORIGIN_ATTRIBUTE = 0;
    private static final long ORIGIN_SHEET = 1;
    private static final long ORIGIN_INLINE = 2;

    private final SVGElement rootElement;
    private final SVGProblems problems;
    private final Map<String, SVGElement> elementsById = new HashMap<>();
    private final List<SVGCss.Rule> rules = new ArrayList<>();

    private float width, height;
    private boolean hasViewBox;
    private final float[] viewBox = new float[4];
    private ESVGAlign align = ESVGAlign.X_MID_Y_MID;
    private boolean slice;

    // Keyed by identity: two elements of equal content are two elements
    private final IdentityHashMap<SVGElement, List<Ranked>> declarations = new IdentityHashMap<>();
    private final Set<SVGElement> styled = Collections.newSetFromMap(new IdentityHashMap<>());
    private final IdentityHashMap<SVGElement, SVGStyle> documentStyles = new IdentityHashMap<>();
    private final IdentityHashMap<SVGElement, Matrix3x2f> transforms = new IdentityHashMap<>();
    private final IdentityHashMap<SVGElement, VectorPath> paths = new IdentityHashMap<>();
    private final IdentityHashMap<SVGElement, Float> pathFontSizes = new IdentityHashMap<>();
    // The basic shape of the path last built for the element (none for a <path>)
    private final IdentityHashMap<SVGElement, SVGBasicShape> basicShapes = new IdentityHashMap<>();
    private final Set<SVGElement> activeUses = Collections.newSetFromMap(new IdentityHashMap<>());

    private final Map<String, SVGGradient> gradientsById = new LinkedHashMap<>();
    // The chain of href of each gradient, its own element first
    private final IdentityHashMap<SVGGradient, List<SVGElement>> gradientChains = new IdentityHashMap<>();
    private final Map<String, SVGClipPath> clipPathCache = new HashMap<>();
    private final Set<String> failedClipPaths = new HashSet<>();
    private final Map<String, SVGClipPath> usedClipPaths = new LinkedHashMap<>();
    private final Map<String, SVGNode> nodesById = new HashMap<>();
    // Nodes built for each element, in the order of the document: the original (drawn where it is) and its copies
    private final IdentityHashMap<SVGElement, List<SVGNode>> nodesByElement = new IdentityHashMap<>();

    private int nodeCount;
    private int pathCount;
    private long coordinateCount;

    SVGTreeBuilder(SVGElement rootElement, SVGProblems problems) {
        this.rootElement = rootElement;
        this.problems = problems;
    }

    SVGDocument build() throws ResourceException {
        collect(rootElement);
        viewport();
        buildGradients(rootElement);
        SVGNode root = node(rootElement, SVGStyle.INITIAL, false, true, 0);
        Map<String, List<SVGNode>> allNodesById = linkCopies();
        List<SVGAnimation> animations = readAnimations();
        return new SVGDocument(width, height, hasViewBox, viewBox, align, slice, (SVGGroup) root, nodesById,
                allNodesById, gradientsById, new ArrayList<>(gradientsById.values()), usedClipPaths,
                new ArrayList<>(usedClipPaths.values()), animations, problems.counts(), pathCount, coordinateCount);
    }

    // ---- Ids and style sheets ----

    private void collect(SVGElement element) {
        String id = element.id();
        if (id != null) {
            if (elementsById.containsKey(id))
                problems.report("duplicate id");
            else
                elementsById.put(id, element);
        }
        if (element.name.equals("style")) {
            String type = element.attribute("type");
            if (type == null || type.trim().isEmpty() || type.trim().equalsIgnoreCase("text/css"))
                rules.addAll(SVGCss.sheet(element.text(), rules.size(), problems));
            else
                problems.report("style sheet of type " + type.trim());
        }
        for (SVGElement child : element.children)
            collect(child);
    }

    // ---- Size of the root ----

    private void viewport() {
        float[] box = SVGValues.numberList(rootElement.attribute("viewBox"));
        if (box != null && box.length == 4 && box[2] > 0 && box[3] > 0) {
            hasViewBox = true;
            System.arraycopy(box, 0, viewBox, 0, 4);
        } else if (rootElement.attribute("viewBox") != null) {
            problems.report("invalid value of viewBox");
        }
        readAspectRatio(rootElement.attribute("preserveAspectRatio"));

        float w = rootLength("width", SVGLength.AXIS_X);
        float h = rootLength("height", SVGLength.AXIS_Y);
        if (hasViewBox) {
            if (Float.isNaN(w) && Float.isNaN(h)) {
                w = viewBox[2];
                h = viewBox[3];
            } else if (Float.isNaN(w)) {
                w = h * viewBox[2] / viewBox[3];
            } else if (Float.isNaN(h)) {
                h = w * viewBox[3] / viewBox[2];
            }
        } else {
            if (Float.isNaN(w) && Float.isNaN(h))
                problems.report("svg without width, height or viewBox");
            if (Float.isNaN(w))
                w = 100;
            if (Float.isNaN(h))
                h = 100;
            viewBox[2] = w;
            viewBox[3] = h;
        }
        width = w;
        height = h;
    }

    // Width or height of the root, NaN when not given (or auto); a percentage of the viewBox
    private float rootLength(String name, int axis) {
        String value = rootElement.attribute(name);
        if (value == null || value.trim().equalsIgnoreCase("auto"))
            return Float.NaN;
        SVGLength length = SVGLength.parse(value);
        if (length == null || !(length.value > 0)) {
            problems.report("invalid value of " + name);
            return Float.NaN;
        }
        if (length.isPercent()) {
            float reference = hasViewBox ? (axis == SVGLength.AXIS_X ? viewBox[2] : viewBox[3]) : 100;
            return length.value / 100f * reference;
        }
        return length.toUser(axis, 100, 100, 16);
    }

    private void readAspectRatio(String value) {
        if (value == null)
            return;
        String[] parts = value.trim().split("\\s+");
        int i = 0;
        if (i < parts.length && parts[i].equals("defer"))
            i++;
        ESVGAlign parsed = i < parts.length ? alignOf(parts[i]) : null;
        if (parsed == null) {
            problems.report("invalid value of preserveAspectRatio");
            return;
        }
        i++;
        boolean parsedSlice = false;
        if (i < parts.length) {
            if (parts[i].equals("slice"))
                parsedSlice = true;
            else if (!parts[i].equals("meet")) {
                problems.report("invalid value of preserveAspectRatio");
                return;
            }
            i++;
        }
        if (i < parts.length) {
            problems.report("invalid value of preserveAspectRatio");
            return;
        }
        align = parsed;
        slice = parsedSlice;
    }

    // Alignment of a symbol, same syntax; null when invalid
    private static ESVGAlign alignOf(String text) {
        switch (text) {
            case "none":
                return ESVGAlign.NONE;
            case "xMinYMin":
                return ESVGAlign.X_MIN_Y_MIN;
            case "xMidYMin":
                return ESVGAlign.X_MID_Y_MIN;
            case "xMaxYMin":
                return ESVGAlign.X_MAX_Y_MIN;
            case "xMinYMid":
                return ESVGAlign.X_MIN_Y_MID;
            case "xMidYMid":
                return ESVGAlign.X_MID_Y_MID;
            case "xMaxYMid":
                return ESVGAlign.X_MAX_Y_MID;
            case "xMinYMax":
                return ESVGAlign.X_MIN_Y_MAX;
            case "xMidYMax":
                return ESVGAlign.X_MID_Y_MAX;
            case "xMaxYMax":
                return ESVGAlign.X_MAX_Y_MAX;
            default:
                return null;
        }
    }

    // ---- Cascade ----

    private List<Ranked> declarationsOf(SVGElement element) {
        List<Ranked> list = declarations.get(element);
        if (list != null)
            return list;
        list = new ArrayList<>();
        long order = 0;
        for (Map.Entry<String, String> attribute : element.attributes.entrySet()) {
            String name = attribute.getKey();
            if (SVGReader.SILENT_ATTRIBUTES.contains(name) || GEOMETRY_ATTRIBUTES.contains(name)
                    || name.startsWith("data-") || name.startsWith("aria-"))
                continue;
            if (SVGStyleBuilder.kind(name) == SVGStyleBuilder.UNKNOWN) {
                problems.report("attribute " + name);
                continue;
            }
            list.add(new Ranked(name, attribute.getValue(), rank(false, ORIGIN_ATTRIBUTE, 0, order++)));
        }
        for (SVGCss.Rule rule : rules) {
            if (!rule.selector.matches(element))
                continue;
            for (SVGCss.Declaration declaration : rule.declarations)
                list.add(new Ranked(declaration.property, declaration.value,
                        rank(declaration.important, ORIGIN_SHEET, rule.selector.specificity, rule.order)));
        }
        String inline = element.attribute("style");
        if (inline != null) {
            for (SVGCss.Declaration declaration : SVGCss.declarations(inline, problems))
                list.add(new Ranked(declaration.property, declaration.value,
                        rank(declaration.important, ORIGIN_INLINE, 0, order++)));
        }
        list.sort(Comparator.comparingLong(ranked -> ranked.rank));
        declarations.put(element, list);
        return list;
    }

    private static long rank(boolean important, long origin, int specificity, long order) {
        return (important ? 1L << 62 : 0) | (origin << 58) | ((long) specificity << 32) | order;
    }

    private SVGStyleBuilder styleBuilder(SVGElement element, SVGStyle parent, boolean clipAllowed) {
        boolean first = styled.add(element);
        SVGStyleBuilder builder = new SVGStyleBuilder(parent, viewBox[2], viewBox[3], problems, first);
        for (Ranked declaration : declarationsOf(element)) {
            if (!clipAllowed && declaration.property.equals("clip-path")) {
                if (first && !declaration.value.trim().equalsIgnoreCase("none"))
                    problems.report("clip-path inside a clipPath");
                continue;
            }
            builder.apply(declaration.property, declaration.value);
        }
        return builder;
    }

    // Style of an element at its place in the file, without its references: for the color of the stops and the
    // visibility of the shapes of a clip path
    private SVGStyle documentStyle(SVGElement element) {
        if (element == null)
            return SVGStyle.INITIAL;
        SVGStyle style = documentStyles.get(element);
        if (style == null) {
            style = styleBuilder(element, documentStyle(element.parent), true).build(NO_REFERENCES);
            documentStyles.put(element, style);
        }
        return style;
    }

    // ---- References ----

    @Override
    public SVGPaint paint(SVGStyleBuilder.PaintReference reference) {
        SVGGradient gradient = gradientsById.get(reference.id);
        if (gradient == null) {
            problems.report("paint of an unknown or unsupported id");
            return reference.fallback != null ? reference.fallback : SVGPaint.NONE;
        }
        if (gradient.stopCount() == 0)
            return SVGPaint.NONE;
        if (gradient.stopCount() == 1) {
            int color = gradient.stopColor(0);
            int alpha = Math.round((color & 0xFF) * gradient.stopOpacity(0));
            return SVGPaint.color((color & 0xFFFFFF00) | alpha);
        }
        return SVGPaint.gradient(gradient, reference.fallback);
    }

    @Override
    public SVGClipPath clipPath(String id) {
        SVGClipPath clipPath = clipPathCache.get(id);
        if (clipPath != null || failedClipPaths.contains(id))
            return clipPath;
        SVGElement element = elementsById.get(id);
        if (element == null || !element.name.equals("clipPath")) {
            problems.report(element == null ? "clip-path of an unknown or unsupported id"
                    : "clip-path of a <" + element.name + ">");
            failedClipPaths.add(id);
            return null;
        }
        // A bound exceeded in the clip path (ResourceException, unchecked) fails the whole file
        clipPath = buildClipPath(id, element);
        clipPathCache.put(id, clipPath);
        return clipPath;
    }

    private SVGClipPath buildClipPath(String id, SVGElement element) throws ResourceException {
        ESVGUnits units = units(element.attribute("clipPathUnits"), ESVGUnits.USER_SPACE_ON_USE, "clipPathUnits");
        // A clip of the clip itself is not read (its shapes: styleBuilder with clipAllowed false)
        for (Ranked declaration : declarationsOf(element)) {
            if (declaration.property.equals("clip-path") && !declaration.value.trim().equalsIgnoreCase("none"))
                problems.report("clip-path on a clipPath");
        }
        SVGStyle parent = documentStyle(element);
        List<SVGShape> shapes = new ArrayList<>();
        for (SVGElement child : element.children) {
            if (isShape(child.name)) {
                SVGStyle style = styleBuilder(child, parent, false).build(NO_REFERENCES);
                if (style.displayed() && style.visible())
                    shapes.add(clipShape(child, style, transform(child)));
            } else if (child.name.equals("use")) {
                SVGElement target = elementsById.get(SVGStyleBuilder.hrefId(child.href()));
                if (target == null || !isShape(target.name)) {
                    problems.report("<use> of something other than a shape inside a clipPath");
                    continue;
                }
                SVGStyle useStyle = styleBuilder(child, parent, false).build(NO_REFERENCES);
                SVGStyle style = styleBuilder(target, useStyle, false).build(NO_REFERENCES);
                if (!useStyle.displayed() || !style.displayed() || !style.visible())
                    continue;
                Matrix3x2f transform = transform(child);
                transform.translate(length(child, "x", SVGLength.AXIS_X, useStyle.fontSize(), 0, false),
                        length(child, "y", SVGLength.AXIS_Y, useStyle.fontSize(), 0, false));
                transform.mul(transform(target));
                shapes.add(clipShape(target, style, transform));
            } else if (!SVGAnimationReader.isAnimation(child.name)) {
                // An animation of the clip path is reported once, with the animations
                problems.report("<" + child.name + "> inside a clipPath");
            }
        }
        return new SVGClipPath(id, units, transform(element), shapes);
    }

    private SVGShape clipShape(SVGElement element, SVGStyle style, Matrix3x2f transform) throws ResourceException {
        countNode();
        VectorPath path = geometry(element, style.fontSize());
        countCoordinates(path);
        return new SVGShape(element.id(), element.name, transform, style, path, basicShapes.get(element));
    }

    // A clip path that cuts nothing: a plain rectangle in the user space of the root that holds the whole viewBox
    // (the frame that Figma puts around every export)
    private boolean cutsNothing(SVGClipPath clipPath, boolean identityChain) {
        if (!identityChain || clipPath.units() != ESVGUnits.USER_SPACE_ON_USE || !isIdentity(clipPath.transform())
                || clipPath.shapes().size() != 1)
            return false;
        SVGShape shape = clipPath.shapes().get(0);
        VectorPath path = shape.path();
        if (!shape.element().equals("rect") || !isIdentity(shape.transform()) || path.commandCount() != 5)
            return false;
        return path.minX() <= viewBox[0] && path.minY() <= viewBox[1]
                && path.maxX() >= viewBox[0] + viewBox[2] && path.maxY() >= viewBox[1] + viewBox[3];
    }

    // ---- Gradients ----

    private void buildGradients(SVGElement element) {
        if (isGradient(element.name) && element.id() != null && elementsById.get(element.id()) == element)
            gradientsById.put(element.id(), gradient(element));
        for (SVGElement child : element.children)
            buildGradients(child);
    }

    private static boolean isGradient(String name) {
        return name.equals("linearGradient") || name.equals("radialGradient");
    }

    private SVGGradient gradient(SVGElement element) {
        // The chain of href: attributes and stops come from the first gradient that has them
        List<SVGElement> chain = new ArrayList<>();
        Set<SVGElement> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        SVGElement current = element;
        while (current != null) {
            chain.add(current);
            visited.add(current);
            String href = current.href();
            if (href == null)
                break;
            String id = SVGStyleBuilder.hrefId(href);
            SVGElement target = id == null ? null : elementsById.get(id);
            if (target == null || !isGradient(target.name)) {
                problems.report("gradient href of an unknown or unsupported id");
                break;
            }
            if (visited.contains(target)) {
                problems.report("gradient href cycle");
                break;
            }
            current = target;
        }

        boolean radial = element.name.equals("radialGradient");
        ESVGUnits units = units(inherited(chain, "gradientUnits"), ESVGUnits.OBJECT_BOUNDING_BOX, "gradientUnits");
        Matrix3x2f transform = new Matrix3x2f();
        String transformText = inherited(chain, "gradientTransform");
        if (transformText != null) {
            Matrix3x2f parsed = SVGValues.transform(transformText);
            if (parsed == null)
                problems.report("invalid value of gradientTransform");
            else
                transform = parsed;
        }
        ESVGSpread spread = ESVGSpread.PAD;
        String spreadText = inherited(chain, "spreadMethod");
        if (spreadText != null) {
            switch (spreadText.trim()) {
                case "pad":
                    break;
                case "reflect":
                    spread = ESVGSpread.REFLECT;
                    break;
                case "repeat":
                    spread = ESVGSpread.REPEAT;
                    break;
                default:
                    problems.report("invalid value of spreadMethod");
                    break;
            }
        }

        float fontSize = documentStyle(element).fontSize();
        float[] geometry;
        if (radial) {
            float cx = gradientLength(chain, "cx", "50%", SVGLength.AXIS_X, units, fontSize);
            float cy = gradientLength(chain, "cy", "50%", SVGLength.AXIS_Y, units, fontSize);
            float r = gradientLength(chain, "r", "50%", SVGLength.AXIS_OTHER, units, fontSize);
            float fx = inherited(chain, "fx") == null ? cx
                    : gradientLength(chain, "fx", "50%", SVGLength.AXIS_X, units, fontSize);
            float fy = inherited(chain, "fy") == null ? cy
                    : gradientLength(chain, "fy", "50%", SVGLength.AXIS_Y, units, fontSize);
            float fr = gradientLength(chain, "fr", "0%", SVGLength.AXIS_OTHER, units, fontSize);
            if (r < 0 || fr < 0) {
                problems.report("radialGradient with a negative radius");
                r = Math.max(0, r);
                fr = Math.max(0, fr);
            }
            geometry = new float[]{cx, cy, r, fx, fy, fr};
        } else {
            geometry = new float[]{
                    gradientLength(chain, "x1", "0%", SVGLength.AXIS_X, units, fontSize),
                    gradientLength(chain, "y1", "0%", SVGLength.AXIS_Y, units, fontSize),
                    gradientLength(chain, "x2", "100%", SVGLength.AXIS_X, units, fontSize),
                    gradientLength(chain, "y2", "0%", SVGLength.AXIS_Y, units, fontSize)};
        }

        SVGElement withStops = null;
        for (SVGElement candidate : chain) {
            if (hasStops(candidate)) {
                withStops = candidate;
                break;
            }
        }
        List<SVGElement> stops = new ArrayList<>();
        if (withStops != null) {
            for (SVGElement child : withStops.children) {
                if (child.name.equals("stop"))
                    stops.add(child);
            }
        }
        float[] offsets = new float[stops.size()];
        int[] colors = new int[stops.size()];
        float[] opacities = new float[stops.size()];
        float previous = 0;
        for (int i = 0; i < stops.size(); i++) {
            SVGElement stop = stops.get(i);
            float offset = stopOffset(stop.attribute("offset"));
            offset = Math.max(previous, Math.max(0, Math.min(1, offset)));
            previous = offset;
            SVGStyleBuilder style = styleBuilder(stop, documentStyle(stop.parent), true);
            offsets[i] = offset;
            colors[i] = style.stopColor();
            opacities[i] = style.stopOpacity();
        }
        SVGGradient gradient = new SVGGradient(element.id(), radial ? ESVGGradientType.RADIAL
                : ESVGGradientType.LINEAR, units, transform, spread, geometry, offsets, colors, opacities);
        gradientChains.put(gradient, chain);
        return gradient;
    }

    private static boolean hasStops(SVGElement gradient) {
        for (SVGElement child : gradient.children) {
            if (child.name.equals("stop"))
                return true;
        }
        return false;
    }

    private static String inherited(List<SVGElement> chain, String attribute) {
        for (SVGElement element : chain) {
            String value = element.attribute(attribute);
            if (value != null)
                return value;
        }
        return null;
    }

    private float gradientLength(List<SVGElement> chain, String attribute, String fallback, int axis, ESVGUnits units,
                                 float fontSize) {
        String text = inherited(chain, attribute);
        SVGLength length = text == null ? null : SVGLength.parse(text);
        if (text != null && length == null)
            problems.report("invalid value of " + attribute);
        if (length == null)
            length = SVGLength.parse(fallback);
        if (units == ESVGUnits.OBJECT_BOUNDING_BOX)
            return length.toFraction();
        return length.toUser(axis, viewBox[2], viewBox[3], fontSize);
    }

    private float stopOffset(String text) {
        if (text == null)
            return 0;
        String trimmed = text.trim();
        float value = trimmed.endsWith("%") ? SVGValues.number(trimmed.substring(0, trimmed.length() - 1)) / 100f
                : SVGValues.number(trimmed);
        if (Float.isNaN(value)) {
            problems.report("invalid value of offset");
            return 0;
        }
        return value;
    }

    private ESVGUnits units(String text, ESVGUnits fallback, String attribute) {
        if (text == null)
            return fallback;
        switch (text.trim()) {
            case "userSpaceOnUse":
                return ESVGUnits.USER_SPACE_ON_USE;
            case "objectBoundingBox":
                return ESVGUnits.OBJECT_BOUNDING_BOX;
            default:
                problems.report("invalid value of " + attribute);
                return fallback;
        }
    }

    // ---- Drawn tree ----

    private static boolean isShape(String name) {
        switch (name) {
            case "rect":
            case "circle":
            case "ellipse":
            case "line":
            case "polyline":
            case "polygon":
            case "path":
                return true;
            default:
                return false;
        }
    }

    // The node of an element, null for an element that is not drawn where it is (defs, gradients, symbol...)
    private SVGNode node(SVGElement element, SVGStyle parentStyle, boolean copy, boolean identityChain, int depth)
            throws ResourceException {
        if (depth > SVGReader.MAX_DEPTH)
            throw new ResourceException("SVG elements nested deeper than " + SVGReader.MAX_DEPTH
                    + " (through <use>)");
        String name = element.name;
        boolean group = name.equals("svg") || name.equals("g") || name.equals("a");
        boolean use = name.equals("use");
        if (!group && !use && !isShape(name))
            return null;

        SVGStyle style = styleBuilder(element, parentStyle, true).build(this);
        Matrix3x2f transform = transform(element);
        if (use)
            transform.translate(length(element, "x", SVGLength.AXIS_X, style.fontSize(), 0, false),
                    length(element, "y", SVGLength.AXIS_Y, style.fontSize(), 0, false));
        boolean chain = identityChain && isIdentity(transform);
        SVGClipPath clipPath = style.clipPath();
        if (clipPath != null) {
            if (cutsNothing(clipPath, chain))
                style = style.withoutClipPath();
            else
                usedClipPaths.putIfAbsent(clipPath.id(), clipPath);
        }
        countNode();

        SVGNode node;
        if (group) {
            List<SVGNode> children = new ArrayList<>();
            for (SVGElement child : element.children) {
                SVGNode childNode = node(child, style, copy, chain, depth + 1);
                if (childNode != null)
                    children.add(childNode);
            }
            node = new SVGGroup(element.id(), name, transform, style, children);
        } else if (use) {
            node = new SVGGroup(element.id(), name, transform, style, useContent(element, style, chain, depth));
        } else {
            VectorPath path = geometry(element, style.fontSize());
            countCoordinates(path);
            pathCount++;
            node = new SVGShape(element.id(), name, transform, style, path, basicShapes.get(element));
        }
        built(element, node, copy);
        return node;
    }

    // A node built for an element: found by its id when it is the original of the element that holds the id
    private void built(SVGElement element, SVGNode node, boolean copy) {
        if (copy)
            node.markCopy();
        else if (element.id() != null && elementsById.get(element.id()) == element)
            nodesById.put(element.id(), node);
        nodesByElement.computeIfAbsent(element, key -> new ArrayList<>(1)).add(node);
    }

    // Each copy linked to the original of its element (forward references included, once the whole tree is built);
    // the nodes of each id: those of the element that holds it
    private Map<String, List<SVGNode>> linkCopies() {
        for (List<SVGNode> nodes : nodesByElement.values()) {
            SVGNode original = null;
            for (SVGNode node : nodes)
                if (!node.isCopy())
                    original = node;
            if (original != null)
                for (SVGNode node : nodes)
                    if (node.isCopy())
                        node.setOriginal(original);
        }
        Map<String, List<SVGNode>> allNodesById = new HashMap<>();
        for (Map.Entry<String, SVGElement> entry : elementsById.entrySet()) {
            List<SVGNode> nodes = nodesByElement.get(entry.getValue());
            if (nodes != null)
                allNodesById.put(entry.getKey(), Collections.unmodifiableList(nodes));
        }
        return allNodesById;
    }

    // The copy shown by a <use>: none when its reference is unknown, not drawable or a cycle
    private List<SVGNode> useContent(SVGElement use, SVGStyle style, boolean chain, int depth)
            throws ResourceException {
        List<SVGNode> content = new ArrayList<>();
        String href = use.href();
        String id = SVGStyleBuilder.hrefId(href);
        SVGElement target = id == null ? null : elementsById.get(id);
        if (target == null) {
            problems.report(href != null && id == null ? "<use> of another file" : "<use> of an unknown or unsupported id");
            return content;
        }
        if (use.isInside(target) || activeUses.contains(use)) {
            problems.report("<use> cycle");
            return content;
        }
        activeUses.add(use);
        try {
            SVGNode copy;
            if (target.name.equals("symbol")) {
                copy = symbol(target, use, style, chain, depth + 1);
            } else if (target.name.equals("svg")) {
                problems.report("<use> of an <svg>");
                copy = null;
            } else {
                copy = node(target, style, true, chain, depth + 1);
                if (copy == null)
                    problems.report("<use> of a <" + target.name + ">");
            }
            if (copy != null)
                content.add(copy);
        } finally {
            activeUses.remove(use);
        }
        return content;
    }

    // A <symbol> shown by a <use>: its viewBox fitted to the width and height of the <use> (100% when not given)
    private SVGNode symbol(SVGElement symbol, SVGElement use, SVGStyle useStyle, boolean identityChain, int depth)
            throws ResourceException {
        SVGStyle style = styleBuilder(symbol, useStyle, true).build(this);
        Matrix3x2f transform = new Matrix3x2f();
        float[] box = SVGValues.numberList(symbol.attribute("viewBox"));
        if (box != null && box.length == 4 && box[2] > 0 && box[3] > 0) {
            float useWidth = length(use, "width", SVGLength.AXIS_X, useStyle.fontSize(), viewBox[2], false);
            float useHeight = length(use, "height", SVGLength.AXIS_Y, useStyle.fontSize(), viewBox[3], false);
            ESVGAlign symbolAlign = ESVGAlign.X_MID_Y_MID;
            boolean symbolSlice = false;
            String ratio = symbol.attribute("preserveAspectRatio");
            if (ratio != null) {
                String[] parts = ratio.trim().split("\\s+");
                int i = parts.length > 0 && parts[0].equals("defer") ? 1 : 0;
                ESVGAlign parsed = i < parts.length ? alignOf(parts[i]) : null;
                if (parsed == null) {
                    problems.report("invalid value of preserveAspectRatio");
                } else {
                    symbolAlign = parsed;
                    symbolSlice = i + 1 < parts.length && parts[i + 1].equals("slice");
                }
            }
            SVGDocument.viewBoxTransform(box[0], box[1], box[2], box[3], symbolAlign, symbolSlice, useWidth,
                    useHeight, transform);
        } else if (symbol.attribute("viewBox") != null) {
            problems.report("invalid value of viewBox");
        }
        boolean chain = identityChain && isIdentity(transform);
        countNode();
        List<SVGNode> children = new ArrayList<>();
        for (SVGElement child : symbol.children) {
            SVGNode childNode = node(child, style, true, chain, depth + 1);
            if (childNode != null)
                children.add(childNode);
        }
        SVGGroup node = new SVGGroup(symbol.id(), "symbol", transform, style, children);
        built(symbol, node, true);
        return node;
    }

    // ---- Animations ----

    /*
     * The animations of the file, in the order of the document, once the tree is built: each one read for the nodes
     * of its target element (its href, else its parent: the original and the copies made by <use>), counted in the
     * bounds for each of them; then the sync bases (id.begin, id.end) linked to the animation of their id
     */
    private List<SVGAnimation> readAnimations() throws ResourceException {
        List<SVGAnimation> animations = new ArrayList<>();
        Map<String, SVGAnimation> animationsById = new HashMap<>();
        SVGAnimationReader reader = new SVGAnimationReader(problems, viewBox[2], viewBox[3], this::shapePath);
        collectAnimations(rootElement, reader, animations, animationsById);
        for (SVGAnimation animation : animations) {
            link(animation.timing().begins(), animationsById);
            link(animation.timing().ends(), animationsById);
            for (SVGNode node : animation.targets())
                node.publishAnimations();
        }
        return animations;
    }

    private void collectAnimations(SVGElement element, SVGAnimationReader reader, List<SVGAnimation> animations,
                                   Map<String, SVGAnimation> animationsById) throws ResourceException {
        if (!SVGAnimationReader.isAnimation(element.name)) {
            for (SVGElement child : element.children)
                collectAnimations(child, reader, animations, animationsById);
            return;
        }
        ESVGAnimatedAttribute attribute = reader.attribute(element);
        if (attribute == null)
            return;
        SVGElement target = element.parent;
        if (element.href() != null) {
            String id = SVGStyleBuilder.hrefId(element.href());
            target = id == null ? null : elementsById.get(id);
            if (target == null) {
                problems.report("animation of an unknown id");
                return;
            }
        }
        String name = element.name.equals("animateMotion") ? "motion" : element.attribute("attributeName").trim();
        SVGElement gradientElement = isGradient(target.name) ? target
                : target.name.equals("stop") && target.parent != null && isGradient(target.parent.name)
                ? target.parent : null;
        if (gradientElement != null) {
            collectGradientAnimation(element, target, gradientElement, attribute, name, reader, animations,
                    animationsById);
            return;
        }
        List<SVGNode> nodes = nodesByElement.get(target);
        if (nodes == null || nodes.isEmpty()) {
            problems.report("animation of an element not drawn");
            return;
        }
        if (!animatesNode(attribute, name, target, nodes.get(0))) {
            problems.report("animated attribute " + name);
            return;
        }
        SVGAnimation animation = reader.read(element, attribute, nodes.get(0).style(), false,
                target.name.equals("polygon"));
        if (animation == null)
            return;
        for (int i = 0; i < nodes.size(); i++)
            countNode();
        coordinateCount += animation.coordinateCount();
        if (coordinateCount > SVGReader.MAX_COORDINATES)
            throw new ResourceException("SVG file of more than " + SVGReader.MAX_COORDINATES + " path coordinates");
        animation.setTargets(nodes, animations.size());
        animations.add(animation);
        for (SVGNode node : nodes)
            node.addAnimation(animation);
        String id = element.id();
        if (id != null && elementsById.get(id) == element)
            animationsById.put(id, animation);
    }

    // True when the attribute is one of the element of the node: a length of its basic shape, its path or points
    private static boolean animatesNode(ESVGAnimatedAttribute attribute, String name, SVGElement target, SVGNode node) {
        if (attribute == ESVGAnimatedAttribute.GRADIENT_TRANSFORM || attribute.ofStop())
            return false;
        if (attribute == ESVGAnimatedAttribute.PATH)
            return name.equals("d") ? target.name.equals("path")
                    : target.name.equals("polyline") || target.name.equals("polygon");
        if (!attribute.geometry())
            return true;
        SVGBasicShape shape = node instanceof SVGShape ? ((SVGShape) node).basicShape() : null;
        return shape != null && shape.has(attribute);
    }

    /*
     * An animation of a gradient (its lengths, its gradientTransform) or of one of its stops (color, opacity,
     * offset): it changes the gradient of the element and those that take the attribute, or their stops, from it
     * through href (no gradient before it in their chain declares it)
     */
    private void collectGradientAnimation(SVGElement element, SVGElement target, SVGElement gradientElement,
                                          ESVGAnimatedAttribute attribute, String name, SVGAnimationReader reader,
                                          List<SVGAnimation> animations, Map<String, SVGAnimation> animationsById)
            throws ResourceException {
        boolean ofStop = target != gradientElement;
        boolean linear = attribute == ESVGAnimatedAttribute.X1 || attribute == ESVGAnimatedAttribute.Y1
                || attribute == ESVGAnimatedAttribute.X2 || attribute == ESVGAnimatedAttribute.Y2;
        boolean radial = attribute == ESVGAnimatedAttribute.CX || attribute == ESVGAnimatedAttribute.CY
                || attribute == ESVGAnimatedAttribute.R || attribute == ESVGAnimatedAttribute.FX
                || attribute == ESVGAnimatedAttribute.FY;
        if (ofStop ? !attribute.ofStop()
                : !(linear || radial || attribute == ESVGAnimatedAttribute.GRADIENT_TRANSFORM)) {
            problems.report("animated attribute " + name);
            return;
        }
        int stop = -1;
        if (ofStop) {
            for (SVGElement child : gradientElement.children) {
                if (child.name.equals("stop"))
                    stop++;
                if (child == target)
                    break;
            }
        }
        List<SVGGradient> gradients = new ArrayList<>();
        SVGGradient own = null;
        for (Map.Entry<String, SVGGradient> entry : gradientsById.entrySet()) {
            SVGGradient gradient = entry.getValue();
            List<SVGElement> chain = gradientChains.get(gradient);
            if ((linear && gradient.type() != ESVGGradientType.LINEAR)
                    || (radial && gradient.type() != ESVGGradientType.RADIAL))
                continue;
            boolean reached = false;
            for (SVGElement link : chain) {
                if (link == gradientElement) {
                    reached = true;
                    break;
                }
                if (ofStop ? hasStops(link) : link.attribute(name) != null)
                    break;
            }
            if (!reached || (ofStop && stop >= gradient.stopCount()))
                continue;
            if (chain.get(0) == gradientElement)
                own = gradient;
            gradients.add(gradient);
        }
        if (gradients.isEmpty()) {
            problems.report("animation of an element not drawn");
            return;
        }
        // Lengths are read once, in the units of the gradient of the element: those in other units are left out
        if (linear || radial) {
            ESVGUnits units = (own != null ? own : gradients.get(0)).units();
            int before = gradients.size();
            gradients.removeIf(gradient -> gradient.units() != units);
            if (gradients.size() != before)
                problems.report("animation of a gradient taken through href in other units");
        }
        SVGAnimation animation = reader.read(element, attribute, documentStyle(target),
                gradients.get(0).units() == ESVGUnits.OBJECT_BOUNDING_BOX, false);
        if (animation == null)
            return;
        countNode();
        coordinateCount += animation.coordinateCount();
        if (coordinateCount > SVGReader.MAX_COORDINATES)
            throw new ResourceException("SVG file of more than " + SVGReader.MAX_COORDINATES + " path coordinates");
        animation.setGradientTargets(gradients, stop, animations.size());
        animations.add(animation);
        String id = element.id();
        if (id != null && elementsById.get(id) == element)
            animationsById.put(id, animation);
    }

    private void link(List<SVGTimeCondition> conditions, Map<String, SVGAnimation> animationsById) {
        for (SVGTimeCondition condition : conditions) {
            if (condition.base() != ESVGTimeBase.BEGIN_OF && condition.base() != ESVGTimeBase.END_OF)
                continue;
            SVGAnimation reference = animationsById.get(condition.id());
            if (reference == null)
                problems.report("time of an unknown animation");
            else
                condition.setReference(reference);
        }
    }

    // The path of the shape with this id (<mpath>), null when it is not a shape
    private VectorPath shapePath(String id) {
        SVGElement element = elementsById.get(id);
        if (element == null || !isShape(element.name))
            return null;
        return geometry(element, documentStyle(element).fontSize());
    }

    // ---- Geometry ----

    // The path of a shape, shared by the copies of the element at the same font size
    private VectorPath geometry(SVGElement element, float fontSize) {
        VectorPath cached = paths.get(element);
        if (cached != null && pathFontSizes.get(element) == fontSize)
            return cached;
        VectorPath path = buildGeometry(element, fontSize);
        paths.put(element, path);
        pathFontSizes.put(element, fontSize);
        return path;
    }

    private VectorPath buildGeometry(SVGElement element, float fontSize) {
        float[] values = SVGBasicShape.noValues();
        switch (element.name) {
            case "rect": {
                float x = geometryLength(element, ESVGAnimatedAttribute.X, "x", SVGLength.AXIS_X, fontSize, 0, values);
                float y = geometryLength(element, ESVGAnimatedAttribute.Y, "y", SVGLength.AXIS_Y, fontSize, 0, values);
                float width = geometryLength(element, ESVGAnimatedAttribute.WIDTH, "width", SVGLength.AXIS_X,
                        fontSize, 0, values);
                float height = geometryLength(element, ESVGAnimatedAttribute.HEIGHT, "height", SVGLength.AXIS_Y,
                        fontSize, 0, values);
                float rx = geometryLength(element, ESVGAnimatedAttribute.RX, "rx", SVGLength.AXIS_X, fontSize,
                        Float.NaN, values);
                float ry = geometryLength(element, ESVGAnimatedAttribute.RY, "ry", SVGLength.AXIS_Y, fontSize,
                        Float.NaN, values);
                basicShapes.put(element, new SVGBasicShape(ESVGBasicShape.RECT, values));
                return SVGBasicShapes.rect(x, y, width, height, rx, ry, problems);
            }
            case "circle": {
                float cx = geometryLength(element, ESVGAnimatedAttribute.CX, "cx", SVGLength.AXIS_X, fontSize, 0,
                        values);
                float cy = geometryLength(element, ESVGAnimatedAttribute.CY, "cy", SVGLength.AXIS_Y, fontSize, 0,
                        values);
                float r = geometryLength(element, ESVGAnimatedAttribute.R, "r", SVGLength.AXIS_OTHER, fontSize, 0,
                        values);
                basicShapes.put(element, new SVGBasicShape(ESVGBasicShape.CIRCLE, values));
                return SVGBasicShapes.circle(cx, cy, r, problems);
            }
            case "ellipse": {
                float cx = geometryLength(element, ESVGAnimatedAttribute.CX, "cx", SVGLength.AXIS_X, fontSize, 0,
                        values);
                float cy = geometryLength(element, ESVGAnimatedAttribute.CY, "cy", SVGLength.AXIS_Y, fontSize, 0,
                        values);
                float rx = geometryLength(element, ESVGAnimatedAttribute.RX, "rx", SVGLength.AXIS_X, fontSize,
                        Float.NaN, values);
                float ry = geometryLength(element, ESVGAnimatedAttribute.RY, "ry", SVGLength.AXIS_Y, fontSize,
                        Float.NaN, values);
                basicShapes.put(element, new SVGBasicShape(ESVGBasicShape.ELLIPSE, values));
                return SVGBasicShapes.ellipse(cx, cy, rx, ry, problems);
            }
            case "line": {
                float x1 = geometryLength(element, ESVGAnimatedAttribute.X1, "x1", SVGLength.AXIS_X, fontSize, 0,
                        values);
                float y1 = geometryLength(element, ESVGAnimatedAttribute.Y1, "y1", SVGLength.AXIS_Y, fontSize, 0,
                        values);
                float x2 = geometryLength(element, ESVGAnimatedAttribute.X2, "x2", SVGLength.AXIS_X, fontSize, 0,
                        values);
                float y2 = geometryLength(element, ESVGAnimatedAttribute.Y2, "y2", SVGLength.AXIS_Y, fontSize, 0,
                        values);
                basicShapes.put(element, new SVGBasicShape(ESVGBasicShape.LINE, values));
                return SVGBasicShapes.line(x1, y1, x2, y2);
            }
            case "polyline":
                basicShapes.put(element, new SVGBasicShape(ESVGBasicShape.POLYLINE, values));
                return SVGBasicShapes.points(element.attribute("points"), false, problems);
            case "polygon":
                basicShapes.put(element, new SVGBasicShape(ESVGBasicShape.POLYGON, values));
                return SVGBasicShapes.points(element.attribute("points"), true, problems);
            default: {
                VectorPath.Builder builder = new VectorPath.Builder();
                if (!SVGPathParser.parse(element.attribute("d"), builder))
                    problems.report("error in path data");
                return builder.build();
            }
        }
    }

    // A length of a basic shape (NaN fallback: auto allowed), kept in the values of its SVGBasicShape
    private float geometryLength(SVGElement element, ESVGAnimatedAttribute attribute, String name, int axis,
                                 float fontSize, float fallback, float[] values) {
        float value = length(element, name, axis, fontSize, fallback, Float.isNaN(fallback));
        values[attribute.geometryIndex()] = value;
        return value;
    }

    // A length attribute in user units: fallback when missing (or "auto" if allowed), reported when invalid
    private float length(SVGElement element, String attribute, int axis, float fontSize, float fallback,
                         boolean auto) {
        String text = element.attribute(attribute);
        if (text == null)
            return fallback;
        if (auto && text.trim().equalsIgnoreCase("auto"))
            return Float.NaN;
        SVGLength length = SVGLength.parse(text);
        if (length == null) {
            problems.report("invalid value of " + attribute);
            return fallback;
        }
        return length.toUser(axis, viewBox[2], viewBox[3], fontSize);
    }

    // A copy of the transform of the element (identity when none or invalid)
    private Matrix3x2f transform(SVGElement element) {
        Matrix3x2f cached = transforms.get(element);
        if (cached == null) {
            String text = element.attribute("transform");
            cached = text == null ? new Matrix3x2f() : SVGValues.transform(text);
            if (cached == null) {
                problems.report("invalid value of transform");
                cached = new Matrix3x2f();
            }
            transforms.put(element, cached);
        }
        return new Matrix3x2f(cached);
    }

    static boolean isIdentity(Matrix3x2fc matrix) {
        return matrix.m00() == 1 && matrix.m01() == 0 && matrix.m10() == 0 && matrix.m11() == 1
                && matrix.m20() == 0 && matrix.m21() == 0;
    }

    // ---- Bounds ----

    private void countNode() throws ResourceException {
        if (++nodeCount > SVGReader.MAX_NODES)
            throw new ResourceException("SVG file of more than " + SVGReader.MAX_NODES + " nodes once its <use> expanded");
    }

    private void countCoordinates(VectorPath path) throws ResourceException {
        coordinateCount += path.coordinateCount();
        if (coordinateCount > SVGReader.MAX_COORDINATES)
            throw new ResourceException("SVG file of more than " + SVGReader.MAX_COORDINATES + " path coordinates");
    }
}
