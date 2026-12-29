package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.saves.GameSave;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The example of the tiles changed in play, without window: a wall broken and a block added in a game, for the
// collisions too, found again in its save once written and read, and not in another game
class DugGroundTest {
    @Test
    void theWallStaysBrokenInTheSaveOfTheGame() {
        try (TestEngine engine = MightyTest.headless(DugGround.config()
                .setResourcesFolder(Paths.get("target", "no-game-folder").toString())).start()) {
            TileMap map = engine.supply(() -> engine.resources().getResource(TileMap.class, "mine"));
            assertNotNull(map);
            engine.loadUntilDone();

            GameSave game = new GameSave();
            engine.run(() -> {
                DugGround mine = new DugGround(map, game);
                assertTrue(mine.isSolid(6, 2));
                mine.breakWall(6, 2, 4);
                mine.fill(3, 4);
                assertFalse(mine.isSolid(6, 2));
                assertTrue(mine.isSolid(3, 4));
                mine.close();
            });

            GameSave read = engine.readSave(game.toJson().toString()).save();
            engine.run(() -> {
                DugGround mine = new DugGround(map, read);
                assertEquals(4, mine.mine().changes().count(), "three tiles emptied, one added");
                assertFalse(mine.isSolid(6, 4));
                assertTrue(mine.isSolid(3, 4));
                mine.close();

                DugGround other = new DugGround(map, new GameSave());
                assertTrue(other.isSolid(6, 4), "a new game: the map of the file");
                other.close();
            });
        }
    }
}
