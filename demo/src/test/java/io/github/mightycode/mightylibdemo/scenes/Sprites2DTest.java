package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.renderer._2D.SpriteFlash;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapInstance;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoTestConfig;
import io.github.mightycode.mightylibdemo.scenes.sprites.AsepriteZone;
import io.github.mightycode.mightylibdemo.scenes.sprites.FlashZone;
import io.github.mightycode.mightylibdemo.scenes.sprites.GaugesZone;
import io.github.mightycode.mightylibdemo.scenes.sprites.ScrollingZone;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_T;

/**
 * Example of a test with GL (tag gl, hidden window): Sprites2D loaded, frames, a simulated action. After the test the
 * kit goes back to its empty scene and fails if Sprites2D left GL objects or resources behind.
 */
@MightySceneTest(config = DemoTestConfig.class)
class Sprites2DTest {
    @Test
    void theCameraMovesWithTheAction(SceneRunner runner) {
        runner.start("Sprites2D").untilLoaded();
        Sprites2D scene = assertInstanceOf(Sprites2D.class, runner.scene());
        runner.frames(5);

        Vector2f before = scene.camera2D().getCamPosCopy();
        runner.press(ActionId.MOVE_RIGHT_2D, 10).frames(12);
        Vector2f after = scene.camera2D().getCamPosCopy();

        assertNotEquals(before, after);
    }

    @Test
    void escapeGoesBackToTheMenu(SceneRunner runner) {
        runner.start("Sprites2D").untilLoaded();
        runner.press(ActionId.ESCAPE, 1).frames(2).untilLoaded();
        assertInstanceOf(Menu2D.class, runner.scene());
    }

    // T changes the first tile of the map in play, T again gives it back; the map, shared with Stress2D, never changes
    @Test
    void tChangesTheFirstTileUntilTheSceneIsLeft(SceneRunner runner) {
        runner.start("Sprites2D").untilLoaded();
        runner.frames(2);
        TileMap shared = runner.engine().engine().resources().getResource(TileMap.class, "map");
        TileMapInstance map = ((Sprites2D) runner.scene()).tilesZone().tiles();
        int first = map.getTileType(0, 0, 0);

        runner.key(GLFW_KEY_T, 1).frames(2);
        int changed = map.getTileType(0, 0, 0);
        assertNotEquals(first, changed);
        runner.key(GLFW_KEY_T, 1).frames(2);
        assertEquals(first, map.getTileType(0, 0, 0));

        runner.key(GLFW_KEY_T, 1).frames(2);
        assertEquals(changed, map.getTileType(0, 0, 0));
        assertEquals(first, shared.getTileType(0, 0, 0));
        runner.start("Stress2D").untilLoaded();
        assertSame(shared, runner.engine().engine().resources().getResource(TileMap.class, "map"));
        assertEquals(first, shared.getTileType(0, 0, 0));
    }

    // The knight of the zone aseprite: idle at the start facing the left border, walks right, stops and turns at the
    // right border; its walk sends its events; ATTACK makes it attack without moving, the events of the attack in
    // their order; DEBUG_DRAW switches the drawing of its points and boxes
    @Test
    void theKnightOfTheZoneAsepriteMakesItsRound(SceneRunner runner) {
        runner.start("Sprites2D").untilLoaded();
        assertTrue(runner.execute("zone aseprite").isSuccess());
        AsepriteZone knight = assertInstanceOf(Sprites2D.class, runner.scene()).aseprite();
        runner.frames(2);
        assertEquals("idle", knight.state());
        assertTrue(knight.isTurnedLeft());
        float start = knight.knightX();

        until(runner, () -> "walk".equals(knight.state()), 120, "walks after its pause");
        assertFalse(knight.isTurnedLeft());
        until(runner, () -> has(knight.events(), "walk frame 1: step"), 120, "event of the walk");
        assertTrue(knight.knightX() > start);

        until(runner, () -> "idle".equals(knight.state()), 400, "stops at the right border");
        float border = knight.knightX();
        assertFalse(knight.isTurnedLeft(), "faces the border during its pause");
        until(runner, () -> "walk".equals(knight.state()), 120, "walks back");
        assertTrue(knight.isTurnedLeft());
        runner.frames(5);
        assertTrue(knight.knightX() < border);

        float stopped = knight.knightX();
        runner.key(AsepriteZone.ATTACK, 1).frames(2);
        assertEquals("attack", knight.state());
        assertEquals(stopped, knight.knightX(), "no step on the frame of the key");
        runner.frames(10);
        assertEquals(stopped, knight.knightX(), "no move during the attack");
        until(runner, () -> !"attack".equals(knight.state()), 120, "end of the attack");
        List<String> events = knight.events();
        int swing = indexOf(events, "attack frame 1: swing");
        int hit = indexOf(events, "attack frame 2: hit");
        int end = indexOf(events, "attack: end");
        assertTrue(end < hit && hit < swing, "newest first: " + events);

        boolean drawn = knight.isDebugDrawEnabled();
        runner.key(AsepriteZone.DEBUG_DRAW, 1).frames(2);
        assertNotEquals(drawn, knight.isDebugDrawEnabled());
    }

