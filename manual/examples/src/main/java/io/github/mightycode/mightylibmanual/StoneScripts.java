package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityComponent;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.IScriptRef;
import io.github.mightycode.mightylib.scripting.ScriptSignature;

/**
 * The example of the page about entity scripts, what a game gives to its scripts: a component of the game seen as
 * {@code self.health}, a method of its class of player ({@code who:takeStone()}) and a callback it calls
 * ({@code onInteract}), used by the script of a pedestal (assets/stone/scripts/pedestal.lua).
 */
public final class StoneScripts {
    private StoneScripts() {}

    /** The settings of the game. */
    public static EngineConfig config() {
        return new EngineConfig().addPlugin(new StonePlugin());
    }

    // @start region=classes
    /** The points of life of an entity of the game. */
    public static final class HealthComponent extends EntityComponent {
        int points = 3;
    }

    /** The player of the game: holds the stone or not. */
    public static final class Player extends Entity {
        boolean stone;

        public Player() {
            super("player");
            add(new HealthComponent());
        }
    }
    // @end

    // @start region=plugin
    private static final class StonePlugin implements IPlugin {
        @Override
        public String namespace() {
            return "stone";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.resources().classpath();
            registry.scripting()
                    // self.health of every entity that has a HealthComponent
                    .component(HealthComponent.class, "health")
                    .function("points", ScriptSignature.of("The points of life left")
                            .returns("points", EScriptType.INTEGER), (health, call) -> call.result((long) health.points))
                    .function("hurt", ScriptSignature.of("Takes points of life").argument("amount",
                            EScriptType.INTEGER), (health, call) -> health.points -= call.intValue(0));
            registry.scripting()
                    // who:takeStone() on a Player only
                    .entityMethod(Player.class, "takeStone", ScriptSignature.of("Takes the stone, false when "
                            + "already held").returns("taken", EScriptType.BOOLEAN), (player, call) -> {
                        call.result(!player.stone);
                        player.stone = true;
                    })
                    // A function a script may define, which the game calls
                    .callback("onInteract", ScriptSignature.of("An entity interacts with this one")
                            .argument("who", EScriptType.ENTITY).returns("done", EScriptType.BOOLEAN));
        }
    }
    // @end

    /** A room with a pedestal driven by its script; the scripts of the batch stone are loaded before. */
    public static Entity pedestal(EntityWorld world) {
        Entity pedestal = new Entity("pedestal").setBox(32, 32, 16, 16);
        pedestal.add(new ScriptComponent("pedestal"));
        world.add(pedestal);
        return pedestal;
    }

    // @start region=call
    /** The player interacts with an entity: its callback onInteract, the player as who. */
    public static boolean interact(Entity entity, Player player) {
        ScriptComponent script = entity.component(ScriptComponent.class);
        IScriptRef who = script.tableOf(player);
        // null when the script does not define onInteract, or is disabled: no call of Lua
        IScriptCall call = who == null ? null : script.call("onInteract");
        try {
            return call != null && call.arg(who).invoke(1) && call.bool(0);
        } finally {
            if (who != null)
                who.release();
        }
    }
    // @end
}
