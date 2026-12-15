package io.github.mightycode.mightylibdemo.scenes.luaapi;

import io.github.mightycode.mightylib.registry.ScriptingSection;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.ScriptSignature;
import io.github.mightycode.mightylibdemo.scenes.platformer.PlatformerScripting;

/**
 * What the demo gives to the scripts (LuaApi2D), as a game does: the method speed of its actor (the callback
 * onInteract, the component counter and the category {@link #ENEMY}: PlatformerScripting).
 */
public final class LuaApiScripting {
    /** The category of collision of the enemies (its script declares its body in it), PlatformerScripting's. */
    public static final String ENEMY = PlatformerScripting.ENEMY;

    private LuaApiScripting() {}

    public static void Register(ScriptingSection scripting) {
        scripting.entityMethod(LuaApiActor.class, "speed", ScriptSignature.of("The speed of the actor, units per "
                + "second").returns("speed", EScriptType.NUMBER), (actor, call) -> call.result((double) actor.speed()));
    }
}
