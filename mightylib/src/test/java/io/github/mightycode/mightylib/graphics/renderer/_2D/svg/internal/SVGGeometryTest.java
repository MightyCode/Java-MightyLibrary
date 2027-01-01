package io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal;

import io.github.mightycode.mightylib.graphics.path.PathCrop;
import io.github.mightycode.mightylib.graphics.path.PathDetail;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.internal.StrokeOutline;
import io.github.mightycode.mightylib.resources.svg.ESVGPaintType;
import io.github.mightycode.mightylib.resources.svg.SVGDocument;
import io.github.mightycode.mightylib.resources.svg.SVGNode;
import io.github.mightycode.mightylib.resources.svg.SVGTestAccess;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.concurrent.CopyOnWriteArrayList;

import static io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometry.KIND_FILL;
import static io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometry.KIND_FRINGE;
import static io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometry.KIND_STROKE;
import static io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometry.KIND_STROKE_FILL;
import static io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometry.KIND_STROKE_FRINGE;
import static io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometry.PART_ELEMENT;
import static io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometry.PART_FIRST_EXTRA;
import static io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometry.PART_FIRST_INDEX;
import static io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometry.PART_FIRST_VERTEX;
import static io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometry.PART_INDEX_COUNT;
import static io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometry.PART_KIND;
import static io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometry.PART_VERTEX_COUNT;
import static org.junit.jupiter.api.Assertions.*;

class SVGGeometryTest {
    private static final float EPSILON = 1e-4f;

    private final SVGGeometryBuilder builder = new SVGGeometryBuilder();

    private SVGGeometry build(String body, int level) {
        SVGGeometry geometry = builder.build(SVGTestAccess.readBody(body), level, "test");
        assertConsistent(geometry);
        return geometry;
    }

    private static int[][] partsOf(SVGGeometry geometry) {
        int[][] parts = new int[geometry.partCount()][];
        for (int i = 0; i < parts.length; ++i)
            parts[i] = new int[]{geometry.part(i, PART_ELEMENT), geometry.part(i, PART_KIND)};
        return parts;
    }

    @Test
    void elementsInTheOrderOfTheTreeAndOfPaintOrder() {
        SVGGeometry geometry = build("<rect id='a' x='10' y='10' width='20' height='20' fill='red' stroke='blue'/>"
                + "<circle id='b' cx='50' cy='50' r='10' fill='green' stroke='black' paint-order='stroke'/>", 0);
        assertEquals(2, geometry.elementCount());
        assertEquals("a", geometry.element(0).shape().id());
        assertEquals("b", geometry.element(1).shape().id());
        // Each stroke turned into a fill and its fringe, in the paint of the stroke
        assertArrayEquals(new int[][]{{0, KIND_FILL}, {0, KIND_FRINGE}, {0, KIND_STROKE_FILL}, {0, KIND_STROKE_FRINGE},
                {1, KIND_STROKE_FILL}, {1, KIND_STROKE_FRINGE}, {1, KIND_FILL}, {1, KIND_FRINGE}}, partsOf(geometry));
        assertEquals(0xFF0000FF, geometry.element(0).fillColor());
        assertEquals(0x0000FFFF, geometry.element(0).strokeColor());
        assertEquals(1f, geometry.element(0).strokeWidth());
    }

    // Short dashes along a closed curve (the track of the icon smil-orbit): their stroke once refused from the level 6
    @Test
    void shortDashesOfAClosedCurveAreFilledAtEveryLevel() {
        for (int level = 0; level <= 10; level++) {
            SVGGeometry geometry = build("<path d='M10 32 C10 12 54 12 54 32 C54 52 10 52 10 32 Z' fill='none'"
                    + " stroke='#2a3550' stroke-width='2' stroke-dasharray='3 3'/>", level);
            assertTrue(geometry.indexCount() > 0, "level " + level);
        }
    }

    @Test
    void shapesThatDrawNothingAreLeftOut() {
        // Hidden without a node with an id to show them: never drawn
        SVGGeometry geometry = build("<g display='none'><rect width='10' height='10'/></g>"
                + "<g visibility='hidden'><rect width='10' height='10'/></g>"
                + "<g visibility='hidden'><rect id='v' width='10' height='10' visibility='visible'/></g>"
                + "<rect id='nothing' width='10' height='10' fill='none'/>"
                + "<rect id='noWidth' width='10' height='10' fill='none' stroke='red' stroke-width='0'/>"
                + "<rect id='empty' width='0' height='10'/>", 0);
        assertEquals(1, geometry.elementCount());
        assertEquals("v", geometry.element(0).shape().id());
        assertTrue(geometry.element(0).visibleInFile());
    }

    @Test
    void hiddenShapesThatAHandleMayShowAreBuiltHidden() {
        SVGDocument document = SVGTestAccess.readBody(
                "<g id='alert' display='none'><rect id='a1' width='10' height='10'/>"
                        + "<rect id='a2' x='100' y='100' width='10' height='10' visibility='hidden'/></g>"
                        + "<g id='layer' visibility='hidden'><rect id='l1' width='10' height='10'/>"
                        + "<rect id='l2' width='10' height='10' visibility='visible'/>"
                        + "<g><rect width='10' height='10'/></g></g>"
                        + "<g id='outer'><g visibility='hidden'><rect width='10' height='10'/></g></g>"
                        + "<rect id='self' width='10' height='10' visibility='hidden'/>");
        SVGGeometry geometry = builder.build(document, 0, "test");
        assertConsistent(geometry);
        assertEquals(6, geometry.elementCount());
        // Under display: none of a node with an id: built hidden, shown by the display of that node
        assertFalse(geometry.element(0).visibleInFile());
        assertEquals(-1, geometry.element(0).visibilityNode());
        // Also hidden by its own visibility: shown by itself
        assertFalse(geometry.element(1).visibleInFile());
        assertSame(document.find("a2"), visibilityNode(geometry, 1));
        // A group hidden by its visibility: its shapes shown by it (even one with an id), unless one is visible by
        // itself
        assertSame(document.find("layer"), visibilityNode(geometry, 2));
        assertTrue(geometry.element(3).visibleInFile());
        assertEquals(-1, geometry.element(3).visibilityNode());
        assertSame(document.find("layer"), visibilityNode(geometry, 4));
        // Hidden by a group without id: not built, a visible group above keeps it hidden (like the DOM); by itself
        // only: by itself
        SVGGeometry.Node outer = geometry.node(geometry.nodesOf("outer")[0]);
        assertEquals(outer.firstElement(), outer.endElement());
        assertSame(document.find("self"), visibilityNode(geometry, 5));

        // Hidden shapes count in the box and the bytes
        assertBox(geometry, 0, 0, 110, 110, grid(0, 1));
        SVGGeometry withoutAlert = build("<g id='layer' visibility='hidden'><rect id='l1' width='10' height='10'/>"
                + "<rect id='l2' width='10' height='10' visibility='visible'/>"
                + "<g><rect width='10' height='10'/></g></g>"
                + "<g id='outer'><g visibility='hidden'><rect width='10' height='10'/></g></g>"
                + "<rect id='self' width='10' height='10' visibility='hidden'/>", 0);
        assertTrue(geometry.bytes() > withoutAlert.bytes());
    }

    @Test
    void aGroupWithAnIdUnderAHiddenGroupWithoutIdShowsItsShapes() {
        SVGDocument document = SVGTestAccess.readBody(
                "<g id='outer'><g visibility='hidden'><g id='mid'><rect width='10' height='10'/></g></g></g>");
        SVGGeometry geometry = builder.build(document, 0, "test");
        assertSame(document.find("mid"), visibilityNode(geometry, 0));
    }

    private static SVGNode visibilityNode(SVGGeometry geometry, int element) {
        int node = geometry.element(element).visibilityNode();
        return node < 0 ? null : geometry.node(node).node();
    }