    // The ground scrolls and carries the prints of the walker, a few at a time; PAUSE stops it all, then lets it go on
    @Test
    void theGroundOfTheZoneScrollingCarriesItsPrints(SceneRunner runner) {
        runner.start("Sprites2D").untilLoaded();
        assertTrue(runner.execute("zone scrolling").isSuccess());
        ScrollingZone zone = assertInstanceOf(Sprites2D.class, runner.scene()).scrolling();
        runner.frames(2);
        double before = zone.scroll().x();
        until(runner, () -> zone.printCount() >= 3, 120, "prints left");
        assertTrue(zone.scroll().x() < before, "to the left");
        assertEquals((float) zone.scroll().x(), zone.marks().x());

        runner.key(ScrollingZone.PAUSE, 1).frames(2);
        double paused = zone.scroll().x();
        int prints = zone.printCount();
        runner.frames(40);
        assertEquals(paused, zone.scroll().x());
        assertEquals(prints, zone.printCount());

        runner.key(ScrollingZone.PAUSE, 1).frames(5);
        assertTrue(zone.scroll().x() < paused);
        until(runner, () -> zone.printCount() == 15, 400, "the most prints");
        runner.frames(40);
        assertEquals(15, zone.printCount(), "the oldest replaced");
    }

    // The value of the gauges goes to 1, comes back to 0; FREEZE stops it, then lets it go on
    @Test
    void theValueOfTheZoneGaugesComesAndGoes(SceneRunner runner) {
        runner.start("Sprites2D").untilLoaded();
        assertTrue(runner.execute("zone gauges").isSuccess());
        GaugesZone zone = assertInstanceOf(Sprites2D.class, runner.scene()).gauges();
        runner.frames(2);
        until(runner, () -> zone.value() == 1, 400, "full");
        until(runner, () -> zone.value() < 0.5f, 200, "it comes down");

        runner.key(GaugesZone.FREEZE, 1).frames(2);
        float frozen = zone.value();
        runner.frames(20);
        assertEquals(frozen, zone.value());
        runner.key(GaugesZone.FREEZE, 1).frames(2);
        until(runner, () -> zone.value() == 0, 200, "empty");
    }

    // FLASH starts the four flashes, each ending after its duration: the hits first, then the fade, then the blinks
    @Test
    void theFlashesOfTheZoneStartAndEnd(SceneRunner runner) {
        runner.start("Sprites2D").untilLoaded();
        assertTrue(runner.execute("zone flash").isSuccess());
        List<SpriteFlash> flashes = assertInstanceOf(Sprites2D.class, runner.scene()).flash().flashes();
        runner.frames(2);
        for (SpriteFlash flash : flashes)
            assertFalse(flash.isActive());

        runner.key(FlashZone.FLASH, 1).frames(2);
        for (SpriteFlash flash : flashes)
            assertTrue(flash.isActive());
        SpriteFlash hit = flashes.get(0), blinks = flashes.get(1), fade = flashes.get(2), picture = flashes.get(3);
        until(runner, () -> !hit.isActive() && !picture.isActive(), 30, "the hits end");
        assertTrue(fade.isActive());
        assertTrue(fade.amount() < 1f, "it fades");
        until(runner, () -> !fade.isActive(), 60, "the fade ends");
        assertTrue(blinks.isActive());
        until(runner, () -> !blinks.isActive(), 90, "the blinks end");
    }

    private static void until(SceneRunner runner, BooleanSupplier condition, int frames, String what) {
        for (int i = 0; i < frames && !condition.getAsBoolean(); ++i)
            runner.frames(1);
        assertTrue(condition.getAsBoolean(), what);
    }

    private static boolean has(List<String> events, String suffix) {
        return events.stream().anyMatch(event -> event.endsWith(suffix));
    }

    private static int indexOf(List<String> events, String suffix) {
        for (int i = 0; i < events.size(); ++i) {
            if (events.get(i).endsWith(suffix))
                return i;
        }
        fail(suffix + " not in " + events);
        return -1;
    }
}
