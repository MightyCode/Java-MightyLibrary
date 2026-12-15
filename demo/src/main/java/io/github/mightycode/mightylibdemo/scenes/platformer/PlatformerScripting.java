package io.github.mightycode.mightylibdemo.scenes.platformer;

import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.ScriptSignature;

/**
 * What the demo gives to the scripts of its entities (LuaPlatformer2D), as a game does: the callback onInteract, which
 * the player calls on what it reaches (Lua to Lua) and a game may call from Java; the category of collision
 * {@link #ENEMY} its enemies declare their body and hurtbox in.
 */
public final class PlatformerScripting {
    /** The category of collision of the enemies. */
    public static final String ENEMY = "enemy";

    private PlatformerScripting() {}

    public static void Register(EngineRegistry registry) {
        registry.scripting().callback("onInteract", ScriptSignature.of("The player interacts with the entity")
                .argument("who", EScriptType.ENTITY).returns("done", EScriptType.BOOLEAN));
        registry.physics().category(ENEMY);
    }
}