    @Test
    void tableOfTheNodesWithAnIdNestedInTheOrderOfTheDocument() {
        SVGDocument document = SVGTestAccess.readBody("<rect width='1' height='1'/>"
                + "<g id='robot' transform='translate(100 0)'><rect id='body' width='10' height='20'/>"
                + "<g id='arm' transform='translate(10 0)'><rect width='2' height='8'/><rect id='hand' y='8'"
                + " width='2' height='2'/></g></g><rect id='empty' width='0' height='1'/><g id='none'/>");
        SVGGeometry geometry = builder.build(document, 0, "test");
        assertEquals(4, geometry.elementCount());
        // A shape without geometry and a group without shape are in the table, with an empty range
        assertEquals(6, geometry.nodeCount());
        String[] ids = {"robot", "body", "arm", "hand", "empty", "none"};
        int[][] ranges = {{1, 4}, {1, 2}, {2, 4}, {3, 4}, {4, 4}, {4, 4}};
        int[] parents = {-1, 0, 0, 2, -1, -1};
        for (int i = 0; i < ids.length; ++i) {
            SVGGeometry.Node node = geometry.node(i);
            assertEquals(ids[i], node.id());
            assertEquals(ranges[i][0], node.firstElement(), ids[i]);
            assertEquals(ranges[i][1], node.endElement(), ids[i]);
            assertEquals(parents[i], node.parent(), ids[i]);
            assertArrayEquals(new int[]{i}, geometry.nodesOf(ids[i]));
        }
        assertEquals(0, geometry.nodesOf("missing").length);
        assertArrayEquals(new int[]{-1, 1, 2, 3}, new int[]{geometry.innermostNode(0),
                geometry.innermostNode(1), geometry.innermostNode(2), geometry.innermostNode(3)});
        // P of the arm: its parent robot moved by 100
        SVGGeometry.Node arm = geometry.node(2);
        assertEquals(100, arm.parentToRoot().m20(), EPSILON);
        assertEquals(-100, arm.rootToParent().m20(), EPSILON);
        // Boxes in the space of the parent: the arm in the robot, the robot in the root
        assertNodeBox(arm, 10, 0, 12, 10);
        assertEquals(11, arm.pivotX(), 1e-3f);
        assertEquals(5, arm.pivotY(), 1e-3f);
        assertNodeBox(geometry.node(0), 100, 0, 112, 20);
        // Without box: the pivot at the origin of the node
        assertFalse(geometry.node(5).hasBox());
        assertEquals(0, geometry.node(5).pivotX(), EPSILON);
        assertFalse(geometry.node(0).hasClippedAncestor());
    }

    @Test
    void tableOfACopiedGroupAndOfARotatedGroup() {
        SVGGeometry geometry = build("<defs><g id='eye'><circle id='pupil' r='1'/></g></defs>"
                + "<use id='left' href='#eye' x='10'/><use id='right' href='#eye' x='20'/>"
                + "<g transform='rotate(90)'><g id='turned'><rect width='4' height='2'/></g></g>", 0);
        // The copies of an id: each one its node
        assertEquals(2, geometry.nodesOf("eye").length);
        assertEquals(2, geometry.nodesOf("pupil").length);
        int leftEye = geometry.nodesOf("eye")[0];
        int rightEye = geometry.nodesOf("eye")[1];
        assertEquals(geometry.nodesOf("left")[0], geometry.node(leftEye).parent());
        // The parent of the copy of the eye: the <use>, moved by its x
        assertEquals(10, geometry.node(leftEye).parentToRoot().m20(), EPSILON);
        assertEquals(20, geometry.node(rightEye).parentToRoot().m20(), EPSILON);
        assertNodeBox(geometry.node(leftEye), -1, -1, 1, 1);
        // The box of a group under a rotation stays in the space of its parent: not turned
        SVGGeometry.Node turned = geometry.node(geometry.nodesOf("turned")[0]);
        assertNodeBox(turned, 0, 0, 4, 2);
        assertEquals(1, turned.parentToRoot().m01(), EPSILON);
    }

    @Test
    void nodeUnderAClippedGroup() {
        SVGGeometry geometry = build("<clipPath id='c'><rect width='5' height='5'/></clipPath>"
                + "<g id='clipped' clip-path='url(#c)'><rect id='inside' width='10' height='10'/></g>"
                + "<rect id='own' width='10' height='10' clip-path='url(#c)'/>", 0);
        // A strict ancestor clipped: not its own clip
        assertFalse(geometry.node(geometry.nodesOf("clipped")[0]).hasClippedAncestor());
        assertTrue(geometry.node(geometry.nodesOf("inside")[0]).hasClippedAncestor());
        assertFalse(geometry.node(geometry.nodesOf("own")[0]).hasClippedAncestor());
    }

    @Test
    void tableOfTheClipPathsAndOfTheNodesTheyCut() {
        SVGGeometry geometry = build("<clipPath id='c' transform='translate(1 2)'><rect id='cr' width='5' height='5'/>"
                + "<circle r='1'/></clipPath>"
                + "<g id='clipped' clip-path='url(#c)'><rect id='inside' width='10' height='10'/>"
                + "<rect width='3' height='3'/></g><rect width='10' height='10' clip-path='url(#c)'/>", 0);
        // The drawn nodes first, then the clip path and its shape with an id
        int clipped = geometry.nodesOf("clipped")[0];
        assertFalse(geometry.node(clipped).isClip());
        int clip = geometry.nodesOf("c")[0];
        assertEquals(geometry.nodeCount() - 2, clip);
        SVGGeometry.Node clipNode = geometry.node(clip);
        assertTrue(clipNode.isClipPath());
        assertNull(clipNode.node());
        assertEquals("c", clipNode.id());
        assertEquals(-1, clipNode.parent());
        assertEquals(clipNode.firstElement(), clipNode.endElement());
        // Its box in the space of the clipped node: its shapes moved by its transform
        assertNodeBox(clipNode, 0, 1, 6, 7);
        SVGGeometry.Node shape = geometry.node(geometry.nodesOf("cr")[0]);
        assertTrue(shape.isClip());
        assertFalse(shape.isClipPath());
        assertEquals(clip, shape.parent());
        assertSame(clipNode.clipPath(), shape.clipPath());
        // In the space of the clip path: before its transform
        assertNodeBox(shape, 0, 0, 5, 5);

        // A clip path shared by two nodes: two uses of the same clip node, with the ranges of their elements
        assertEquals(2, geometry.clipUseCount());
        SVGGeometry.ClipUse group = geometry.clipUse(0);
        assertSame(geometry.node(clipped).node(), group.node());
        assertEquals(0, group.firstElement());
        assertEquals(2, group.endElement());
        assertEquals(clipped, group.holder());
        assertEquals(clip, group.clipNode());
        SVGGeometry.ClipUse rect = geometry.clipUse(1);
        assertEquals(2, rect.firstElement());
        assertEquals(3, rect.endElement());
        assertEquals(-1, rect.holder());
        assertEquals(clip, rect.clipNode());
    }

    @Test
    void clipUsesOfACopyAndShapesOfAClipByUse() {
        SVGGeometry geometry = build("<defs><rect id='shape' width='4' height='4'/></defs>"
                + "<clipPath id='c'><use href='#shape' x='2'/></clipPath>"
                + "<g id='art' clip-path='url(#c)' transform='translate(10 0)'><rect width='8' height='8'/></g>"
                + "<use id='copy' href='#art' y='20'/>", 0);
        // The copy of the clipped group is clipped too: a use each, its holder the copy
        assertEquals(2, geometry.clipUseCount());
        int[] arts = geometry.nodesOf("art");
        assertEquals(2, arts.length);
        assertEquals(arts[0], geometry.clipUse(0).holder());
        assertEquals(arts[1], geometry.clipUse(1).holder());
        assertEquals(10, geometry.clipUse(0).transform().m20(), EPSILON);
        assertEquals(20, geometry.clipUse(1).transform().m21(), EPSILON);
        assertEquals(geometry.clipUse(0).clipNode(), geometry.clipUse(1).clipNode());
        // The shape of the clip by <use>: reached by the id of its target, moved by the x of the <use>
        int[] shapes = geometry.nodesOf("shape");
        assertEquals(1, shapes.length);
        assertTrue(geometry.node(shapes[0]).isClip());
        assertNodeBox(geometry.node(shapes[0]), 2, 0, 6, 4);
    }

    @Test
    void sameTableAtEveryLevel() {
        SVGDocument document = SVGTestAccess.readBody(
                "<g id='a'><circle id='b' r='10' stroke='black'/></g><use href='#a' x='30'/>");
        SVGGeometry coarse = builder.build(document, 0, "test");
        SVGGeometry fine = builder.build(document, 6, "test");
        assertEquals(4, coarse.nodeCount());
        assertEquals(coarse.nodeCount(), fine.nodeCount());
        for (int i = 0; i < coarse.nodeCount(); ++i) {
            assertSame(coarse.node(i).node(), fine.node(i).node());
            assertEquals(coarse.node(i).firstElement(), fine.node(i).firstElement());
            assertEquals(coarse.node(i).endElement(), fine.node(i).endElement());
        }
    }

    @Test
    void theBoxOfANodeHoldsItsStroke() {
        // A stroke in user units is turned into a fill: its outline is in the box, half a pixel of the level in (the
        // fringe drawing the rest, in the margin in pixels of the geometry)
        SVGGeometry geometry = build("<rect id='r' width='10' height='10' fill='none' stroke='red'"
                + " stroke-width='4'/>", 6);
        SVGGeometry.Node node = geometry.node(geometry.nodesOf("r")[0]);
        assertArrayEquals(new float[]{-2, -2, 12, 12},
                new float[]{node.minX(), node.minY(), node.maxX(), node.maxY()}, 0.1f);
    }

