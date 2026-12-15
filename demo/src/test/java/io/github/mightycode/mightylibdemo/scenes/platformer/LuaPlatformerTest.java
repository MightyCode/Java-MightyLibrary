package io.github.mightycode.mightylibdemo.scenes.platformer;

import io.github.mightycode.mightylib.entities.AnimationComponent;
import io.github.mightycode.mightylib.entities.ArcadeBodyComponent;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityStates;
import io.github.mightycode.mightylib.entities.IEntitySignalListener;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoTestConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/*
 * The acceptance test of the entities in Lua: the room of LuaPlatformer2D played without window by intents (walk to,
 * interact, strike, wait until, leave and return), each bounded in steps and failing with the milestone it missed. It
 * asserts the milestones of a run, not the details the tests of the library cover: the levers open and close their
 * doors (pulled and struck, toggle and once), the door says when its transition is over and the enemy patrols, a
 * script changed during the visit keeps its state, a room found again is posed without reactivation, resetMap, the
 * zone counts what is in it, the broken lever of the command is disabled and the room goes on, no other ERROR nor
 * WARNING, the same run takes the same steps.
 */
class LuaPlatformerTest {
    // How far from its center the player stands at an entity it walks to, units
    private static final float NEAR = 0.3f;
    private static final int WALK_STEPS = 600;
    private static final int TRANSITION_STEPS = 120;
    // More than the cooldown of a lever (0.3 s) and the strike of the player (0.25 s)
    private static final int REST_STEPS = 30;
    private static final String LEVER_FILE = "scripts/demo/platformer/lever.lua";
    // The row of the levers and the doors starts at 14, units; the turret shoots at 9
    private static final float EFFECTS_FROM_Y = 12;

    @TempDir
    Path above;

    private TestEngine engine;
    private PlatformerLevel level;
    // The publications on the topic of the gate: what the gate announces
    private final AtomicInteger announced = new AtomicInteger();
    private final IEntitySignalListener witness = (topic, value, sender) -> announced.incrementAndGet();
    private int effectsSeen;

    @BeforeEach
    void enterTheRoom() {
        EngineConfig config = new DemoTestConfig().get()
                .setMaxCommandAccess(ECommandLevel.DEV)
                .setCommandAccess(ECommandLevel.DEV);
        // A version of a script that does not compile keeps the previous one, as in the game (the reload); the
        // problems of each run are asserted
        engine = MightyTest.headless(config).addSource(above).allowResourceFailures().start();
        engine.run(() -> engine.resources().loadBatch(PlatformerLevel.BATCH));
        engine.loadUntilDone();
        level = newLevel();
    }

    private PlatformerLevel newLevel() {
        return engine.supply(() -> {
            TileMap map = engine.resources().getResource(TileMap.class, PlatformerLevel.MAP);
            PlatformerLevel made = new PlatformerLevel(map, new EntityStates());
            made.world().signals().subscribe("gate", witness);
            return made;
        });
    }

    @AfterEach
    void close() {
        engine.run(() -> {
            level.close();
            engine.resources().unloadBatch(PlatformerLevel.BATCH);
        });
        engine.loadUntilDone();
        engine.close();
    }

    // --- Intents

    // One step: the engine (its inputs, its time), then the level
    private void step() {
        engine.step();
        engine.run(() -> {
            level.step();
            effectsSeen = Math.max(effectsSeen, effects());
        });
    }

    private void steps(int count) {
        for (int index = 0; index < count; ++index)
            step();
    }

    // Steps until the condition holds, at most maxSteps; the milestone in the failure
    private void waitUntil(String milestone, Supplier<Boolean> condition, int maxSteps) {
        for (int index = 0; index < maxSteps; ++index) {
            if (engine.supply(condition))
                return;
            step();
        }
        if (!engine.supply(condition))
            fail(milestone + ": not after " + maxSteps + " steps (" + state() + ")");
    }

    // The player runs until it stands at the entity
    private void walkTo(String name) {
        InputAction held = null;
        for (int index = 0; index < WALK_STEPS; ++index) {
            float offset = engine.supply(() -> entity(name).centerX() - player().centerX());
            if (Math.abs(offset) <= NEAR) {
                engine.releaseInputs();
                step();
                return;
            }
            InputAction toward = offset > 0 ? ActionId.MOVE_RIGHT_2D : ActionId.MOVE_LEFT_2D;
            if (toward != held) {
                if (held != null)
                    engine.release(held);
                engine.hold(toward);
                held = toward;
            }
            step();
        }
        engine.releaseInputs();
        fail("walk to " + name + ": not reached after " + WALK_STEPS + " steps (" + state() + ")");
    }

