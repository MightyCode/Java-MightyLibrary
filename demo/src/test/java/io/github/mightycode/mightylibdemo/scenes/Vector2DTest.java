package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EStrokeUnit;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.VectorShape2DRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.ESVGDrawMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.SVGRenderer;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.DemoTestConfig;
import io.github.mightycode.mightylibdemo.scenes.vector.ElementsZone;
import io.github.mightycode.mightylibdemo.scenes.vector.ExportsZone;
import io.github.mightycode.mightylibdemo.scenes.vector.SMILZone;
import io.github.mightycode.mightylibdemo.scenes.vector.TextureZone;
import io.github.mightycode.mightylibdemo.scenes.vector.VectorStyle;
import org.joml.Vector2f;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Vector2D with GL (tag gl, hidden window): the renderer named under the mouse in the zones of the shapes, the paths
 * and the SVG files, the tooltip at the mouse (which takes no GL reference), the key of the anti-aliasing on an SVG file and on the shapes (each one
 * given back its own), the key of the unit of the strokes, the robots of the zone elements, the files of the zone
 * instances (a geometry of their own, given back with the scene), the real exports of the zone exports (both modes,
 * the key of the layer); and the box of a moved
 * Text. The free camera of the scene is covered by FreeCamera2DComponentTest.
 */
@MightySceneTest(config = DemoTestConfig.class)
class Vector2DTest {
    private static final float EPSILON = 1e-3f;

    private static Vector2D start(SceneRunner runner) {
        runner.start("Vector2D").untilLoaded();
        Vector2D scene = assertInstanceOf(Vector2D.class, runner.scene());
        runner.frames(2);
        return scene;
    }

    // The mouse over this point of the world, the camera framed on a zone first
    private static void mouseOver(SceneRunner runner, Vector2D scene, String zone, float x, float y) {
        assertTrue(runner.execute("zone " + zone).isSuccess());
        runner.frames(2);
        Vector2f screen = scene.camera2D().worldToScreen(x, y, new Vector2f());
        runner.mouse(screen.x, screen.y).frames(3);
    }

    @Test
    void theTooltipNamesTheRendererAtTheMouse(SceneRunner runner) {
        Vector2D scene = start(runner);
        // The circle filled with a stroke: second column, first row of the zone shapes (left 40, top 90, cells of
        // 150 by 110 under a text of 56)
        mouseOver(runner, scene, "shapes", 40 + 16 + 1.5f * 150, 90 + 56 + 55);
        assertNotNull(scene.hover().hoveredLabel());
        assertTrue(scene.hover().hoveredLabel().startsWith("CircleRenderer"), scene.hover().hoveredLabel());

        // The box of the text follows the mouse (Text.setPosition), the background around it
        Vector2f mouse = scene.context().getMouseManager().pos();
        assertEquals(mouse.x + 18f, scene.hover().tooltipTextPosition().x, EPSILON);
        assertEquals(mouse.y + 18f, scene.hover().tooltipTextPosition().y, EPSILON);
        assertEquals(scene.hover().tooltipTextPosition().x - 6f, scene.hover().tooltipBackgroundPosition().x,
                EPSILON);

        // Between the shapes: the background grid of the zone
        Vector2f between = scene.camera2D().worldToScreen(40 + 16 + 2 * 150, 90 + 56 + 110, new Vector2f());
        runner.mouse(between.x, between.y).frames(3);
        assertEquals("GridRenderer", scene.hover().hoveredLabel());
        Vector2f moved = scene.context().getMouseManager().pos();
        assertEquals(moved.x + 18f, scene.hover().tooltipTextPosition().x, EPSILON);
    }