    private static void assertNodeBox(SVGGeometry.Node node, float minX, float minY, float maxX, float maxY) {
        assertTrue(node.hasBox());
        // The fringe of a fill goes no further: only the points of the fill (grid of the tessellator)
        assertArrayEquals(new float[]{minX, minY, maxX, maxY},
                new float[]{node.minX(), node.minY(), node.maxX(), node.maxY()}, 0.05f);
    }

    @Test
    void aSecondElementWithTheSameIdShowsNothing() {
        // Its id is not the one a handle reaches: like a node without id
        SVGGeometry geometry = build("<rect id='x' width='1' height='1'/>"
                + "<g id='x' display='none'><rect width='10' height='10'/></g>", 0);
        assertEquals(1, geometry.elementCount());
    }

    @Test
    void copiesOfAHiddenNodeWithAnIdAreBuiltHidden() {
        SVGGeometry geometry = build("<defs><g id='eye' display='none'><circle r='2'/></g></defs>"
                + "<use href='#eye'/><use href='#eye' x='10'/>", 0);
        assertEquals(2, geometry.elementCount());
        assertFalse(geometry.element(0).visibleInFile());
        assertFalse(geometry.element(1).visibleInFile());
    }

    @Test
    void opacitiesOfTheGroupsMultipliedIntoEachShape() {
        SVGGeometry geometry = build("<g opacity='0.5'><g opacity='0.5'><rect width='10' height='10' opacity='0.5'"
                + " fill-opacity='0.5' stroke='black' stroke-opacity='0.25'/></g></g>", 0);
        SVGGeometry.Element element = geometry.element(0);
        assertEquals(0.0625f, element.fillOpacity(), EPSILON);
        assertEquals(0.03125f, element.strokeOpacity(), EPSILON);
        assertEquals(element.fillOpacity(), element.opacity(KIND_FRINGE));
        assertEquals(element.strokeOpacity(), element.opacity(KIND_STROKE));
        assertEquals(element.strokeOpacity(), element.opacity(KIND_STROKE_FILL));
        assertEquals(element.strokeOpacity(), element.opacity(KIND_STROKE_FRINGE));
    }

    // ---- Layers of opacity (drawn apart into a texture) ----

    @Test
    void groupOfOpacityIsALayerOfItsShapes() {
        SVGGeometry geometry = build("<rect width='5' height='5'/><g opacity='0.5'><rect width='10' height='10'/>"
                + "<rect x='5' width='10' height='10' fill-opacity='0.5'/></g><rect width='5' height='5'/>", 0);
        assertEquals(1, geometry.layerCount());
        SVGGeometry.Layer layer = geometry.layer(0);
        assertEquals(1, layer.firstElement());
        assertEquals(3, layer.endElement());
        assertEquals(0.5f, layer.opacity(), EPSILON);
        assertEquals(-1, layer.parent());
        assertEquals(-1, geometry.element(0).layer());
        assertEquals(0, geometry.element(1).layer());
        assertEquals(0, geometry.element(2).layer());
        assertEquals(-1, geometry.element(3).layer());
        // Without the opacity of the layer in the layer, multiplied in vector
        assertEquals(1f, geometry.element(1).opacityInLayer(KIND_FILL), EPSILON);
        assertEquals(0.5f, geometry.element(1).opacity(KIND_FILL), EPSILON);
        assertEquals(0.5f, geometry.element(2).opacityInLayer(KIND_FRINGE), EPSILON);
        assertEquals(0.25f, geometry.element(2).opacity(KIND_FRINGE), EPSILON);
    }

    @Test
    void useOfOpacityIsALayer() {
        SVGGeometry geometry = build("<defs><g id='pair'><rect width='10' height='10'/>"
                + "<rect x='5' width='10' height='10'/></g></defs><use href='#pair' opacity='0.25'/>"
                + "<use href='#pair' x='20'/>", 0);
        assertEquals(4, geometry.elementCount());
        assertEquals(1, geometry.layerCount());
        assertEquals(0, geometry.layer(0).firstElement());
        assertEquals(2, geometry.layer(0).endElement());
        assertEquals(0.25f, geometry.layer(0).opacity(), EPSILON);
    }

    @Test
    void nestedLayersAndTheProductOfTheirOpacities() {
        SVGGeometry geometry = build("<g opacity='0.5'><rect width='10' height='10' fill-opacity='0.5'/>"
                + "<g opacity='0.5'><rect width='10' height='10' opacity='0.5' stroke='black' stroke-opacity='0.25'/>"
                + "<rect width='10' height='10' opacity='0.5'/></g></g>", 0);
        assertEquals(3, geometry.layerCount());
        assertLayer(geometry.layer(0), 0, 3, 0.5f, -1);
        assertLayer(geometry.layer(1), 1, 3, 0.5f, 0);
        // The shape of opacity with a fill and a stroke
        assertLayer(geometry.layer(2), 1, 2, 0.5f, 1);
        assertEquals(0, geometry.element(0).layer());
        assertEquals(2, geometry.element(1).layer());
        assertEquals(1, geometry.element(2).layer());
        // A shape with one paint only: its own opacity stays in its paint
        assertEquals(0.5f, geometry.element(2).opacityInLayer(KIND_FILL), EPSILON);
        assertEquals(1f, geometry.element(1).opacityInLayer(KIND_FILL), EPSILON);
        assertEquals(0.25f, geometry.element(1).opacityInLayer(KIND_STROKE_FILL), EPSILON);
        // The opacity in its layers times the opacities of its layers = the opacity in vector
        for (int e = 0; e < geometry.elementCount(); ++e) {
            SVGGeometry.Element element = geometry.element(e);
            for (int kind : new int[]{KIND_FILL, KIND_STROKE_FILL}) {
                float product = element.opacityInLayer(kind);
                for (int layer = element.layer(); layer >= 0; layer = geometry.layer(layer).parent())
                    product *= geometry.layer(layer).opacity();
                assertEquals(element.opacity(kind), product, EPSILON, "element " + e + ", kind " + kind);
            }
        }
    }

    @Test
    void noLayerForAShapeOfOnePaintNorForAnOpacityOfOne() {
        SVGGeometry geometry = build("<rect width='10' height='10' opacity='0.5'/>"
                + "<rect width='10' height='10' fill='none' stroke='black' opacity='0.5'/>"
                + "<g opacity='1'><rect width='10' height='10' stroke='black'/></g>"
                + "<g opacity='0.5'><rect width='10' height='10' fill='none'/></g>", 0);
        assertEquals(3, geometry.elementCount());
        assertEquals(0, geometry.layerCount(), "a group without drawn shape is no layer either");
        assertEquals(0.5f, geometry.element(0).opacityInLayer(KIND_FILL), EPSILON);
        assertEquals(0.5f, geometry.element(1).opacityInLayer(KIND_STROKE_FILL), EPSILON);
        for (int e = 0; e < geometry.elementCount(); ++e)
            assertEquals(-1, geometry.element(e).layer());
    }

    private static void assertLayer(SVGGeometry.Layer layer, int first, int end, float opacity, int parent) {
        assertEquals(first, layer.firstElement());
        assertEquals(end, layer.endElement());
        assertEquals(opacity, layer.opacity(), EPSILON);
        assertEquals(parent, layer.parent());
    }

    // Two lines that cross, at any level: their strokes covered once (their two strips less the square they share),
    // drawn as a fill and a fringe
    @Test
    void aStrokeThatCrossesItselfIsCoveredOnce() {
        for (int level : new int[]{-2, 0, 4}) {
            SVGGeometry geometry = build("<path d='M0 0 L10 10 M10 0 L0 10' stroke='black' stroke-width='1'"
                    + " fill='none'/>", level);
            assertArrayEquals(new int[][]{{0, KIND_STROKE_FILL}, {0, KIND_STROKE_FRINGE}}, partsOf(geometry));
            // Its outline half a pixel in (its fringe draws the rest), its points on a grid of a sixteenth of the
            // tolerance of the level: the area off by a few tolerances
            double width = 2 * drawnHalfWidth(1, level, 1);
            assertEquals(2 * Math.sqrt(200) * width - width * width, areaOf(geometry, 0),
                    4 * PathDetail.tolerance(level));
            assertEquals(KIND_FILL, SVGGeometry.ShaderKind(KIND_STROKE_FILL));
            assertEquals(SVGGeometry.SHADER_STROKE_FRINGE, SVGGeometry.ShaderKind(KIND_STROKE_FRINGE));
            assertEquals(KIND_STROKE, SVGGeometry.ShaderKind(KIND_STROKE));
        }
    }

