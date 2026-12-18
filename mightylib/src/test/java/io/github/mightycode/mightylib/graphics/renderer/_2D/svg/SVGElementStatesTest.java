package io.github.mightycode.mightylib.graphics.renderer._2D.svg;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometry;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometryBuilder;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGHandleValues;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGInstanceOverrides;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGTimeline;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGTimelineState;
import io.github.mightycode.mightylib.resources.svg.SVGTestAccess;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Matrix3x2f;
import org.joml.Vector2f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

// The handles of a renderer composed on a geometry, without GL: transformations, colors, visibility, resolution
class SVGElementStatesTest {
    private static final float EPSILON = 1e-3f;

    private final SVGGeometryBuilder builder = new SVGGeometryBuilder();
    private final SVGElementStates states = new SVGElementStates();
    private final List<LogEntry> warnings = new CopyOnWriteArrayList<>();
    private final ILogListener listener = entry -> {
        if (entry.level() == ELogLevel.WARNING || entry.level() == ELogLevel.ERROR)
            warnings.add(entry);
    };

    @BeforeEach
    void listen() {
        Logger.AddListener(listener);
    }

    @AfterEach
    void stopListening() {
        Logger.RemoveListener(listener);
    }

    private SVGGeometry geometry(String body) {
        return builder.build(SVGTestAccess.readBody(body), 0, "test");
    }

    // A point of the space of the element moved into the root by the composed transformation
    private Vector2f moved(int element, float x, float y) {
        float[] m = states.matrices();
        int at = element * 6;
        return new Vector2f(m[at] * x + m[at + 2] * y + m[at + 4], m[at + 1] * x + m[at + 3] * y + m[at + 5]);
    }

    private static void assertPoint(float x, float y, Vector2f actual) {
        assertEquals(x, actual.x, EPSILON, actual.toString());
        assertEquals(y, actual.y, EPSILON, actual.toString());
    }

    @Test
    void rotationAroundTheCenterOfTheBox() {
        SVGGeometry geometry = geometry("<rect id='r' x='10' y='10' width='20' height='10'/>");
        states.get("r").setRotation((float) (Math.PI / 2));
        states.update(geometry, null);
        // The center (20, 15) stays, the corner (10, 10) turns a quarter clockwise on screen around it
        assertPoint(20, 15, moved(0, 20, 15));
        assertPoint(25, 5, moved(0, 10, 10));
        assertTrue(states.drawn(0));
        assertTrue(states.get("r").isResolved());
    }

    @Test
    void nestedHandlesGiveWhatTheFileWouldWrite() {
        // A: the file as it is, moved by handles; B: the same transformations written in the file
        SVGGeometry a = geometry("<g id='g' transform='translate(5 0)'><rect id='c' x='1' y='1' width='2'"
                + " height='2' transform='rotate(10)'/></g>");
        SVGGeometry b = geometry("<g transform='translate(7 -1) rotate(30) translate(5 0)'><rect x='1' y='1'"
                + " width='2' height='2' transform='translate(2 3) scale(2 0.5) rotate(10)'/></g>");
        states.get("g").setPivot(0, 0).setRotation((float) Math.toRadians(30)).setPosition(7, -1);
        states.get("c").setPivot(0, 0).setScale(2, 0.5f).setPosition(2, 3);
        states.update(a, null);
        Matrix3x2f expected = new Matrix3x2f(b.element(0).transform());
        for (float[] point : new float[][]{{0, 0}, {1, 0}, {0, 1}, {3, 2}}) {
            Vector2f want = expected.transformPosition(point[0], point[1], new Vector2f());
            assertPoint(want.x, want.y, moved(0, point[0], point[1]));
        }
    }

    @Test
    void setTransformThenThePosition() {
        SVGGeometry geometry = geometry("<rect id='r' width='2' height='2'/>");
        states.get("r").setTransform(new Matrix3x2f().scale(3));
        states.update(geometry, null);
        assertPoint(6, 6, moved(0, 2, 2));
        // Position, rotation and scale apply after the matrix; setTransform sets them back to none
        states.get("r").setPosition(1, 0);
        states.update(geometry, null);
        assertPoint(7, 6, moved(0, 2, 2));
        states.get("r").setTransform(null);
        states.update(geometry, null);
        assertPoint(2, 2, moved(0, 2, 2));
        assertEquals(0, states.get("r").getX());
    }