    // Without it, "leakcheck Vector2D" saw a leak or not with the place of the mouse of the user
    @Test
    void theMouseOverADrawingTakesNoGLReference(SceneRunner runner) {
        // In the corner of the view, over nothing from the first frame of the scene (its first zone starts at 40, 90)
        runner.mouse(1, 1);
        Vector2D scene = start(runner);
        assertNull(scene.hover().hoveredLabel());
        Map<String, Integer> outside = runner.leakSnapshot();

        // The circle filled with a stroke, in the zone shapes
        Vector2f circle = scene.camera2D().worldToScreen(40 + 16 + 1.5f * 150, 90 + 56 + 55, new Vector2f());
        runner.mouse(circle.x, circle.y).frames(3);
        assertNotNull(scene.hover().hoveredLabel());
        assertEquals(outside, runner.leakSnapshot());
    }

    // A path placed by its left top corner: its rectangle starts at its position
    @Test
    void theTooltipNamesAPathAndItsFillRule(SceneRunner runner) {
        Vector2D scene = start(runner);
        // The letter O (100 by 120), 30 from the left of the zone paths (left 1320, top 90) and 70 under its top
        mouseOver(runner, scene, "paths", 1320 + 30 + 5, 90 + 70 + 60);
        assertEquals("PathRenderer (EVEN_ODD)", scene.hover().hoveredLabel());

        // Left of the letter, inside the zone: nothing
        Vector2f outside = scene.camera2D().worldToScreen(1320 + 20, 90 + 70 + 60, new Vector2f());
        runner.mouse(outside.x, outside.y).frames(3);
        assertNull(scene.hover().hoveredLabel());
    }

    // A file sized by its document (known at the launch: the batch svg is loaded before)
    @Test
    void theTooltipNamesAnSVGFile(SceneRunner runner) {
        Vector2D scene = start(runner);
        // The first button (120 by 40), 30 from the left of the zone svg (left 2420, top 90) and 460 under its top
        mouseOver(runner, scene, "svg", 2420 + 30 + 60, 90 + 460 + 20);
        assertEquals("SVGRenderer (button.svg)", scene.hover().hoveredLabel());
    }

    @Test
    void theAntialiasingKeySwitchesTheSVGFilesToo(SceneRunner runner) {
        Vector2D scene = start(runner);
        SVGRenderer file = scene.svg().files().get(0);
        assertTrue(scene.style().antialiasing());
        assertTrue(file.isAntialiasing());

        runner.key(VectorStyle.ANTIALIASING_KEY, 1).frames(2);
        assertFalse(scene.style().antialiasing());
        assertFalse(file.isAntialiasing());

        runner.key(VectorStyle.ANTIALIASING_KEY, 1).frames(2);
        assertTrue(file.isAntialiasing());
    }

    // Zone elements: three robots of one file (left 3140, top 730; 175 apart from 30, 150 by 175 under 90)
    @Test
    void theRobotsHaveTheirOwnStatesTheAlertKeyAndTheTintUnderTheMouse(SceneRunner runner) {
        Vector2D scene = start(runner);
        List<SVGRenderer> robots = scene.elements().robots();
        assertEquals(3, robots.size());
        robots.forEach(robot -> assertTrue(robot.element("arm").isResolved()));
        assertFalse(robots.get(0).element("alert").isVisible());
        // Three states of one file: the green body of the second only
        assertNotNull(robots.get(1).element("body").getFillColor());
        assertNull(robots.get(0).element("body").getFillColor());

        // The arm waves
        float before = robots.get(0).element("arm").getRotation();
        runner.frames(10);
        assertNotEquals(before, robots.get(0).element("arm").getRotation());

        runner.key(ElementsZone.ALERT_KEY, 1).frames(2);
        assertTrue(scene.elements().isAlertShown());
        robots.forEach(robot -> assertTrue(robot.element("alert").isVisible()));

        // The robot under the mouse tinted, the others not
        mouseOver(runner, scene, "elements", 3140 + 30 + 175 + 75, 730 + 90 + 90);
        assertEquals("SVGRenderer (robot.svg)", scene.hover().hoveredLabel());
        assertNotNull(robots.get(1).element("robot").getTint());
        assertNull(robots.get(0).element("robot").getTint());

        runner.key(ElementsZone.ALERT_KEY, 1).frames(2);
        robots.forEach(robot -> assertFalse(robot.element("alert").isVisible()));
    }