    // Small closed shapes under a stroke ten times as wide, up to the finest levels: a circle, then clipped, then with
    // dashes, a star (not convex). The joins of all their points meet in one place: once seconds, or refused
    @Test
    void aStrokeMuchWiderThanItsShape() {
        String stroke = " stroke='black' stroke-width='6' fill='none'";
        String circle = "<circle cx='5' cy='5' r='0.3'" + stroke;
        String star = "<path d='M5 4.7 L5.1 4.9 L5.3 5 L5.1 5.1 L5 5.3 L4.9 5.1 L4.7 5 L4.9 4.9 Z'"
                + " stroke-linejoin='round'" + stroke + "/>";
        String clip = "<clipPath id='c'><rect x='5' width='10' height='10'/></clipPath>";
        for (int level : new int[]{4, 10, 12}) {
            double disc = Math.PI * Math.pow(0.3 + drawnHalfWidth(6, level, 1), 2);
            List<LogEntry> problems = new CopyOnWriteArrayList<>();
            ILogListener listener = entry -> {
                if (entry.level().isProblem())
                    problems.add(entry);
            };
            Logger.AddListener(listener);
            try {
                // Stops a tessellation that would not end: several seconds on a busy machine
                assertTimeoutPreemptively(Duration.ofSeconds(60), () -> {
                    assertEquals(disc, areaOfKind(build(circle + "/>", level), KIND_STROKE_FILL), disc * 0.01);
                    assertEquals(disc / 2, areaOfKind(build(clip + circle + " clip-path='url(#c)'/>", level),
                            KIND_STROKE_FILL), disc * 0.01);
                    assertTrue(areaOfKind(build(circle + " stroke-dasharray='0.2 0.05'/>", level),
                            KIND_STROKE_FILL) > disc * 0.7);
                    assertTrue(areaOfKind(build(star, level), KIND_STROKE_FILL) > disc * 0.9);
                });
            } finally {
                Logger.RemoveListener(listener);
            }
            assertEquals(List.of(), problems);
        }
    }

    // ---- Clip paths ----

    // The area of the parts of this kind
    private static double areaOfKind(SVGGeometry geometry, int kind) {
        double area = 0;
        for (int part = 0; part < geometry.partCount(); ++part) {
            if (geometry.part(part, PART_KIND) == kind)
                area += areaOf(geometry, part);
        }
        return area;
    }

    @Test
    void aShapeCutByACircle() {
        SVGGeometry geometry = build("<clipPath id='c'><circle cx='50' cy='50' r='40'/></clipPath>"
                + "<rect width='100' height='100' fill='red' clip-path='url(#c)'/>", 2);
        // The disk, flattened within a quarter of a pixel
        assertEquals(Math.PI * 40 * 40, areaOfKind(geometry, KIND_FILL), Math.PI * 40 * 40 * 0.002);
        assertBox(geometry, 10, 10, 90, 90, 0.05f);
        // The clip follows the transformation of the element: the user space of the element
        SVGGeometry moved = build("<clipPath id='c'><rect width='5' height='10'/></clipPath>"
                + "<rect transform='translate(50 0)' width='10' height='10' clip-path='url(#c)'/>", 0);
        assertEquals(50, areaOfKind(moved, KIND_FILL), 1e-3);
        assertBox(moved, 50, 0, 55, 10, 0.02f);
    }

    @Test
    void objectBoundingBoxOnAGroup() {
        // The box of the group: [0, 30] x [0, 10]; the clip keeps 0.8 of its width: [0, 24]
        SVGGeometry geometry = build("<clipPath id='c' clipPathUnits='objectBoundingBox'>"
                + "<rect width='0.8' height='1'/></clipPath><g clip-path='url(#c)'>"
                + "<rect width='10' height='10'/><rect x='20' width='10' height='10'/></g>", 0);
        assertEquals(100 + 40, areaOfKind(geometry, KIND_FILL), 1e-2);
        // On the shape itself, in its own box
        SVGGeometry shape = build("<clipPath id='c' clipPathUnits='objectBoundingBox'>"
                + "<rect width='0.5' height='0.5'/></clipPath>"
                + "<rect x='10' y='10' width='20' height='40' clip-path='url(#c)'/>", 0);
        assertEquals(10 * 20, areaOfKind(shape, KIND_FILL), 1e-2);
    }

    @Test
    void objectBoundingBoxIsTheOneOfTheCurves() {
        String half = "<clipPath id='c' clipPathUnits='objectBoundingBox'><rect width='1' height='0.5'/></clipPath>";
        // Its control points are at y = 40, the curve goes to 30: cut at 15, not at 20
        assertBox(build(half + "<path d='M0 0 C0 40 40 40 40 0 z' clip-path='url(#c)'/>", 0), 0, 0, 40, 15, 0.05f);
        // A circle of radius 10 turned in its group: 20 high, not the diagonal of its square
        assertBox(build(half + "<g clip-path='url(#c)'><circle cx='30' cy='0' r='10' transform='rotate(45)'/></g>",
                0), 21.213f - 10, 21.213f - 10, 21.213f + 10, 21.213f, 0.05f);
    }

    @Test
    void nestedClipsAreIntersected() {
        SVGGeometry geometry = build("<clipPath id='left'><rect width='50' height='100'/></clipPath>"
                + "<clipPath id='right'><rect x='25' width='75' height='100'/></clipPath>"
                + "<clipPath id='top'><rect width='100' height='60'/></clipPath>"
                + "<g clip-path='url(#left)'><g clip-path='url(#top)'>"
                + "<rect width='100' height='100' clip-path='url(#right)'/></g></g>", 0);
        assertEquals(25 * 60, areaOfKind(geometry, KIND_FILL), 1e-2);
    }

    @Test
    void theClipRuleAndSeveralShapes() {
        String ring = "<path d='M0 0H100V100H0Z M25 25H75V75H25Z'/>";
        SVGGeometry evenOdd = build("<clipPath id='c'><path clip-rule='evenodd' d='M0 0H100V100H0Z M25 25H75V75H25Z'/>"
                + "</clipPath><rect width='100' height='100' clip-path='url(#c)'/>", 0);
        assertEquals(100 * 100 - 50 * 50, areaOfKind(evenOdd, KIND_FILL), 1e-2);
        SVGGeometry nonZero = build("<clipPath id='c'>" + ring + "</clipPath>"
                + "<rect width='100' height='100' clip-path='url(#c)'/>", 0);
        assertEquals(100 * 100, areaOfKind(nonZero, KIND_FILL), 1e-2);
        // Two shapes, each under its rule, united: the ring and a square in its hole
        SVGGeometry united = build("<clipPath id='c'><path clip-rule='evenodd' d='M0 0H100V100H0Z M25 25H75V75H25Z'/>"
                + "<rect x='40' y='40' width='10' height='10'/></clipPath>"
                + "<rect width='100' height='100' clip-path='url(#c)'/>", 0);
        assertEquals(100 * 100 - 50 * 50 + 10 * 10, areaOfKind(united, KIND_FILL), 1e-2);
    }

    @Test
    void aClipThatCutsEverything() {
        // No shape, a transformation that is not invertible
        for (String clip : new String[]{"<clipPath id='c'/>",
                "<clipPath id='c' transform='scale(0 1)'><rect width='100' height='100'/></clipPath>"}) {
            SVGGeometry geometry = build(clip + "<path d='M0 0H100' stroke='black' clip-path='url(#c)'/>"
                    + "<rect width='10' height='10' clip-path='url(#c)'/>", 0);
            assertEquals(0, geometry.partCount(), clip);
        }
        // objectBoundingBox on a box of no area (a horizontal line): nothing; on a box with an area, drawn
        SVGGeometry box = build("<clipPath id='c' clipPathUnits='objectBoundingBox'><rect width='1' height='1'/>"
                + "</clipPath><path d='M0 0H100' stroke='black' clip-path='url(#c)'/>"
                + "<rect width='10' height='10' clip-path='url(#c)'/>", 0);
        assertArrayEquals(new int[][]{{1, KIND_FILL}, {1, KIND_FRINGE}}, partsOf(box));
    }