    @Test
    void copiesByUseFollowTheirOriginal() {
        SVGGeometry geometry = geometry("<defs><g id='eye'><circle r='1'/></g></defs>"
                + "<use id='left' href='#eye' x='10'/><use id='right' href='#eye' x='20'/>");
        states.get("eye").setPosition(0, 5);
        states.update(geometry, null);
        assertPoint(10, 5, moved(0, 0, 0));
        assertPoint(20, 5, moved(1, 0, 0));
        // One copy only: the id of its <use>
        states.get("right").setPosition(1, 0);
        states.update(geometry, null);
        assertPoint(10, 5, moved(0, 0, 0));
        assertPoint(21, 5, moved(1, 0, 0));
    }

    @Test
    void theInnermostColorWinsAndNoneStaysNone() {
        SVGGeometry geometry = geometry("<g id='outer'><rect id='inner' width='1' height='1' fill='red'/>"
                + "<rect width='1' height='1' fill='blue' stroke='black'/><rect width='1' height='1' fill='none'"
                + " stroke='black'/></g>");
        states.get("outer").setFillColor(new Color4f(0, 1, 0, 1));
        states.get("inner").setFillColor(new Color4f(1, 1, 1, 1));
        states.update(geometry, null);
        assertEquals(0xFFFFFFFF, states.replacement(0, false));
        assertEquals(0x00FF00FF, states.replacement(1, false));
        assertTrue(states.replaced(1, false));
        assertFalse(states.replaced(1, true));
        // No fill: nothing replaced
        assertFalse(states.replaced(2, false));
        states.get("inner").clearFillColor();
        states.update(geometry, null);
        assertEquals(0x00FF00FF, states.replacement(0, false));
        assertNull(states.get("inner").getFillColor());
    }

    @Test
    void tintsAndOpacitiesMultiplied() {
        SVGGeometry geometry = geometry("<g id='outer'><rect id='inner' width='1' height='1'/></g>");
        states.get("outer").setTint(new Color4f(0.5f, 1, 1, 0.5f)).setOpacity(0.5f);
        states.get("inner").setTint(new Color4f(0.5f, 0.25f, 1, 1)).setOpacity(0.8f);
        states.update(geometry, null);
        assertEquals(0.25f, states.factor(0, 0), EPSILON);
        assertEquals(0.25f, states.factor(0, 1), EPSILON);
        assertEquals(1f, states.factor(0, 2), EPSILON);
        assertEquals(0.5f * 0.5f * 0.8f, states.factor(0, 3), EPSILON);
        assertThrows(IllegalArgumentException.class, () -> states.get("inner").setOpacity(2f));
    }

    @Test
    void visibilityOfTheChain() {
        SVGGeometry geometry = geometry("<g id='group'><rect id='child' width='1' height='1'/></g>"
                + "<g id='alert' display='none'><rect width='1' height='1'/></g>"
                + "<g id='layer' visibility='hidden'><rect id='inLayer' width='1' height='1'/></g>");
        states.get("group");
        states.update(geometry, null);
        assertTrue(states.drawn(0));
        assertFalse(states.drawn(1));
        assertFalse(states.drawn(2));
        assertFalse(states.get("alert").isVisible());
        assertFalse(states.get("layer").isVisible());

        // A hidden group hides its children, even one shown
        states.get("group").setVisible(false);
        states.get("child").setVisible(true);
        // display: none and visibility: hidden of the file shown by their handle
        states.get("alert").setVisible(true);
        states.get("layer").setVisible(true);
        states.update(geometry, null);
        assertFalse(states.drawn(0));
        assertTrue(states.drawn(1));
        assertTrue(states.drawn(2));
        assertTrue(states.get("layer").isVisible());

        // Hidden by its group's handle in turn
        states.get("group").setVisible(true);
        states.get("layer").reset();
        states.update(geometry, null);
        assertTrue(states.drawn(0));
        assertFalse(states.drawn(2));
        // The shape shown by itself, though its group hides it by its visibility (inherited, as in the DOM)
        states.get("inLayer").setVisible(true);
        states.update(geometry, null);
        assertTrue(states.drawn(2));
        // The visibility of the file back
        states.get("inLayer").clearVisible();
        states.get("alert").clearVisible();
        states.update(geometry, null);
        assertFalse(states.drawn(1));
        assertFalse(states.drawn(2));
        assertFalse(states.get("alert").isVisible());
    }

    @Test
    void aVisibleGroupKeepsTheHiddenVisibilityOfItsContent() {
        // Hidden without an id: never built, a group above showing itself does not show it (like the DOM)
        SVGGeometry geometry = geometry("<g id='robot'><rect width='1' height='1'/>"
                + "<rect width='1' height='1' visibility='hidden'/></g>");
        assertEquals(1, geometry.elementCount());
        SVGElementState robot = states.get("robot");
        robot.setVisible(false);
        states.update(geometry, null);
        assertFalse(states.drawn(0));
        robot.setVisible(true);
        states.update(geometry, null);
        assertTrue(states.drawn(0));
    }