    // The zone instances: the four files draw a geometry of their own (the logo once its trim shows something), which
    // changes with the time, and give their ranges back with the scene
    @Test
    void theFilesOfTheZoneInstancesDrawAGeometryOfTheirOwn(SceneRunner runner) {
        Vector2D scene = start(runner);
        List<SVGRenderer> files = scene.instances().files();
        assertEquals(4, files.size());
        assertTrue(runner.execute("zone instances").isSuccess());
        runner.frames(30);
        runner.engine().loadUntilDone();
        runner.frames(2);
        assertTrue(files.get(0).element("logo").isTrimSet());
        float trim = files.get(0).element("logo").getTrimEnd();
        assertTrue(trim > 0f, "the logo is drawn: " + trim);
        // And the files of the zone smil that animate their geometry: the bounce, the rings, the dashes and the morph
        // always, those of svg-spinners while one of their animations is active
        assertTrue(instanceRanges(runner) >= 8, "ranges: " + instanceRanges(runner));
        runner.frames(10);
        assertNotEquals(trim, files.get(0).element("logo").getTrimEnd());

        runner.start("Stress2D").untilLoaded();
        runner.frames(2);
        assertEquals(0, instanceRanges(runner));
    }

    // The files of the zone smil play their animations from their first draw; P pauses them, V changes their speed,
    // B begins the alarm that waits for the game
    @Test
    void theFilesOfTheZoneSmilPlayTheirAnimations(SceneRunner runner) {
        Vector2D scene = start(runner);
        List<SVGRenderer> files = scene.smil().files();
        assertEquals(17, files.size());
        assertTrue(runner.execute("zone smil").isSuccess());
        runner.engine().loadUntilDone();
        runner.frames(30);
        for (SVGRenderer file : files) {
            assertTrue(file.animation().hasAnimations(), file.getSVG().getDataName());
            assertTrue(file.animation().time() > 0f, file.getSVG().getDataName() + " plays");
        }
        SVGRenderer alarm = files.get(4);
        // The alarm waits: nothing may begin
        assertFalse(alarm.animation().isRunning());
        runner.key(SMILZone.BEGIN_KEY, 1).frames(2);
        assertTrue(alarm.animation().isRunning(), "B rings the alarm");

        runner.key(SMILZone.PAUSE_KEY, 1).frames(2);
        float paused = files.get(0).animation().time();
        runner.frames(10);
        assertTrue(files.get(0).animation().isPaused());
        assertEquals(paused, files.get(0).animation().time(), 1e-6f);
        runner.key(SMILZone.PAUSE_KEY, 1).frames(2);
        assertFalse(files.get(0).animation().isPaused());
        runner.key(SMILZone.SPEED_KEY, 1).frames(1);
        assertEquals(0.25f, files.get(0).animation().getSpeed(), 1e-6f);
        assertTrue(runner.engine().engine().stats().toJson().getJSONObject("svgAnimations").getInt("players") >= 17);
    }

    // The files that animate their geometry are built again by their renderer while they play (a range of their own
    // each); the animated gradients have rows of the gradient table of their own; all given back with the scene
    @Test
    void theAnimatedGeometryAndGradientsOfTheZoneSmilAreGivenBack(SceneRunner runner) {
        Vector2D scene = start(runner);
        assertTrue(runner.execute("zone smil").isSuccess());
        runner.engine().loadUntilDone();
        runner.frames(10);
        // The levels asked by these frames are built on the workers: all published (each one takes its gradient rows),
        // and a whole frame counted, before the rows are read
        runner.engine().loadUntilDone();
        runner.engine().frames(1);
        JSONObject stats = runner.engine().engine().stats().toJson();
        // The bounce, the rings, the dashes and the morph at least
        assertTrue(stats.getJSONObject("svgInstances").getInt("ranges") >= 4, stats.getJSONObject("svgInstances")
                .toString());
        int rows = stats.getJSONObject("svgGradients").getInt("rows");
        SVGRenderer gradient = scene.smil().files().get(16);
        assertEquals("smil-gradient", gradient.getSVG().getDataName());
        scene.smil().files().remove(gradient);
        gradient.unload();
        // Frames without tick: the animations stay still and ask no new level, whose rows would be counted too
        runner.engine().frames(2);
        // The two animated gradients of the file had a row each
        assertEquals(rows - 2, runner.engine().engine().stats().toJson().getJSONObject("svgGradients").getInt("rows"));
        runner.start("Stress2D").untilLoaded();
        runner.frames(2);
        assertEquals(0, instanceRanges(runner));
    }