    @Test
    void strokesClipped() {
        // A stroke of width 4 on the edges of a square, the left half kept: a ring of two, cut in its middle
        SVGGeometry geometry = build("<clipPath id='c'><rect x='-10' y='-10' width='60' height='120'/></clipPath>"
                + "<rect width='100' height='100' fill='none' stroke='black' stroke-width='4' clip-path='url(#c)'/>",
                0);
        assertArrayEquals(new int[][]{{0, KIND_STROKE_FILL}, {0, KIND_STROKE_FRINGE}}, partsOf(geometry));
        double width = 2 * drawnHalfWidth(4, 0, 1);
        double ring = (100 + width) * (100 + width) - (100 - width) * (100 - width);
        // Its points on the grid of the level (1/64): within half a cell along its 300 units of edges
        assertEquals(ring / 2, areaOfKind(geometry, KIND_STROKE_FILL), 300 / 64.0);
        // A non-scaling stroke clipped: turned into a fill at its width in pixels of the level
        SVGGeometry fixed = build("<clipPath id='c'><rect width='50' height='10'/></clipPath>"
                + "<path d='M0 5H100' stroke='black' stroke-width='4' vector-effect='non-scaling-stroke'"
                + " clip-path='url(#c)'/>", 1);
        assertArrayEquals(new int[][]{{0, KIND_STROKE_FILL}, {0, KIND_STROKE_FRINGE}}, partsOf(fixed));
        float pixel = StrokeOutline.LevelPixel(1);
        // Within a cell of the grid of the level (1/128) on each side
        assertEquals(50 * 2 * StrokeOutline.DrawnHalfWidth(2 * pixel, pixel), areaOfKind(fixed, KIND_STROKE_FILL),
                50 * 2 / 128.0);
    }

    // The half width of the outline of a stroke of this width at the level, in a shape scaled by scale: half a pixel
    // of the level less
    private static float drawnHalfWidth(float width, int level, float scale) {
        return StrokeOutline.DrawnHalfWidth(0.5f * width, StrokeOutline.LevelPixel(level) / scale);
    }

    // The area of the triangles of a part (bases in the space of its shape)
    private static double areaOf(SVGGeometry geometry, int part) {
        float[] bases = geometry.bases();
        int[] indices = geometry.indices();
        int first = geometry.part(part, PART_FIRST_VERTEX);
        int from = geometry.part(part, PART_FIRST_INDEX);
        double area = 0;
        for (int i = from; i < from + geometry.part(part, PART_INDEX_COUNT); i += 3) {
            int a = first + indices[i], b = first + indices[i + 1], c = first + indices[i + 2];
            area += ((double) bases[b * 2] - bases[a * 2]) * ((double) bases[c * 2 + 1] - bases[a * 2 + 1])
                    - ((double) bases[b * 2 + 1] - bases[a * 2 + 1]) * ((double) bases[c * 2] - bases[a * 2]);
        }
        return Math.abs(area) / 2;
    }

    @Test
    void transformationFromTheShapeToTheRoot() {
        SVGGeometry geometry = build("<defs><rect id='r' width='10' height='10'/></defs>"
                + "<g transform='translate(10 0)'><g transform='scale(2)'><use href='#r' x='5' y='1'/></g></g>", 0);
        Vector2f corner = geometry.element(0).transform().transformPosition(new Vector2f(10, 10));
        assertEquals(new Vector2f(40, 22), corner);
        // The box of the vertices in the root, without stroke
        assertBox(geometry, 20, 2, 40, 22);
    }

    @Test
    void dashesInTheUnitsOfTheShape() {
        String body = "<g transform='scale(3)'><path d='M0 0 H100' stroke='black' stroke-width='2'"
                + " stroke-dasharray='10 10' fill='none'/></g>";
        for (int level : new int[]{-2, 0, 6}) {
            SVGGeometry geometry = build(body, level);
            assertEquals(2, geometry.partCount());
            TreeSet<Float> xs = new TreeSet<>();
            for (int i = 0; i < geometry.vertexCount(); ++i) {
                float x = geometry.bases()[i * 2];
                assertTrue(x % 20f <= 10f + EPSILON, "a vertex in a gap: " + x);
                xs.add(x);
            }
            assertEquals(new TreeSet<>(List.of(0f, 10f, 20f, 30f, 40f, 50f, 60f, 70f, 80f, 90f)), xs);
            // The outline of the dashes, its half width scaled by the transformation: butt caps, the last dash at 90
            float half = 3 * drawnHalfWidth(2, level, 3);
            assertBox(geometry, 0, -half, 270, half, 3 * grid(level, 3));
        }
    }

    // stroke-dasharray='0 10' with round or square caps: the dotted lines of the drawing tools
    @Test
    void dashesOfLengthZeroAreDotsUnderTheCaps() {
        String path = "<path d='M10 10 H45' stroke='black' stroke-width='4' stroke-dasharray='0 10' fill='none'";
        float half = drawnHalfWidth(4, 0, 1);
        for (String cap : new String[]{"round", "square"}) {
            SVGGeometry geometry = build(path + " stroke-linecap='" + cap + "'/>", 0);
            assertArrayEquals(new int[][]{{0, KIND_STROKE_FILL}, {0, KIND_STROKE_FRINGE}}, partsOf(geometry));
            // Dots at 10, 20, 30 and 40
            assertBox(geometry, 10 - half, 10 - half, 40 + half, 10 + half, grid(0, 1));
            double square = 4 * half * half;
            double disk = 0.5 * 32 * Math.sin(Math.PI / 16) * half * half;
            assertEquals(4 * (cap.equals("round") ? disk : square), areaOfKind(geometry, KIND_STROKE_FILL), 0.5);
        }
        assertEquals(0, build(path + "/>", 0).partCount(), "nothing with flat caps");

        // In pixels, alone and inside a clip
        String nonScaling = path + " stroke-linecap='round' vector-effect='non-scaling-stroke'";
        assertBox(build(nonScaling + "/>", 0), 10, 10, 40, 10);
        SVGGeometry clipped = build("<clipPath id='c'><rect width='25' height='100'/></clipPath>" + nonScaling
                + " clip-path='url(#c)'/>", 0);
        // Its width in pixels of the level
        float pixel = StrokeOutline.LevelPixel(0);
        float wide = StrokeOutline.DrawnHalfWidth(2 * pixel, pixel);
        assertBox(clipped, 10 - wide, 10 - wide, 20 + wide, 10 + wide, grid(0, 1));
    }

    @Test
    void aSubpathWithoutLengthIsADotUnderTheCaps() {
        float half = drawnHalfWidth(4, 0, 1);
        String stroke = " stroke='black' stroke-width='4' stroke-linecap='";
        for (String shape : new String[]{"<path d='M10 20 z'", "<path d='M10 20 h0'", "<path d='M40 40 M10 20 L10 20'",
                "<line x1='10' y1='20' x2='10' y2='20'"}) {
            for (String cap : new String[]{"round", "square"})
                assertBox(build(shape + stroke + cap + "'/>", 0), 10 - half, 20 - half, 10 + half, 20 + half,
                        grid(0, 1));
            assertEquals(0, build(shape + stroke + "butt'/>", 0).partCount(), shape);
        }
    }

    // On a surface of three pixels per virtual pixel: the width times three, the anti-aliasing still one pixel
    @Test
    void aNonScalingStrokeIsInVirtualPixels() {
        String line = "<path d='M10 50 H90' stroke='black' stroke-width='4' fill='none'"
                + " vector-effect='non-scaling-stroke'";
        SVGDocument extruded = SVGTestAccess.readBody(line + "/>");
        // Half the width and the fringe, then the fringe along the line at its ends
        float margin = builder.build(extruded, 0, 1, null, null, "test").pixelMargin();
        assertEquals(margin + 2 * (3 - 1), builder.build(extruded, 0, 3, null, null, "test").pixelMargin(), 1e-3f);

        // Clipped, turned into a fill: its outline half a pixel in whatever the scale
        SVGDocument clipped = SVGTestAccess.readBody("<clipPath id='c'><rect width='50' height='100'/></clipPath>"
                + line + " clip-path='url(#c)'/>");
        for (int level : new int[]{0, 2}) {
            float pixel = StrokeOutline.LevelPixel(level);
            float fringe = builder.build(clipped, level, 1, null, null, "test").pixelMargin();
            for (int scale : new int[]{1, 3}) {
                SVGGeometry geometry = builder.build(clipped, level, scale, null, null, "test");
                float half = StrokeOutline.DrawnHalfWidth(2 * scale * pixel, pixel);
                assertBox(geometry, 10, 50 - half, 50, 50 + half, grid(level, 1));
                assertEquals(fringe, geometry.pixelMargin(), 1e-3f);
                assertEquals(scale, geometry.pixelScale());
            }
        }
        assertThrows(IllegalArgumentException.class, () -> builder.build(clipped, 0, 0, null, null, "test"));
    }

    // A circle whose stroke alone enters the region at three pixels per virtual pixel: its curve kept there
    @Test
    void theCropOfANonScalingStrokeIsInVirtualPixels() {
        SVGDocument document = SVGTestAccess.readBody("<circle cx='50' cy='50' r='40' fill='none' stroke='black'"
                + " stroke-width='8' stroke-linejoin='round' vector-effect='non-scaling-stroke'/>");
        int level = 4;
        SVGGeometry reference = builder.build(document, 0, "test");
        // 1 unit beyond the circle: 16 pixels of the level, the widening of the crop 9 then 25
        PathCrop region = new PathCrop(91, 49, 93, 51);
        int apart = builder.build(document, level, 1, region, reference, "test").vertexCount();
        int reached = builder.build(document, level, 3, region, reference, "test").vertexCount();
        assertTrue(reached > apart, reached + " vertices, " + apart + " without");
    }