    @Test
    void resolvedAgainOnAnotherDocument() {
        SVGGeometry first = geometry("<rect id='arm' width='1' height='1'/>");
        SVGElementState arm = states.get("arm").setPosition(3, 0);
        assertFalse(arm.isResolved());
        states.update(first, null);
        assertTrue(arm.isResolved());
        assertSame(arm, states.get("arm"));

        // Another document with the id: the same state applies
        SVGGeometry second = geometry("<rect width='5' height='5'/><rect id='arm' width='1' height='1'/>");
        states.update(second, null);
        assertTrue(arm.isResolved());
        assertPoint(3, 0, moved(1, 0, 0));
        assertPoint(0, 0, moved(0, 0, 0));
        assertTrue(warnings.isEmpty(), warnings.toString());

        // Without the id: a handle that does nothing, one WARNING by document
        SVGGeometry third = geometry("<rect width='5' height='5'/>");
        states.update(third, null);
        assertFalse(arm.isResolved());
        assertPoint(0, 0, moved(0, 0, 0));
        SVGGeometry thirdFiner = builder.build(third.document(), 4, "test");
        states.update(thirdFiner, null);
        assertEquals(1, warnings.size(), warnings.toString());
        assertTrue(warnings.get(0).message().contains("\"arm\""), warnings.get(0).message());
        assertEquals(Logger.CATEGORY_RESOURCES, warnings.get(0).category());
        // Keeps its state
        assertEquals(3, arm.getX());

        // In the file but under display: none of a group without id: never built, the WARNING says so
        states.update(geometry("<g display='none'><rect id='arm' width='1' height='1'/></g>"), null);
        assertFalse(arm.isResolved());
        assertEquals(2, warnings.size(), warnings.toString());
        assertTrue(warnings.get(1).message().contains("display: none of a group without id"),
                warnings.get(1).message());
    }

    @Test
    void composedOnlyWhenSomethingChanged() {
        SVGGeometry geometry = geometry("<rect id='r' width='1' height='1'/>");
        SVGElementState handle = states.get("r");
        assertTrue(states.update(geometry, null));
        int version = states.version();
        assertFalse(states.update(geometry, null));
        // The same value again changes nothing
        handle.setPosition(0, 0).setOpacity(1f).setScale(1f).setTransform(null).reset().clearVisible();
        assertFalse(states.update(geometry, null));
        assertEquals(version, states.version());
        handle.setPosition(1, 0);
        assertTrue(states.update(geometry, null));
        assertEquals(version + 1, states.version());

        // Colors and matrices given again each frame: composed once
        Color4f red = new Color4f(1, 0, 0, 1);
        Matrix3x2f matrix = new Matrix3x2f().translate(2, 3);
        handle.setFillColor(red).setStrokeColor(red).setTint(red).setTransform(matrix);
        assertTrue(states.update(geometry, null));
        Color4f redAgain = new Color4f(1, 0, 0, 1);
        handle.setFillColor(redAgain).setStrokeColor(redAgain).setTint(redAgain)
                .setTransform(new Matrix3x2f(matrix));
        assertFalse(states.update(geometry, null));
        handle.reset();
        assertTrue(states.update(geometry, null));
        handle.reset();
        assertFalse(states.update(geometry, null));
    }

    @Test
    void scaleForTheLevelAndBoxOfTheMovedElements() {
        SVGGeometry geometry = geometry("<g id='arm'><rect width='10' height='10'/></g><rect id='r' x='20' y='0'"
                + " width='10' height='10'/>");
        states.get("arm").setScale(3f);
        states.get("r").setScale(0.5f);
        states.get("r").setPosition(100, 0);
        states.update(geometry, null);
        assertEquals(3f, states.largestScale(), EPSILON);
        // The arm grown around its center (5, 5): from -10 to 20; r moved to x 122.5 to 127.5
        assertTrue(states.boxMoved());
        assertEquals(-10f, states.boxMinX(), 0.1f);
        assertEquals(-10f, states.boxMinY(), 0.1f);
        assertEquals(127.5f, states.boxMaxX(), 0.1f);
        assertEquals(20f, states.boxMaxY(), 0.1f);

        // Shrunk only: the level of the file
        states.get("arm").setScale(0.5f);
        states.update(geometry, null);
        assertEquals(1f, states.largestScale(), EPSILON);
    }