    private void interact() {
        engine.press(ActionId.INTERACT, 1);
        steps(2);
    }

    // A strike, then the rest of the sword and of what it hit
    private void strike() {
        engine.press(ActionId.STRIKE, 1);
        steps(REST_STEPS);
    }

    // The player stands in the exit: at the end of that step the room is left and entered again
    private void leaveAndReturn() {
        int visits = level.visits();
        engine.run(() -> {
            Entity exit = entity("exit");
            ArcadeBodyComponent body = player().component(ArcadeBodyComponent.class);
            body.body().setPosition(exit.x() + 0.5f, exit.y() + exit.height() - player().height());
            body.follow();
        });
        waitUntil("leave and return", () -> level.visits() == visits + 1, 5);
    }

    // The player put at this place, on the floor
    private void putPlayerAt(float x) {
        engine.run(() -> {
            ArcadeBodyComponent body = player().component(ArcadeBodyComponent.class);
            body.body().setPosition(x, player().y());
            body.follow();
        });
        steps(2);
    }

    // --- What is read

    // What the zone counts, its component of the demo
    private long inZone() {
        return engine.supply(() -> entity("zone").component(CounterComponent.class).value());
    }

    private Entity entity(String name) {
        Entity entity = level.find(name);
        assertNotNull(entity, name);
        return entity;
    }

    private Entity player() {
        return entity("player");
    }

    private boolean ask(String name, String function) {
        return engine.supply(() -> level.ask(name, function));
    }

    private boolean isSolid(String door) {
        return engine.supply(() -> entity(door).component(ArcadeBodyComponent.class).isSolid());
    }

    private String clip(String name) {
        return engine.supply(() -> entity(name).component(AnimationComponent.class).animator().getCurrentName());
    }

    // The entities without script near the floor: the effects of the clips of the levers and doors (spark, smoke), not
    // the sparks of the shots of the turret, in the air
    private int effects() {
        int count = 0;
        for (Entity entity : level.world().entities()) {
            if (entity.component(ScriptComponent.class) == null && entity.y() >= EFFECTS_FROM_Y)
                ++count;
        }
        return count;
    }

    private String state() {
        return engine.supply(() -> {
            StringBuilder text = new StringBuilder("step ").append(level.steps());
            Entity player = level.find("player");
            if (player != null)
                text.append(", player at ").append(player.x()).append(", ").append(player.y());
            for (Entity entity : level.world().entities()) {
                ScriptComponent script = entity.component(ScriptComponent.class);
                if (script != null && script.isDisabled())
                    text.append(", ").append(entity.name()).append(" disabled: ").append(script.failure());
            }
            text.append(", gate lever ").append(level.ask("gateLever", "isOn")).append(", gate ")
                    .append(level.ask("gate", "isOpen")).append(", enemy ").append(level.ask("enemy", "isPatrolling"));
            return text.toString();
        });
    }

    private void assertNoProblem() {
        assertTrue(engine.problems().isEmpty(), engine.problems().toString());
    }

    // Opens the gate by its lever and waits for the end of its transition
    private void openTheGate() {
        walkTo("gateLever");
        interact();
        assertTrue(ask("gateLever", "isOn"), "the lever pulled: " + state());
        waitUntil("the gate open", () -> level.ask("gate", "isOpen")
                && "open".equals(entity("gate").component(AnimationComponent.class).animator().getCurrentName()),
                TRANSITION_STEPS);
    }

    // --- The milestones

    @Test
    void theRoomStartsWithTheGateClosedAndTheEnemyWaiting() {
        float x = engine.supply(() -> entity("enemy").x());
        steps(60);
        assertFalse(ask("gate", "isOpen"), state());
        assertTrue(isSolid("gate"), state());
        assertFalse(ask("enemy", "isPatrolling"), state());
        assertEquals(x, engine.supply(() -> entity("enemy").x()), 0.01f, "the enemy waits: " + state());
        assertNoProblem();
    }