    @Test
    void nonScalingStrokeMarkedAndInPixels() {
        SVGGeometry geometry = build("<path d='M10 10 H90' stroke='black' stroke-width='4' fill='none'"
                + " vector-effect='non-scaling-stroke'/>", 0);
        SVGGeometry.Element element = geometry.element(0);
        assertTrue(element.nonScalingStroke());
        assertEquals(4f, element.strokeWidth());
        // Extruded by the shader; its width is not in the box but in the margin in pixels: half width, fringe
        assertArrayEquals(new int[][]{{0, KIND_STROKE}}, partsOf(geometry));
        assertBox(geometry, 10, 10, 90, 10);
        assertTrue(geometry.pixelMargin() >= 3f, String.valueOf(geometry.pixelMargin()));

        // Turned into a fill: its outline in the box (butt caps)
        SVGGeometry scaling = build("<path d='M10 10 H90' stroke='black' stroke-width='4' fill='none'/>", 0);
        assertFalse(scaling.element(0).nonScalingStroke());
        float half = drawnHalfWidth(4, 0, 1);
        assertBox(scaling, 10, 10 - half, 90, 10 + half, grid(0, 1));
    }

    @Test
    void currentColorLeftToTheRenderer() {
        SVGGeometry geometry = build("<rect width='10' height='10' fill='currentColor' color='#ff8000'"
                + " stroke='currentColor'/>", 0);
        SVGGeometry.Element element = geometry.element(0);
        assertEquals(ESVGPaintType.CURRENT_COLOR, element.fillType());
        assertEquals(ESVGPaintType.CURRENT_COLOR, element.strokeType());
        assertEquals(0xFF8000FF, element.fillColor());
        assertEquals(0xFF8000FF, element.color(KIND_STROKE));
    }

    @Test
    void averageColorOfAGradient() {
        SVGDocument document = SVGTestAccess.readBody("<defs>"
                + "<linearGradient id='g'><stop offset='0' stop-color='#ff0000'/>"
                + "<stop offset='1' stop-color='#0000ff'/></linearGradient>"
                + "<linearGradient id='fading'><stop offset='0' stop-color='#ff0000'/>"
                + "<stop offset='1' stop-color='#0000ff' stop-opacity='0'/></linearGradient>"
                + "<linearGradient id='one'><stop offset='0.5' stop-color='#00ff00'/></linearGradient>"
                + "<radialGradient id='inside'><stop offset='0.25' stop-color='#ffffff'/>"
                + "<stop offset='0.75' stop-color='#000000'/></radialGradient></defs>"
                + "<rect width='10' height='10' fill='url(#g)' stroke='url(#fading)'/>");
        assertEquals(0x800080FF, SVGGeometryBuilder.AverageColor(document.gradient("g")));
        // Alpha from 1 to 0: half on average; premultiplied, the transparent blue adds nothing
        assertEquals(0xFF000080, SVGGeometryBuilder.AverageColor(document.gradient("fading")));
        assertEquals(0x00FF00FF, SVGGeometryBuilder.AverageColor(document.gradient("one")));
        // The first and the last stops extended to the ends
        assertEquals(0x808080FF, SVGGeometryBuilder.AverageColor(document.gradient("inside")));

        SVGGeometry geometry = builder.build(document, 0, "test");
        assertEquals(ESVGPaintType.GRADIENT, geometry.element(0).fillType());
        assertEquals(0x800080FF, geometry.element(0).fillColor());
        assertEquals(0xFF000080, geometry.element(0).strokeColor());
    }

    @Test
    void eachGradientPaintedHasItsRampAndParameters() {
        String defs = "<defs><linearGradient id='g'><stop offset='0' stop-color='#ff0000'/>"
                + "<stop offset='1' stop-color='#0000ff'/></linearGradient></defs>";
        SVGGeometry geometry = build(defs + "<rect x='0' y='0' width='10' height='10' fill='url(#g)' "
                + "stroke='url(#g)'/><rect x='20' y='0' width='40' height='10' fill='url(#g)'/>"
                + "<rect x='0' y='20' width='10' height='10' fill='red'/>", 0);
        assertEquals(3, geometry.gradientCount());
        assertEquals(3 * SVGGradientMath.RAMP_BYTES, geometry.gradientRamps().length);
        assertEquals(3 * SVGGradientMath.PARAM_FLOATS, geometry.gradientParams().length);
        assertEquals(0, geometry.element(0).gradient(KIND_FILL));
        assertEquals(0, geometry.element(0).gradient(KIND_FRINGE));
        assertEquals(1, geometry.element(0).gradient(KIND_STROKE));
        assertEquals(1, geometry.element(0).gradient(KIND_STROKE_FILL));
        assertEquals(1, geometry.element(0).gradient(KIND_STROKE_FRINGE));
        assertEquals(2, geometry.element(1).gradient(KIND_FILL));
        assertEquals(-1, geometry.element(1).gradient(KIND_STROKE));
        assertEquals(-1, geometry.element(2).gradient(KIND_FILL));
        assertEquals(ESVGPaintType.COLOR, geometry.element(2).fillType());

        // The stroke on the box of the fill; the second rectangle on its own box
        float[] params = geometry.gradientParams();
        int second = 2 * SVGGradientMath.PARAM_FLOATS;
        assertEquals(0.5f, SVGGradientMath.T(params, 0, 5, 3), EPSILON);
        assertEquals(0.5f, SVGGradientMath.T(params, SVGGradientMath.PARAM_FLOATS, 5, 3), EPSILON);
        assertEquals(0.5f, SVGGradientMath.T(params, second, 40, 3), EPSILON);
        assertEquals(0.25f, SVGGradientMath.T(params, second, 30, 3), EPSILON);
        assertEquals(0xFF, geometry.gradientRamps()[0] & 0xFF);

        // The gradient of the file and the box each one is placed on are kept: an animated gradient is computed again
        assertSame(geometry.document().gradient("g"), geometry.gradientSource(0));
        assertEquals(40, geometry.gradientBoxes()[second / SVGGradientMath.PARAM_FLOATS * 4 + 2]
                - geometry.gradientBoxes()[second / SVGGradientMath.PARAM_FLOATS * 4], EPSILON);

        // The ramps, the parameters, the source and the box of each gradient counted in the bytes
        SVGGeometry plain = build(defs.replace("url(#g)", "red") + "<rect x='0' y='0' width='10' height='10' "
                + "fill='red' stroke='red'/><rect x='20' y='0' width='40' height='10' fill='red'/>"
                + "<rect x='0' y='20' width='10' height='10' fill='red'/>", 0);
        assertEquals(0, plain.gradientCount());
        assertEquals(3L * (SVGGradientMath.RAMP_BYTES + 4 * SVGGradientMath.PARAM_FLOATS + 4 * 4 + 8),
                geometry.bytes() - plain.bytes());
    }

    @Test
    void objectBoundingBoxGradientOnABoxOfNoSizeIsIgnored() {
        String defs = "<defs><linearGradient id='g'><stop offset='0' stop-color='#ff0000'/>"
                + "<stop offset='1' stop-color='#0000ff'/></linearGradient>"
                + "<linearGradient id='u' gradientUnits='userSpaceOnUse' x2='10'><stop offset='0' stop-color='#ff0000'/>"
                + "<stop offset='1' stop-color='#0000ff'/></linearGradient></defs>";
        // A horizontal line: its box has no height, its stroke in objectBoundingBox paints nothing
        SVGGeometry ignored = build(defs + "<line x1='0' y1='5' x2='10' y2='5' fill='none' stroke='url(#g)'/>", 0);
        assertEquals(0, ignored.elementCount());
        assertEquals(0, ignored.gradientCount());
        SVGGeometry user = build(defs + "<line x1='0' y1='5' x2='10' y2='5' fill='none' stroke='url(#u)'/>", 0);
        assertEquals(1, user.elementCount());
        assertEquals(1, user.gradientCount());
        assertEquals(0, user.element(0).gradient(KIND_STROKE));
    }

    @Test
    void boxWidenedByTheMitersAndBytes() {
        SVGGeometry geometry = build("<rect x='10' y='10' width='20' height='20' fill='none' stroke='black'"
                + " stroke-width='4'/>", 0);
        // A square corner: the miter is the corner of the outer edge of the outline
        float half = drawnHalfWidth(4, 0, 1);
        assertBox(geometry, 10 - half, 10 - half, 30 + half, 30 + half, grid(0, 1));
        assertTrue(geometry.pixelMargin() >= 1f);

        long bytes = geometry.bytes();
        assertTrue(bytes > 4L * (geometry.bases().length + geometry.extrusions().length
                + geometry.coverages().length + geometry.indices().length), String.valueOf(bytes));
        SVGGeometry finer = build("<circle cx='50' cy='50' r='40' stroke='black'/>", 6);
        SVGGeometry coarser = build("<circle cx='50' cy='50' r='40' stroke='black'/>", 0);
        assertTrue(finer.vertexCount() > coarser.vertexCount());
        assertTrue(finer.bytes() > coarser.bytes());

        SVGGeometry nothing = build("<rect width='10' height='10' fill='none'/>", 0);
        assertTrue(nothing.isEmpty());
        assertFalse(nothing.hasBox());
    }

