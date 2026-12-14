package io.github.mightycode.mightylibdemo.scenes.luaapi;

import io.github.mightycode.mightylib.registry.ScriptingSection;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.ScriptSignature;

/**
 * What the demo gives to the scripts (LuaApi2D), as a game does: the callback onInteract, the component
 * CounterComponent as self.counter, the method speed of its actor; the category of collision {@link #ENEMY}
 * (declared by DemoPlugin).
 */
public final class LuaApiScripting {
    /** The category of collision of the enemies (its script declares its body in it). */
    public static final String ENEMY = "enemy";

    private LuaApiScripting() {}

    public static void Register(ScriptingSection scripting) {
        scripting.callback("onInteract", ScriptSignature.of("The actor interacts with the entity (key K)")
                .argument("who", EScriptType.ENTITY).returns("done", EScriptType.BOOLEAN));
        scripting.component(CounterComponent.class, "counter")
                .function("value", ScriptSignature.of("The number kept").returns("value", EScriptType.INTEGER),
                        (counter, call) -> call.result(counter.value()))
                .function("set", ScriptSignature.of("Keeps a number").argument("value", EScriptType.INTEGER),
                        (counter, call) -> counter.set(call.integer(0)));
        scripting.entityMethod(LuaApiActor.class, "speed", ScriptSignature.of("The speed of the actor, units per "
                + "second").returns("speed", EScriptType.NUMBER), (actor, call) -> call.result((double) actor.speed()));
    }
}
