package io.github.mightycode.mightylibdemo.scenes.platformer;

import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.scripting.EScriptFieldType;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.ScriptFields;
import io.github.mightycode.mightylib.scripting.ScriptSignature;

/**
 * What the demo gives to the scripts of its entities (LuaPlatformer2D), as a game does: the callback onInteract, which
 * the player calls on what it reaches (Lua to Lua) and a game may call from Java; its component {@link CounterComponent},
 * seen as self.counter and declared by a script (components.counter); the category of collision {@link #ENEMY} its
 * enemies declare their body and hurtbox in.
 */
public final class PlatformerScripting {
    /** The category of collision of the enemies. */
    public static final String ENEMY = "enemy";

    private PlatformerScripting() {}

    public static void Register(EngineRegistry registry) {
        registry.scripting().callback("onInteract", ScriptSignature.of("The player interacts with the entity")
                .argument("who", EScriptType.ENTITY).returns("done", EScriptType.BOOLEAN));
        registry.scripting().component(CounterComponent.class, "counter")
                .function("value", ScriptSignature.of("The number kept").returns("value", EScriptType.INTEGER),
                        (counter, call) -> call.result(counter.value()))
                .function("set", ScriptSignature.of("Keeps a number").argument("value", EScriptType.INTEGER),
                        (counter, call) -> counter.set(call.integer(0)));
        registry.scripting().declarable("counter", ScriptFields.of("A number kept by the entity, self.counter")
                        .field("start", EScriptFieldType.INTEGER, "The number at first, 0 by default"),
                (entity, fields) -> new CounterComponent().set(fields.integer("start", 0)));
        registry.physics().category(ENEMY);
    }
}
