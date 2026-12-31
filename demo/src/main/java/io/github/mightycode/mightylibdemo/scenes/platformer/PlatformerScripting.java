package io.github.mightycode.mightylibdemo.scenes.platformer;

import io.github.mightycode.mightylib.entities.DeclaredFields;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityComponent;
import io.github.mightycode.mightylib.entities.IDeclarationReader;
import io.github.mightycode.mightylib.entities.IDeclaredState;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.scripting.EScriptFieldType;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.ScriptFields;
import io.github.mightycode.mightylib.scripting.ScriptSignature;

/**
 * What the demo gives to the scripts of its entities (LuaPlatformer2D), as a game does: the callback onInteract, which
 * the player calls on what it reaches (Lua to Lua) and a game may call from Java; its component {@link CounterComponent},
 * seen as self.counter and declared by a script (components.counter).
 */
public final class PlatformerScripting {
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
                new CounterReader());
    }

    // The number kept when the script is reloaded with other components, unless its start changes
    private static final class CounterReader implements IDeclarationReader {
        @Override
        public EntityComponent read(Entity entity, DeclaredFields fields) {
            return new CounterComponent().set(fields.integer("start", 0));
        }

        @Override
        public IDeclaredState keep(EntityComponent previous, DeclaredFields fields) {
            long value = ((CounterComponent) previous).value();
            return (component, changed) -> {
                if (changed.isSame(fields, "start"))
                    ((CounterComponent) component).set(value);
            };
        }
    }
}