    @Test
    void theLeverOpensTheGateAndTheEnemyPatrolsAtTheEndOfItsTransition() {
        walkTo("gateLever");
        interact();
        assertTrue(ask("gateLever", "isOn"), "the lever pulled: " + state());
        waitUntil("the gate in its transition", () -> "opening".equals(clip("gate")), 10);
        assertTrue(isSolid("gate"), "solid until open: " + state());
        assertFalse(ask("enemy", "isPatrolling"), "nothing announced during the transition: " + state());

        waitUntil("the gate open", () -> "open".equals(clip("gate")), TRANSITION_STEPS);
        assertTrue(ask("gate", "isOpen"), state());
        assertFalse(isSolid("gate"), state());
        waitUntil("the enemy told", () -> level.ask("enemy", "isPatrolling"), 2);
        assertEquals(1, announced.get(), "one announce of the end of the transition");
        float x = engine.supply(() -> entity("enemy").x());
        steps(30);
        assertNotEquals(x, engine.supply(() -> entity("enemy").x()), 0.01f, "the enemy patrols: " + state());

        assertTrue(effectsSeen >= 2, "the spark of the lever and the smoke of the gate: " + effectsSeen);
        waitUntil("the effects over", () -> effects() == 0, TRANSITION_STEPS);
        assertNoProblem();
    }

    @Test
    void theStruckLeversToggleOrStayOn() {
        openTheGate();
        strike();
        assertFalse(ask("gateLever", "isOn"), "the toggle lever struck: " + state());
        waitUntil("the gate closed", () -> "closed".equals(clip("gate")), TRANSITION_STEPS);
        assertFalse(ask("gate", "isOpen"), state());
        assertTrue(isSolid("gate"), state());
        assertFalse(ask("enemy", "isPatrolling"), "the closing announced: " + state());

        walkTo("onceLever");
        strike();
        assertTrue(ask("onceLever", "isOn"), "the once lever struck: " + state());
        strike();
        assertTrue(ask("onceLever", "isOn"), "the once lever stays on: " + state());
        assertNoProblem();
    }

    @Test
    void theZoneCountsTheEntitiesInItButItself() {
        steps(2);
        long before = inZone();
        assertTrue(before >= 1, "the enemy behind the gate: " + before);
        float start = engine.supply(() -> player().x());
        putPlayerAt(15);
        assertEquals(before + 1, inZone(), "the player in the zone: " + state());
        putPlayerAt(start);
        assertEquals(before, inZone(), "the player out of the zone: " + state());
        assertNoProblem();
    }

    @Test
    void theBrokenLeverOfTheCommandIsDisabledAndTheRoomGoesOn() {
        String file = "scripts/demo/platformer/brokenLever.lua";
        CommandResult made = engine.execute("demo:brokenlever");
        assertTrue(made.isSuccess(), made.toString());
        steps(2);
        Entity broken = engine.supply(() -> {
            for (Entity entity : level.world().entities()) {
                ScriptComponent script = entity.component(ScriptComponent.class);
                if (script != null && "demo/platformer/brokenLever".equals(script.script()))
                    return entity;
            }
            return null;
        });
        assertNotNull(broken, "the broken lever made by the player: " + state());

        engine.expectProblem(ELogLevel.ERROR, Pattern.quote(file));
        interact();
        assertTrue(engine.supply(() -> broken.component(ScriptComponent.class).isDisabled()), state());
        assertTrue(engine.supply(() -> broken.component(ScriptComponent.class).failure()).contains(file + ":18"),
                state());
        assertTrue(engine.supply(() -> level.world().entities().contains(broken)), "the entity stays: " + state());

        openTheGate();
        assertTrue(engine.problems().stream().allMatch(problem -> problem.message().contains(file)),
                "only the broken lever: " + engine.problems());
    }