    @Test
    void theScaleMeasuredOnTheTreeBeforeAnyGeometryIsTheComposedOne() {
        // Nested handles under a stretched and turned parent, a copy by <use>
        SVGGeometry geometry = geometry("<g transform='scale(3 1) rotate(20)'><g id='outer'><rect id='inner'"
                + " width='4' height='2'/></g></g><use href='#inner' x='50'/>");
        states.get("outer").setScale(2f, 1f).setRotation(0.4f);
        states.get("inner").setScale(1.5f);
        states.prepare(geometry.document());
        float measured = states.largestScale();
        assertTrue(measured > 2f, String.valueOf(measured));
        states.update(geometry, null);
        assertEquals(states.largestScale(), measured, 1e-3f);
        // Once a geometry of the document is known: composed on it
        states.get("inner").setScale(1f);
        states.prepare(geometry.document());
        assertTrue(states.largestScale() < measured);
    }

    @Test
    void movedUnderAClippedGroupNeedsItsOwnGeometry() {
        SVGGeometry geometry = geometry("<clipPath id='c'><rect width='5' height='5'/></clipPath>"
                + "<g id='group' clip-path='url(#c)'><rect id='inside' width='10' height='10'/>"
                + "<rect width='2' height='2'/></g><rect id='own' width='10' height='10' clip-path='url(#c)'/>");
        SVGInstanceOverrides overrides = states.overrides();
        // Its own clip, or the clipped group moved whole: the clip follows, the shared geometry is right
        states.get("own").setPosition(1, 0);
        states.get("group").setRotation(0.5f);
        states.update(geometry, null);
        assertEquals(0, overrides.instanceCount());
        // Moved inside the clipped group: its element only
        states.get("inside").setPosition(1, 0);
        states.update(geometry, null);
        assertTrue(overrides.isInstance(0));
        assertFalse(overrides.isInstance(1));
        assertEquals(1, overrides.instanceCount());
        int version = overrides.version();
        // The group moved again: the same place in the clip, nothing to build again
        states.get("group").setPosition(30, 0);
        states.update(geometry, null);
        assertEquals(version, overrides.version());
        states.get("inside").setPosition(2, 0);
        states.update(geometry, null);
        assertEquals(version + 1, overrides.version());
        assertTrue(warnings.isEmpty(), warnings.toString());
    }

    @Test
    void aMovedClipPathRebuildsEveryNodeItCuts() {
        SVGGeometry geometry = geometry("<clipPath id='c'><rect id='cr' width='5' height='5'/></clipPath>"
                + "<rect width='10' height='10' clip-path='url(#c)'/><rect width='1' height='1'/>"
                + "<rect y='20' width='10' height='10' clip-path='url(#c)'/>");
        SVGInstanceOverrides overrides = states.overrides();
        SVGElementState clip = states.get("c");
        states.update(geometry, null);
        assertTrue(clip.isResolved());
        assertEquals(0, overrides.instanceCount());
        clip.setPosition(2, 0);
        states.update(geometry, null);
        assertTrue(overrides.isInstance(0));
        assertFalse(overrides.isInstance(1));
        assertTrue(overrides.isInstance(2));
        // The handle alone, in the space of the clip path: not composed, nor widening the box of the file
        int node = geometry.nodesOf("c")[0];
        assertEquals(2f, overrides.nodeLocals()[node * 6 + 4], EPSILON);
        assertFalse(states.boxMoved());
        assertEquals(1f, states.largestScale(), EPSILON);
        // A shape of the clip path moves it too
        clip.reset();
        states.get("cr").setRotation(0.3f);
        states.update(geometry, null);
        assertEquals(2, overrides.instanceCount());
        // Only the transformation acts on a clip: one WARNING by handle
        clip.setOpacity(0.5f);
        states.update(geometry, null);
        clip.setOpacity(0.25f);
        states.update(geometry, null);
        assertEquals(1, warnings.size(), warnings.toString());
        assertTrue(warnings.get(0).message().contains("clip path"), warnings.get(0).message());
    }