    @Test
    void theSameGeometryAtEachBuild() {
        for (Path file : realFiles()) {
            SVGDocument document = SVGTestAccess.readFile(file);
            SVGGeometry first = builder.build(document, 2, file.toString());
            SVGGeometry again = builder.build(document, 2, file.toString());
            SVGGeometry other = new SVGGeometryBuilder().build(document, 2, file.toString());
            for (SVGGeometry geometry : new SVGGeometry[]{again, other}) {
                assertArrayEquals(first.bases(), geometry.bases(), file.toString());
                assertArrayEquals(first.extrusions(), geometry.extrusions(), file.toString());
                assertArrayEquals(first.coverages(), geometry.coverages(), file.toString());
                assertArrayEquals(first.indices(), geometry.indices(), file.toString());
                assertArrayEquals(first.parts(), geometry.parts(), file.toString());
                assertEquals(first.bytes(), geometry.bytes());
            }
        }
    }

    // The porthole of the demo zoomed in: at the finest level a float holds at its extent, its fill and the fill of
    // its strokes cut at a sane number of crossings (beyond it, the points of the curves fell onto the same floats)
    @Test
    void thePortholeAtTheCeilingOfItsLevels() {
        SVGDocument document = SVGTestAccess.readFile(
                Paths.get("../demo/src/main/resources/assets/demo/svg/porthole.svg"));
        int ceiling = PathDetail.maxLevel(140f);
        assertEquals(13, ceiling);
        List<LogEntry> problems = new CopyOnWriteArrayList<>();
        ILogListener listener = entry -> {
            if (entry.level().isProblem())
                problems.add(entry);
        };
        Logger.AddListener(listener);
        SVGGeometry geometry;
        try {
            geometry = builder.build(document, ceiling, "porthole");
        } finally {
            Logger.RemoveListener(listener);
        }
        assertEquals(List.of(), problems);
        assertConsistent(geometry);
        assertTrue(geometry.vertexCount() < 400_000, geometry.toString());
        // Every vertex of the edges of the outer disc (radius 60 and half its stroke, 2) within a pixel of the level
        float pixel = Math.scalb(1f, -ceiling);
        assertTrue(geometry.maxX() <= 70f + 62f + pixel + 1e-3f && geometry.maxX() >= 70f + 62f - pixel,
                geometry.toString());
    }

    // ---- Cropped to a region ----

    // The bases (in user units of the root: no transformation in these tests) of the parts of a kind inside a box
    private static List<float[]> basesIn(SVGGeometry geometry, int kind, float minX, float minY, float maxX,
                                         float maxY) {
        List<float[]> found = new ArrayList<>();
        float[] bases = geometry.bases();
        for (int part = 0; part < geometry.partCount(); ++part) {
            if (geometry.part(part, PART_KIND) != kind)
                continue;
            int first = geometry.part(part, PART_FIRST_VERTEX);
            for (int v = first; v < first + geometry.part(part, PART_VERTEX_COUNT); ++v) {
                float x = bases[v * 2], y = bases[v * 2 + 1];
                if (x >= minX && x <= maxX && y >= minY && y <= maxY)
                    found.add(new float[]{x, y});
            }
        }
        return found;
    }

    // Every point of a within distance of a point of b
    private static void assertNear(List<float[]> a, List<float[]> b, float distance, String what) {
        for (float[] p : a) {
            boolean near = false;
            for (float[] q : b) {
                if (Math.hypot(p[0] - q[0], p[1] - q[1]) <= distance) {
                    near = true;
                    break;
                }
            }
            assertTrue(near, what + ": " + p[0] + ", " + p[1]);
        }
    }

    @Test
    void aRegionKeepsTheBoxAndTheNodesOfItsReference() {
        String body = "<g id='g'><circle id='c' cx='50' cy='50' r='40' fill='url(#grad)' stroke='black'"
                + " stroke-width='4' stroke-linejoin='round'/></g><defs><linearGradient id='grad'>"
                + "<stop offset='0' stop-color='red'/><stop offset='1' stop-color='blue'/></linearGradient></defs>";
        SVGDocument document = SVGTestAccess.readBody(body);
        SVGGeometry reference = builder.build(document, 0, "test");
        SVGGeometry whole = builder.build(document, 6, "test");
        // The region widened by the reach of the stroke (2): 8 units, a fifth of a quarter of the circle
        SVGGeometry region = builder.build(document, 6, 1, new PathCrop(88, 49, 92, 51), reference, "test");
        assertConsistent(region);
        assertTrue(region.isCropped());
        assertFalse(whole.isCropped());
        assertEquals(88f, region.crop().minX());
        assertEquals(reference.minX(), region.minX());
        assertEquals(reference.maxY(), region.maxY());
        assertSame(reference.node(0), region.node(0));
        assertEquals(whole.elementCount(), region.elementCount());
        // The box of the gradient: the exact box of the circle, the box of the whole polylines within the tolerance
        for (int i = 0; i < 4; ++i)
            assertEquals(whole.gradientBoxes()[i], region.gradientBoxes()[i], PathDetail.tolerance(6) * 2);
        assertEquals(10f, region.gradientBoxes()[0], 1e-4f);
        // Far fewer vertices, the same inside the region
        assertTrue(region.vertexCount() * 3 < whole.vertexCount(), region + " / " + whole);
        for (int kind : new int[]{KIND_FILL, KIND_STROKE_FILL}) {
            List<float[]> inWhole = basesIn(whole, kind, 88, 49, 92, 51);
            List<float[]> inRegion = basesIn(region, kind, 88, 49, 92, 51);
            assertFalse(inRegion.isEmpty());
            // The halves of the curves flattened apart: within the tolerance of the level
            assertNear(inWhole, inRegion, 2 * PathDetail.tolerance(6), "kind " + kind);
            assertNear(inRegion, inWhole, 2 * PathDetail.tolerance(6), "kind " + kind);
        }
        // A region needs a whole geometry of its document as its reference
        assertThrows(IllegalArgumentException.class, () -> builder.build(document, 6, 1, new PathCrop(0, 0, 1, 1),
                null, "test"));
        assertThrows(IllegalArgumentException.class, () -> builder.build(document, 6, 1, new PathCrop(0, 0, 1, 1),
                region, "test"));
    }

    // The dashes of a circle seen in part: at the same places with or without the crop (the chords count the true
    // lengths of their curves)
    @Test
    void dashesOfARegionAreThoseOfTheWholeFile() {
        SVGDocument document = SVGTestAccess.readBody("<circle cx='50' cy='50' r='40' fill='none' stroke='black'"
                + " stroke-width='2' stroke-dasharray='7 3'/>");
        int level = 4;
        SVGGeometry whole = builder.build(document, level, "test");
        SVGGeometry region = builder.build(document, level, 1, new PathCrop(40, 80, 60, 95), whole, "test");
        List<float[]> inWhole = basesIn(whole, KIND_STROKE_FILL, 41, 81, 59, 94);
        List<float[]> inRegion = basesIn(region, KIND_STROKE_FILL, 41, 81, 59, 94);
        assertTrue(inRegion.size() > 10);
        float near = 4 * PathDetail.tolerance(level);
        assertNear(inWhole, inRegion, near, "whole");
        assertNear(inRegion, inWhole, near, "region");
    }

    // The porthole at the ceiling of its levels, cropped to a view of 2 000 pixels on its rim: 28 178 vertices on
    // 2026-12-19, 124 355 whole (the region widened by the reach of the stroke of the rim, 8 units with its miters)
    @Test
    void thePortholeCroppedToAViewOfItsRim() {
        SVGDocument document = SVGTestAccess.readFile(
                Paths.get("../demo/src/main/resources/assets/demo/svg/porthole.svg"));
        int ceiling = PathDetail.maxLevel(140f);
        SVGGeometry reference = builder.build(document, 0, "porthole");
        float half = Math.scalb(1000f, -ceiling);
        SVGGeometry region = builder.build(document, ceiling, 1, new PathCrop(130f - half, 70f - half, 130f + half,
                70f + half), reference, "porthole");
        assertConsistent(region);
        assertTrue(region.vertexCount() < 32_000, region.toString());
        assertEquals(reference.maxX(), region.maxX());
    }