    private static int instanceRanges(SceneRunner runner) {
        return runner.engine().engine().stats().toJson().getJSONObject("svgInstances").getInt("ranges");
    }

    // svg-texture: the right column drawn through images (the waving robot through an image of its own, made again at
    // each frame), T switches it to vector and back
    @Test
    void theTexturedFilesAreDrawnThroughImagesAndTSwitchesThem(SceneRunner runner) {
        Vector2D scene = start(runner);
        assertTrue(runner.execute("zone svg-texture").isSuccess());
        runner.frames(8);
        List<SVGRenderer> textured = scene.texture().texturedFiles();
        assertEquals(3, textured.size());
        textured.forEach(file -> assertTrue(file.getTextureWidth() > 0, file.getSVG().getDataName()));
        scene.texture().vectorFiles().forEach(file -> assertEquals(0, file.getTextureWidth()));
        float before = textured.get(2).element("arm").getRotation();
        runner.frames(3);
        assertNotEquals(before, textured.get(2).element("arm").getRotation());
        assertTrue(textured.get(2).getTextureWidth() > 0, "the waving arm drawn in texture at each frame");

        runner.key(TextureZone.MODE_KEY, 1).frames(2);
        textured.forEach(file -> {
            assertEquals(ESVGDrawMode.VECTOR, file.getDrawMode());
            assertEquals(0, file.getTextureWidth());
        });
        runner.key(TextureZone.MODE_KEY, 1).frames(3);
        textured.forEach(file -> assertEquals(ESVGDrawMode.TEXTURE, file.getDrawMode()));
    }

    // exports: the five real exports at two sizes in vector and in texture, H hides then shows the layer "new" of the
    // Inkscape file in both modes
    @Test
    void theRealExportsAreDrawnInBothModesAndHHidesTheirLayer(SceneRunner runner) {
        Vector2D scene = start(runner);
        assertTrue(runner.execute("zone exports").isSuccess());
        runner.frames(8);
        ExportsZone exports = scene.exports();
        assertEquals(10, exports.vectorFiles().size());
        assertEquals(10, exports.texturedFiles().size());
        exports.texturedFiles().forEach(file -> assertTrue(file.getTextureWidth() > 0, file.getSVG().getDataName()));
        exports.vectorFiles().forEach(file -> assertEquals(0, file.getTextureWidth()));
        List<SVGRenderer> layered = exports.layeredFiles();
        assertEquals(4, layered.size());
        layered.forEach(file -> {
            assertTrue(file.element(ExportsZone.LAYER_ID).isResolved());
            assertTrue(file.element(ExportsZone.LAYER_ID).isVisible());
        });

        runner.key(ExportsZone.LAYER_KEY, 1).frames(3);
        assertFalse(exports.layerShown());
        layered.forEach(file -> assertFalse(file.element(ExportsZone.LAYER_ID).isVisible()));
        layered.stream().filter(file -> file.getDrawMode() == ESVGDrawMode.TEXTURE)
                .forEach(file -> assertTrue(file.getTextureWidth() > 0, "drawn again without the layer"));
        runner.key(ExportsZone.LAYER_KEY, 1).frames(3);
        layered.forEach(file -> assertTrue(file.element(ExportsZone.LAYER_ID).isVisible()));
    }