    @Test
    void theInnermostTrimWinsOnStrokesOnly() {
        SVGGeometry geometry = geometry("<g id='g'><path id='a' d='M0 0 L10 0' stroke='black'/>"
                + "<path id='b' d='M0 5 L10 5' stroke='black'/><rect id='fill' width='5' height='5'/></g>");
        states.get("g").setTrim(0, 0.5f);
        states.get("b").setTrim(0.4f, 0.2f).setTrimOffset(3f).setTrimMode(ESVGTrimMode.EACH);
        states.update(geometry, null);
        SVGInstanceOverrides overrides = states.overrides();
        int g = geometry.nodesOf("g")[0], b = geometry.nodesOf("b")[0];
        assertEquals(g, overrides.trimNode(0));
        assertEquals(0.5f, overrides.trimEnd(0));
        assertFalse(overrides.trimEach(0));
        assertEquals(b, overrides.trimNode(1));
        // As given: PolylineTrim swaps them
        assertEquals(0.4f, overrides.trimStart(1));
        assertEquals(3f, overrides.trimOffset(1));
        assertTrue(overrides.trimEach(1));
        // A shape without stroke: no trim, its own geometry not needed
        assertEquals(-1, overrides.trimNode(2));
        assertTrue(overrides.isInstance(0));
        assertTrue(overrides.isInstance(1));
        assertFalse(overrides.isInstance(2));
        assertEquals(2, overrides.instanceCount());

        // A trim that keeps the whole stroke needs no geometry; one that keeps nothing does
        states.get("b").clearTrim();
        states.get("g").setTrim(-1f, 2f);
        states.update(geometry, null);
        assertEquals(0, overrides.instanceCount());
        assertEquals(g, overrides.trimNode(1));
        states.get("g").setTrim(0.3f, 0.3f);
        states.update(geometry, null);
        assertEquals(2, overrides.instanceCount());
    }

    @Test
    void dashOffsetOfDashedStrokesOnly() {
        SVGGeometry geometry = geometry("<g id='g'><path d='M0 0 L10 0' stroke='black' stroke-dasharray='2'"
                + " stroke-dashoffset='1'/><path d='M0 5 L10 5' stroke='black'/></g>");
        SVGInstanceOverrides overrides = states.overrides();
        // The offset of the file: the shared geometry is right
        states.get("g").setDashOffset(1f);
        states.update(geometry, null);
        assertTrue(overrides.dashOffsetSet(0));
        assertFalse(overrides.isInstance(0));
        assertFalse(overrides.dashOffsetSet(1));
        states.get("g").setDashOffset(1.5f);
        states.update(geometry, null);
        assertTrue(overrides.isInstance(0));
        assertEquals(1.5f, overrides.dashOffset(0));
        assertFalse(overrides.isInstance(1));
    }

    @Test
    void hiddenElementsNeedNoGeometry() {
        SVGGeometry geometry = geometry("<path id='p' d='M0 0 L10 0' stroke='black'/>");
        states.get("p").setTrim(0, 0.5f).setVisible(false);
        states.update(geometry, null);
        assertEquals(0, states.overrides().instanceCount());
        states.get("p").clearVisible();
        states.update(geometry, null);
        assertEquals(1, states.overrides().instanceCount());
    }

