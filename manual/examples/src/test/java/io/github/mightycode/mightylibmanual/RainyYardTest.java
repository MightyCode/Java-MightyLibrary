package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.entities.ParticleComponent;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The yard of the guide Particles runs with its files: the drops splash on the ground, the lamp in Lua smokes (its
// effect loaded with its script) until it is struck, the chips are played once; the kit fails the test on an ERROR or
// a leak
@MightySceneTest(config = RainyYardTest.Config.class)
class RainyYardTest {
    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return RainyYard.config().setResourcesFolder(Paths.get("target", "no-game-folder").toString());
        }
    }

    // The particles alive of this emitter, by the command particles
    private static int alive(SceneRunner runner, String emitter) {
        JSONArray groups = runner.execute("particles").getData().getJSONArray("particles").getJSONObject(0)
                .getJSONArray("groups");
        int alive = 0;
        for (int i = 0; i < groups.length(); ++i) {
            JSONObject group = groups.getJSONObject(i);
            if (group.getString("emitter").equals(emitter))
                alive += group.getInt("alive");
        }
        return alive;
    }

    @Test
    void theYardRainsSmokesAndBreaks(SceneRunner runner) {
        runner.start(RainyYard::new).untilLoaded().frames(150);
        RainyYard scene = (RainyYard) runner.scene();
        assertTrue(alive(runner, "drop") > 50);
        assertTrue(alive(runner, "splash") > 0, "on the ground");
        assertTrue(alive(runner, "puff") > 3);

        scene.breakAt(500, 600);
        int chips = alive(runner, "chip");
        assertTrue(chips >= 6 && chips <= 10, chips + " chips");
        runner.frames(60);
        assertEquals(0, alive(runner, "chip"), "played once");

        ScriptComponent script = scene.lamp().component(ScriptComponent.class);
        runner.engine().run(() -> assertTrue(script.function("strike").call().arg(script.self()).invoke(),
                script.failure()));
        assertTrue(alive(runner, "chip") >= 6);
        assertFalse(scene.lamp().component(ParticleComponent.class).isEmitting());

        scene.rain().stop();
        runner.frames(400);
        assertEquals(0, scene.world().particles().aliveCount(), "everything ended its life");
    }
}