    // Bug of VectorShapes2D: the hexagon drawn with sharp edges on purpose was smooth after two presses
    @Test
    void theAntialiasingKeyGivesBackToEachShapeItsOwn(SceneRunner runner) {
        Vector2D scene = start(runner);
        // Columns of the zone strokes: 3 the corners, 6 the hexagon with sharp edges
        VectorShape2DRenderer corners = scene.strokes().shapes().get(3);
        VectorShape2DRenderer sharpEdges = scene.strokes().shapes().get(6);
        assertTrue(corners.isAntialiasing());
        assertFalse(sharpEdges.isAntialiasing());

        runner.key(VectorStyle.ANTIALIASING_KEY, 1).frames(2);
        assertFalse(corners.isAntialiasing());
        assertFalse(sharpEdges.isAntialiasing());

        runner.key(VectorStyle.ANTIALIASING_KEY, 1).frames(2);
        assertTrue(corners.isAntialiasing());
        assertFalse(sharpEdges.isAntialiasing());
    }

    @Test
    void theStrokeUnitKeySwitchesTheWidthsButNotTheHairline(SceneRunner runner) {
        Vector2D scene = start(runner);
        // The corners: 3 world units or 1 pixel of the screen
        VectorShape2DRenderer corners = scene.strokes().shapes().get(3);
        VectorShape2DRenderer hairline = scene.lines().hairline();
        assertFalse(scene.style().screenUnits());
        assertEquals(EStrokeUnit.WORLD, corners.getStrokeUnit());
        assertEquals(3f, corners.getStrokeWidth(), EPSILON);

        runner.key(VectorStyle.STROKE_UNIT_KEY, 1).frames(2);
        assertTrue(scene.style().screenUnits());
        assertEquals(EStrokeUnit.SCREEN_PIXELS, corners.getStrokeUnit());
        assertEquals(1f, corners.getStrokeWidth(), EPSILON);
        assertEquals(EStrokeUnit.SCREEN_PIXELS, hairline.getStrokeUnit());
        assertEquals(1f, hairline.getStrokeWidth(), EPSILON);

        runner.key(VectorStyle.STROKE_UNIT_KEY, 1).frames(2);
        assertEquals(EStrokeUnit.WORLD, corners.getStrokeUnit());
        assertEquals(3f, corners.getStrokeWidth(), EPSILON);
        // Its own stroke: one pixel of the screen whatever the unit of the others
        assertEquals(EStrokeUnit.SCREEN_PIXELS, hairline.getStrokeUnit());
        assertEquals(1f, hairline.getStrokeWidth(), EPSILON);
    }

    // A text whose position changes, without changing its content
    static final class MovedTextScene extends Scene {
        Text text;

        @Override
        public void launch(String[] args) {
            text = new Text();
            text.setFontSize(20).setReference(EDirection.LeftUp).setText("Box");
            text.setPosition(new Vector2f(10, 20));
        }

        @Override
        public void unload() {
            super.unload();
            text.unload();
        }
    }

    @Test
    void theBoxOfATextFollowsItsPosition(SceneRunner runner) {
        runner.start(MovedTextScene::new).untilLoaded();
        Text text = assertInstanceOf(MovedTextScene.class, runner.scene()).text;
        assertEquals(new Vector2f(10, 20), text.leftUpPosition());

        text.setPosition(new Vector2f(100, 50));
        assertEquals(new Vector2f(100, 50), text.leftUpPosition());

        // setX and setY of Renderer go through setPosition too
        text.setX(30);
        text.setY(40);
        assertEquals(new Vector2f(30, 40), text.leftUpPosition());

        // Centered: the box moves with the position, half its size before it
        text.setReference(EDirection.None);
        text.setPosition(new Vector2f(200, 200));
        assertEquals(200 - text.size().x / 2, text.leftUpPosition().x, EPSILON);
        assertEquals(200 - text.size().y / 2, text.leftUpPosition().y, EPSILON);
    }
}