    @Test
    void aLeverChangedDuringTheVisitKeepsItsState() throws IOException {
        openTheGate();

        // The new version: the same lever that counts its pulls and marks a new init. Git checks the file out with
        // the line ending of the platform (CRLF on Windows): the lines searched below end with \n
        String source = new String(Files.readAllBytes(Paths.get("..", "resources").resolve(LEVER_FILE)),
                StandardCharsets.UTF_8).replace("\r\n", "\n");
        String counting = replaceOnce(replaceOnce(replaceOnce(source,
                        "    self.on = not self.on\n", "    self.on = not self.on\n    self.pullCount = (self.pullCount or 0) + 1\n"),
                "function Lever:init()\n", "function Lever:init()\n    self.fresh = true\n"),
                "return Lever", "function Lever:pulls()\n    return self.pullCount\nend\n\nfunction Lever:isFresh()\n"
                        + "    return self.fresh\nend\n\nreturn Lever");
        write(counting);
        reload();

        assertTrue(ask("gateLever", "isOn"), "the state kept: " + state());
        assertFalse(ask("gateLever", "isFresh"), "init not run again");
        assertTrue(ask("gate", "isOpen"), state());
        interact();
        assertFalse(ask("gateLever", "isOn"), "one toggle per interaction: " + state());
        assertEquals(1, pulls(), "the new code, called once");

        // A version that does not compile: the previous one stays
        write(counting.replace("function Lever:rest()", "function Lever:rest("));
        engine.expectProblem(ELogLevel.WARNING, "scripts/demo/platformer/lever\\.lua");
        engine.execute("lua reload demo/platformer/lever");
        engine.loadUntilDone();
        steps(REST_STEPS);
        interact();
        assertTrue(ask("gateLever", "isOn"), "the previous version runs: " + state());
        assertEquals(2, pulls(), state());
        assertTrue(engine.problems().stream().allMatch(problem -> problem.message().contains(LEVER_FILE)),
                "only the version that does not compile: " + engine.problems());
    }

    private static String replaceOnce(String text, String target, String replacement) {
        int at = text.indexOf(target);
        assertTrue(at >= 0 && text.indexOf(target, at + 1) < 0, "once in lever.lua: " + target);
        return text.replace(target, replacement);
    }

    private void write(String source) throws IOException {
        Path file = above.resolve(LEVER_FILE);
        Files.createDirectories(file.getParent());
        Files.write(file, source.getBytes(StandardCharsets.UTF_8));
    }

    private void reload() {
        CommandResult reload = engine.execute("lua reload demo/platformer/lever");
        assertTrue(reload.isSuccess(), reload.toString());
        assertEquals(2, reload.getData().getInt("entities"), "the two levers: " + reload);
        engine.loadUntilDone();
        step();
    }

    private int pulls() {
        return engine.supply(() -> {
            ScriptComponent script = entity("gateLever").component(ScriptComponent.class);
            IScriptCall call = script.function("pulls").call().arg(script.self());
            // Read before any other call of the scripts, which would end this one
            boolean done = call.invoke(1);
            int pulls = (int) call.integer(0);
            assertTrue(done);
            return pulls;
        });
    }

    @Test
    void aRoomFoundAgainIsPosedWithoutReactivation() {
        openTheGate();
        walkTo("onceLever");
        interact();
        assertTrue(ask("onceLever", "isOn"), state());
        waitUntil("the shutter open", () -> "open".equals(clip("shutter")), TRANSITION_STEPS);
        waitUntil("the effects over", () -> effects() == 0, TRANSITION_STEPS);
        int announces = announced.get();

        leaveAndReturn();
        // Saved: as it was left from the first step, no transition, no effect, nothing announced
        for (int index = 0; index < 30; ++index) {
            assertTrue(ask("gateLever", "isOn"), state());
            assertEquals("on", clip("gateLever"));
            assertTrue(ask("gate", "isOpen"), state());
            assertEquals("open", clip("gate"));
            assertFalse(isSolid("gate"), state());
            assertEquals(0, engine.supply(this::effects), "no effect");
            assertTrue(ask("enemy", "isPatrolling"), "the enemy read the gate in its init: " + state());
            step();
        }
        assertEquals(announces, announced.get(), "nothing announced");
        // Without Saved: as at the start
        assertFalse(ask("onceLever", "isOn"), state());
        assertFalse(ask("shutter", "isOpen"), state());
        assertTrue(isSolid("shutter"), state());
        assertNoProblem();
    }

    @Test
    void resetMapMakesTheRoomNew() {
        openTheGate();
        engine.run(() -> level.resetMap());
        step();
        assertFalse(ask("gateLever", "isOn"), state());
        assertFalse(ask("gate", "isOpen"), state());
        assertTrue(isSolid("gate"), state());
        assertFalse(ask("enemy", "isPatrolling"), state());
        leaveAndReturn();
        assertFalse(ask("gate", "isOpen"), "nothing kept: " + state());
        assertNoProblem();
    }

    @Test
    void theSameRunTakesTheSameSteps() {
        openTheGate();
        long first = engine.supply(() -> level.steps());
        engine.run(() -> level.close());
        level = newLevel();
        openTheGate();
        assertEquals(first, (long) engine.supply(() -> level.steps()));
        assertNoProblem();
    }
}