    @Test
    void realFilesBuiltAtSeveralLevels() {
        List<LogEntry> problems = new CopyOnWriteArrayList<>();
        ILogListener listener = entry -> {
            if (entry.level().isProblem())
                problems.add(entry);
        };
        Logger.AddListener(listener);
        try {
            for (Path file : realFiles()) {
                SVGDocument document = SVGTestAccess.readFile(file);
                int vertices = 0;
                for (int level : new int[]{-3, 0, 3, 6}) {
                    SVGGeometry geometry = builder.build(document, level, file.toString());
                    assertConsistent(geometry);
                    // Something to draw: by the file, or by its animations alone (a circle that grows from nothing
                    // has its element and no part)
                    assertTrue(!geometry.isEmpty() || geometry.elementCount() > 0, file + " at " + level);
                    assertTrue(geometry.vertexCount() >= vertices, file + " at " + level);
                    vertices = geometry.vertexCount();
                }
            }
        } finally {
            Logger.RemoveListener(listener);
        }
        assertEquals(List.of(), problems);
    }

    private static List<Path> realFiles() {
        List<Path> files = new ArrayList<>(SVGTestAccess.exports());
        assertTrue(files.size() >= 8, files.toString());
        files.addAll(SVGTestAccess.demoIcons());
        return files;
    }

    private static void assertBox(SVGGeometry geometry, float minX, float minY, float maxX, float maxY) {
        assertBox(geometry, minX, minY, maxX, maxY, 1e-3f);
    }

    // The same within a margin: the points of a fill are rounded to the grid of the tessellator
    private static void assertBox(SVGGeometry geometry, float minX, float minY, float maxX, float maxY,
                                  float margin) {
        assertTrue(geometry.hasBox());
        float[] expected = {minX, minY, maxX, maxY};
        float[] actual = {geometry.minX(), geometry.minY(), geometry.maxX(), geometry.maxY()};
        assertArrayEquals(expected, actual, margin);
    }

    // The grid of the fills of a shape scaled by scale at the level: a sixteenth of its tolerance
    private static float grid(int level, float scale) {
        return PathDetail.tolerance(level) / scale / 16f + 1e-4f;
    }

    // Each part within the arrays, its indices within its vertices
    private static void assertConsistent(SVGGeometry geometry) {
        int vertices = 0, extras = 0, indices = 0;
        for (int part = 0; part < geometry.partCount(); ++part) {
            int kind = geometry.part(part, PART_KIND);
            int count = geometry.part(part, PART_VERTEX_COUNT);
            assertEquals(vertices, geometry.part(part, PART_FIRST_VERTEX));
            assertEquals(indices, geometry.part(part, PART_FIRST_INDEX));
            assertTrue(count > 0);
            if (kind == KIND_FILL || kind == KIND_STROKE_FILL) {
                assertEquals(-1, geometry.part(part, PART_FIRST_EXTRA));
            } else {
                assertEquals(extras, geometry.part(part, PART_FIRST_EXTRA));
                extras += count;
            }
            int first = geometry.part(part, PART_FIRST_INDEX);
            int indexCount = geometry.part(part, PART_INDEX_COUNT);
            assertEquals(0, indexCount % 3);
            for (int i = first; i < first + indexCount; ++i)
                assertTrue(geometry.indices()[i] >= 0 && geometry.indices()[i] < count);
            assertTrue(geometry.part(part, PART_ELEMENT) < geometry.elementCount());
            vertices += count;
            indices += indexCount;
        }
        assertEquals(geometry.vertexCount(), vertices);
        assertEquals(geometry.extrusions().length / 4, extras);
        assertEquals(geometry.indexCount(), indices);
        // Layers: non empty contiguous ranges nested like the tree, a parent before its children, each element in its
        // innermost layer
        for (int l = 0; l < geometry.layerCount(); ++l) {
            SVGGeometry.Layer layer = geometry.layer(l);
            assertTrue(layer.firstElement() < layer.endElement() && layer.endElement() <= geometry.elementCount());
            assertTrue(layer.opacity() >= 0f && layer.opacity() < 1f);
            assertTrue(layer.parent() < l);
            if (layer.parent() >= 0) {
                SVGGeometry.Layer parent = geometry.layer(layer.parent());
                assertTrue(parent.firstElement() <= layer.firstElement() && layer.endElement() <= parent.endElement());
            }
        }
        for (int e = 0; e < geometry.elementCount(); ++e) {
            int innermost = -1;
            for (int l = 0; l < geometry.layerCount(); ++l)
                if (geometry.layer(l).firstElement() <= e && e < geometry.layer(l).endElement())
                    innermost = l;
            assertEquals(innermost, geometry.element(e).layer(), "layer of element " + e);
        }
    }

    /*
     * The static vertices of the GPU: per part, its vertices with their extrusion and coverage (a fill: none, inside,
     * no limit), its kind and paint, its stroke width, its element and its local gradient + 1; the indices of the level
     * relative to its first vertex
     */
    @Test
    void staticVerticesHoldEveryPartOfTheLevel() {
        SVGGeometry geometry = build("<defs><linearGradient id='g'><stop offset='0' stop-color='#ff0000'/>"
                + "<stop offset='1' stop-color='#0000ff'/></linearGradient></defs>"
                + "<rect width='10' height='10' fill='url(#g)' stroke='black' stroke-width='2'/>"
                + "<path d='M0 20H30' stroke='blue' stroke-width='3' vector-effect='non-scaling-stroke'/>", 0);
        ByteBuffer vertices = geometry.staticVertices();
        IntBuffer indices = geometry.staticIndices();
        assertEquals(geometry.vertexCount() * SVGGeometry.STATIC_VERTEX_BYTES, vertices.capacity());
        assertEquals(geometry.indexCount(), indices.capacity());
        for (int i = 0; i < indices.capacity(); ++i)
            assertTrue(indices.get(i) >= 0 && indices.get(i) < geometry.vertexCount());

        boolean pixelStroke = false;
        for (int part = 0; part < geometry.partCount(); ++part) {
            int kind = geometry.part(part, SVGGeometry.PART_KIND);
            int element = geometry.part(part, SVGGeometry.PART_ELEMENT);
            int first = geometry.part(part, SVGGeometry.PART_FIRST_VERTEX);
            int count = geometry.part(part, SVGGeometry.PART_VERTEX_COUNT);
            int extra = geometry.part(part, SVGGeometry.PART_FIRST_EXTRA);
            int firstIndex = geometry.part(part, SVGGeometry.PART_FIRST_INDEX);
            SVGGeometry.Element shape = geometry.element(element);
            for (int v = 0; v < count; ++v) {
                int at = (first + v) * SVGGeometry.STATIC_VERTEX_BYTES;
                assertEquals(geometry.bases()[(first + v) * 2], vertices.getFloat(at));
                assertEquals(geometry.bases()[(first + v) * 2 + 1], vertices.getFloat(at + 4));
                if (extra < 0) {
                    assertEquals(0f, vertices.getFloat(at + 8));
                    assertEquals(-1f, vertices.getFloat(at + 24 + 8));
                } else {
                    assertEquals(geometry.extrusions()[(extra + v) * 4], vertices.getFloat(at + 8));
                    assertEquals(geometry.coverages()[(extra + v) * 4 + 3], vertices.getFloat(at + 24 + 12));
                }
                assertEquals(SVGGeometry.ShaderKind(kind), vertices.getFloat(at + 40));
                float paint = vertices.getFloat(at + 44);
                assertEquals(SVGGeometry.PaintsStroke(kind), paint > 0f);
                pixelStroke |= paint == SVGGeometry.PAINT_STROKE_PIXELS;
                assertEquals(kind == SVGGeometry.KIND_STROKE ? shape.strokeWidth() : 0f, vertices.getFloat(at + 48));
                assertEquals(element, vertices.getInt(at + 52));
                assertEquals(shape.gradient(kind) + 1, vertices.getInt(at + 56));
            }
            for (int i = 0; i < geometry.part(part, SVGGeometry.PART_INDEX_COUNT); ++i)
                assertEquals(first + geometry.indices()[firstIndex + i], indices.get(firstIndex + i));
        }
        assertTrue(pixelStroke);
        // The rows of the gradient table put in: the local gradient 0 at the row 5
        geometry.putGradientRows(new int[]{5});
        for (int v = 0; v < geometry.vertexCount(); ++v) {
            int gradient = vertices.getInt(v * SVGGeometry.STATIC_VERTEX_BYTES + 56);
            assertTrue(gradient == 0 || gradient == 6, "gradient " + gradient);
        }
        // Without rows (the table full): the average colors
        geometry.putGradientRows(null);
        for (int v = 0; v < geometry.vertexCount(); ++v)
            assertEquals(0, vertices.getInt(v * SVGGeometry.STATIC_VERTEX_BYTES + 56));
    }
}