    @Test
    void theOverridesChangeOnlyWithWhatTheGeometryIsBuiltFrom() {
        SVGGeometry geometry = geometry("<path id='p' d='M0 0 L10 0' stroke='black'/>");
        SVGElementState handle = states.get("p").setTrim(0, 0.5f);
        states.update(geometry, null);
        int version = states.overrides().version();
        // The same values again: nothing composed
        handle.setTrim(0, 0.5f).setTrimOffset(0f).setTrimMode(ESVGTrimMode.SEQUENCE).clearDashOffset();
        assertFalse(states.update(geometry, null));
        // A move is composed but needs no new geometry
        handle.setPosition(3, 0);
        assertTrue(states.update(geometry, null));
        assertEquals(version, states.overrides().version());
        handle.setTrimOffset(0.25f);
        assertTrue(states.update(geometry, null));
        assertEquals(version + 1, states.overrides().version());
        handle.reset();
        assertFalse(handle.isTrimSet());
        assertEquals(1f, handle.getTrimEnd());
        assertEquals(ESVGTrimMode.SEQUENCE, handle.getTrimMode());
        states.update(geometry, null);
        assertEquals(0, states.overrides().instanceCount());
        assertThrows(IllegalArgumentException.class, () -> handle.setTrim(Float.NaN, 1));
        assertThrows(IllegalArgumentException.class, () -> handle.setTrimOffset(Float.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> handle.setTrimMode(null));
        assertThrows(IllegalArgumentException.class, () -> handle.setDashOffset(Float.NaN));
    }

    @Test
    void anAnimatedTrimAllocatesNothing() {
        SVGGeometry geometry = geometry("<g id='g'><path d='M0 0 L10 0' stroke='black' stroke-dasharray='2'/>"
                + "<path d='M0 5 L10 5' stroke='black'/></g>");
        SVGElementState handle = states.get("g");
        handle.setTrim(0, 0.5f).setDashOffset(1f);
        states.update(geometry, null);
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; i++) {
                handle.setTrim(0, (i % 100) * 0.01f).setDashOffset(i * 0.1f);
                states.update(geometry, null);
            }
        }, 500);
    }

    @Test
    void resetGivesTheFileBack() {
        SVGElementState handle = states.get("x").setPosition(1, 2).setRotation(1f).setScale(2f).setPivot(3, 4)
                .setOpacity(0.5f).setVisible(false).setFillColor(new Color4f(1, 0, 0, 1))
                .setStrokeColor(new Color4f(0, 1, 0, 1)).setTint(new Color4f(0, 0, 1, 1)).setTrim(0, 0.5f)
                .setDashOffset(2f);
        assertEquals(1f, handle.getRotation());
        assertTrue(handle.isPivotSet());
        handle.reset();
        assertEquals(0f, handle.getX());
        assertEquals(1f, handle.getScaleX());
        assertFalse(handle.isPivotSet());
        assertEquals(1f, handle.getOpacity());
        assertTrue(handle.isVisible());
        assertNull(handle.getFillColor());
        assertNull(handle.getStrokeColor());
        assertNull(handle.getTint());
        assertFalse(handle.isTrimSet());
        assertFalse(handle.isDashOffsetSet());
        assertEquals(0f, handle.getDashOffset());
        assertEquals("x", handle.id());
    }

    // As the file while no handle changes anything (a pivot alone included); each change counted and told
    @Test
    void atTheFileStateAndTheVersionOfTheHandles() {
        int[] told = {0};
        states.setListener(() -> ++told[0]);
        assertTrue(states.atFileState(), "no handle");
        SVGElementState handle = states.get("r");
        handle.setPivot(1, 1);
        assertTrue(states.atFileState(), "a pivot alone changes nothing");
        int version = states.handlesVersion();
        handle.setRotation(0.5f);
        assertFalse(states.atFileState());
        assertTrue(states.handlesVersion() > version);
        assertEquals(states.handlesVersion(), told[0], "the listener told at each change");
        handle.reset();
        assertTrue(states.atFileState(), "reset: the file again");
        handle.setTint(new Color4f(1, 1, 1, 1));
        assertFalse(states.atFileState(), "a tint set, even white");
        handle.reset();
        handle.setVisible(false);
        assertFalse(states.atFileState());
    }

    // A group faded by a handle is a layer (exact where its shapes overlap); a shape faded alone is not
    @Test
    void aGroupFadedByAHandleIsALayer() {
        SVGGeometry geometry = geometry("<g id='g'><rect width='4' height='4'/><rect x='2' width='4' height='4'/>"
                + "</g><rect id='s' x='8' width='4' height='4'/>");
        states.get("g").setOpacity(0.5f);
        states.get("s").setOpacity(0.25f);
        states.update(geometry, null);
        assertEquals(1, states.handleLayerCount());
        assertEquals(0, states.handleLayerFirst(0));
        assertEquals(2, states.handleLayerEnd(0));
        assertEquals(0.5f, states.handleLayerOpacity(0), EPSILON);
        // The whole factor for the vector draw, without the layer in a texture
        assertEquals(0.5f, states.factor(0, 3), EPSILON);
        assertEquals(1f, states.alphaInLayer(0), EPSILON);
        assertEquals(1f, states.alphaInLayer(1), EPSILON);
        assertEquals(0.25f, states.alphaInLayer(2), EPSILON);
        states.get("g").setOpacity(1f);
        states.update(geometry, null);
        assertEquals(0, states.handleLayerCount(), "no layer at an opacity of 1");
    }

    // More layers than the first arrays hold: grown, in the order of the document
    @Test
    void manyFadedGroups() {
        StringBuilder body = new StringBuilder();
        for (int i = 0; i < 6; ++i)
            body.append("<g id='g").append(i).append("'><rect x='").append(i * 5)
                    .append("' width='4' height='4'/></g>");
        SVGGeometry geometry = geometry(body.toString());
        for (int i = 0; i < 6; ++i)
            states.get("g" + i).setOpacity(0.1f * (i + 1));
        states.update(geometry, null);
        assertEquals(6, states.handleLayerCount());
        for (int i = 0; i < 6; ++i) {
            assertEquals(i, states.handleLayerFirst(i));
            assertEquals(i + 1, states.handleLayerEnd(i));
            assertEquals(0.1f * (i + 1), states.handleLayerOpacity(i), EPSILON);
        }
    }

    // ---- Animations of the file under the handles ----

    // The animations of the geometry at a time, given to the handles and composed
    private SVGTimelineState animate(SVGGeometry geometry, float time) {
        SVGTimelineState play = SVGTimeline.of(geometry.document()).newState();
        play.seek(time);
        play.evaluate(time);
        states.setAnimation(play);
        states.animationChanged(true);
        states.update(geometry, null);
        return play;
    }

    private void assertSameMatrices(SVGGeometry written, int element) {
        SVGElementStates file = new SVGElementStates();
        file.get("unused");
        file.update(written, null);
        for (int k = 0; k < 6; k++)
            assertEquals(file.matrices()[element * 6 + k], states.matrices()[element * 6 + k], EPSILON, "m" + k);
    }

    @Test
    void animatedPoseThenRelativeHandle() {
        SVGGeometry geometry = geometry("<g id='g' transform='translate(5 5)'><rect id='r' width='10' height='10'"
                + " transform='scale(2)'><animateTransform attributeName='transform' type='translate' from='0 0'"
                + " to='20 0' dur='1s' additive='sum'/></rect></g>");
        animate(geometry, 0.5f);
        // As written: scale(2) then translate(10, 0) in the space of the rect
        assertSameMatrices(geometry("<g transform='translate(5 5)'><rect width='10' height='10'"
                + " transform='scale(2) translate(10 0)'/></g>"), 0);
        // A handle moves the animated pose, in the space of the parent
        states.get("r").setPosition(0, 7);
        states.update(geometry, null);
        assertSameMatrices(geometry("<g transform='translate(5 5)'><rect width='10' height='10'"
                + " transform='translate(0 7) scale(2) translate(10 0)'/></g>"), 0);
        // The box holds the animated poses: up to x = 5 + 2 × (20 + 10)
        assertTrue(states.boxMoved());
        assertTrue(states.boxMaxX() >= 65 - EPSILON, String.valueOf(states.boxMaxX()));
    }

    @Test
    void inheritedPropertyAnimatedOnAGroup() {
        SVGGeometry geometry = geometry("<g fill='red' visibility='visible'><animate attributeName='fill' from='red'"
                + " to='blue' dur='1s'/><set attributeName='visibility' to='hidden' begin='2s'/>"
                + "<rect id='a' width='1' height='1'/><rect id='b' fill='green' width='1' height='1'/>"
                + "<rect id='c' visibility='visible' width='1' height='1'/></g>");
        animate(geometry, 0.5f);
        assertTrue(states.replaced(0, false));
        assertEquals(0x800080FF, states.replacement(0, false));
        // b declares its fill: not animated
        assertFalse(states.replaced(1, false));
        animate(geometry, 2.5f);
        assertFalse(states.drawn(0));
        assertFalse(states.drawn(1));
        // c declares its visibility
        assertTrue(states.drawn(2));
        // A handle color wins over the animation
        states.get("a").setFillColor(new Color4f(0, 1, 0, 1));
        animate(geometry, 0.5f);
        assertEquals(0x00FF00FF, states.replacement(0, false));
    }

    @Test
    void animatedDisplayShowsAHiddenNode() {
        SVGGeometry geometry = geometry("<g display='none'><set attributeName='display' to='inline' begin='1s'/>"
                + "<rect width='1' height='1'/></g><rect width='1' height='1' visibility='hidden'>"
                + "<set attributeName='visibility' to='visible' begin='1s'/></rect>");
        assertEquals(2, geometry.elementCount());
        animate(geometry, 0.5f);
        assertFalse(states.drawn(0));
        assertFalse(states.drawn(1));
        animate(geometry, 1.5f);
        assertTrue(states.drawn(0));
        assertTrue(states.drawn(1));
    }

    @Test
    void animatedOpacitiesAreNotInTheGeometry() {
        SVGGeometry geometry = geometry("<g opacity='0'><animate attributeName='opacity' from='0' to='1' dur='1s'"
                + " fill='freeze'/><rect width='1' height='1' fill-opacity='0.5'/></g>"
                + "<rect width='1' height='1' stroke='red' fill='none'><animate attributeName='fill' to='blue'"
                + " dur='1s'/><animate attributeName='stroke-opacity' from='1' to='0' dur='1s'/></rect>");
        // A fade in from 0: the element keeps its own opacity, the group's is applied by the composition
        assertEquals(0.5f, geometry.element(0).opacity(SVGGeometry.KIND_FILL), EPSILON);
        animate(geometry, 0.25f);
        assertEquals(0.25f, states.factor(0, 3), EPSILON);
        // A group below 1 is a layer, as for a handle
        assertEquals(1, states.handleLayerCount());
        animate(geometry, 2);
        assertEquals(1, states.factor(0, 3), EPSILON);
        assertEquals(0, states.handleLayerCount());
        // A fill none colored by an animation: built, transparent until it is active
        animate(geometry, 0.5f);
        assertTrue(states.replaced(1, false));
        assertEquals(0.5f, states.kindAlpha(1, true), EPSILON);
        assertEquals(1, states.kindAlpha(1, false), EPSILON);
        animate(geometry, 2);
        assertFalse(states.replaced(1, false));
        assertEquals(1, states.kindAlpha(1, true), EPSILON);
        assertEquals(0, geometry.element(1).fillColor() & 0xFF);
    }

    @Test
    void scaleBoundEntersTheLevelAtEveryFrame() {
        SVGGeometry geometry = geometry("<g><animateTransform attributeName='transform' type='scale' values='1;3;1'"
                + " dur='1s' repeatCount='indefinite'/><rect width='1' height='1'/></g>");
        for (float t = 0; t < 1; t += 0.1f) {
            animate(geometry, t);
            assertEquals(3, states.largestScale(), EPSILON, "at " + t);
        }
        assertFalse(states.atFileState());
    }

    @Test
    void animatedDashOffsetNeedsAnInstance() {
        SVGGeometry geometry = geometry("<path d='M0 0 H100' stroke='black' stroke-dasharray='5 5'>"
                + "<animate attributeName='stroke-dashoffset' from='0' to='10' dur='1s'/></path>");
        animate(geometry, 0.5f);
        assertTrue(states.overrides().isInstance(0));
        assertTrue(states.setsTrimOrDashes());
        animate(geometry, 2);
        assertFalse(states.overrides().isInstance(0));
    }

    // A handle that shows a node wins over an animation that hides it
    @Test
    void aHandleShowsWhatAnAnimationHides() {
        SVGGeometry geometry = geometry("<g id='g'><set attributeName='visibility' to='hidden'/>"
                + "<rect width='1' height='1'/></g>");
        animate(geometry, 0.5f);
        assertFalse(states.drawn(0));
        states.get("g").setVisible(true);
        states.update(geometry, null);
        assertTrue(states.drawn(0));
    }

    // A handle turns a node that an animation moves on itself: its pivot moved by the animation
    @Test
    void theHandleOfAMovingNodeTurnsAroundWhereItIs() {
        SVGGeometry geometry = geometry("<rect id='ship' x='-1' y='-1' width='2' height='2'>"
                + "<animateMotion values='0,0;20,0' dur='1s'/></rect>");
        animate(geometry, 0.5f);
        assertPoint(11, 0, moved(0, 1, 0));
        states.get("ship").setRotation((float) (Math.PI / 2));
        states.update(geometry, null);
        assertPoint(10, 0, moved(0, 0, 0));
        assertPoint(10, 1, moved(0, 1, 0));
    }

    // ---- Values of the handles (key of a shared image) ----

    @Test
    void theSameValuesGiveTheSameSignatureWhateverTheOrderOfTheHandles() {
        SVGElementStates other = new SVGElementStates();
        states.get("a").setOpacity(0.5f);
        states.get("b").setVisible(false);
        other.get("b").setVisible(false);
        other.get("a").setOpacity(0.5f);

        assertEquals(2, states.values().count());
        assertEquals(states.values(), other.values());
        assertEquals(states.values().hashCode(), other.values().hashCode());
    }

    @Test
    void anotherValueGivesAnotherSignature() {
        SVGElementStates other = new SVGElementStates();
        states.get("a").setFillColor(new Color4f(1, 0, 0, 1));
        other.get("a").setFillColor(new Color4f(0, 1, 0, 1));
        assertNotEquals(states.values(), other.values());

        other.get("a").setFillColor(new Color4f(1, 0, 0, 1));
        assertEquals(states.values(), other.values());
    }

    @Test
    void theSameValuesOnAnotherIdGiveAnotherSignature() {
        SVGElementStates other = new SVGElementStates();
        states.get("a").setVisible(false);
        other.get("b").setVisible(false);

        assertNotEquals(states.values(), other.values());
    }

    @Test
    void backAtTheFileStateTheSignatureIsEmpty() {
        SVGElementState handle = states.get("a").setPosition(3, 0);
        assertFalse(states.values().isEmpty());

        handle.setPosition(0, 0);
        // A handle at the state of the file is not in the signature
        states.get("b");
        assertTrue(states.values().isEmpty());
    }

    @Test
    void theSignatureIsTheSameObjectWrittenAgainAtAChange() {
        SVGElementState handle = states.get("a").setRotation(1f);
        SVGHandleValues values = states.values();
        SVGHandleValues snapshot = values.copy();
        assertSame(values, states.values());

        handle.setRotation(2f);
        assertSame(values, states.values());
        assertNotEquals(snapshot, states.values());
    }

    @Test
    void aFileThatPlaysCantShareItsImageByValue() {
        states.get("a").setVisible(false);
        assertTrue(states.shareableByValue());

        states.animationChanged(true);
        assertFalse(states.shareableByValue());

        states.animationChanged(false);
        assertTrue(states.shareableByValue());
    }
}
