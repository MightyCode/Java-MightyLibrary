package io.github.mightycode.mightylib.registry;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityCallback;
import io.github.mightycode.mightylib.entities.EntityComponent;
import io.github.mightycode.mightylib.entities.EntityMethod;
import io.github.mightycode.mightylib.entities.EntityScriptApi;
import io.github.mightycode.mightylib.entities.IDeclarationReader;
import io.github.mightycode.mightylib.entities.ScriptDeclarable;
import io.github.mightycode.mightylib.entities.ScriptedComponent;
import io.github.mightycode.mightylib.scripting.EScriptFieldType;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.HostFunction;
import io.github.mightycode.mightylib.scripting.HostModule;
import io.github.mightycode.mightylib.scripting.IHostFunction;
import io.github.mightycode.mightylib.scripting.ModuleGlue;
import io.github.mightycode.mightylib.scripting.ScriptFields;
import io.github.mightycode.mightylib.scripting.ScriptSignature;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The functions of Java of the plugins for the scripts, by module: names, collisions, replace, order, freeze
class ScriptingSectionTest {
    private static IPlugin plugin(String namespace, Consumer<EngineRegistry> register) {
        return new IPlugin() {
            @Override
            public String namespace() {
                return namespace;
            }

            @Override
            public void register(EngineRegistry registry) {
                register.accept(registry);
            }
        };
    }

    private static final IPlugin ENGINE = plugin(Identifier.ENGINE_NAMESPACE, registry -> {});
    private static final ScriptSignature PLAY = ScriptSignature.of("Plays a sound")
            .argument("name", EScriptType.SYMBOL).optional("volume", EScriptType.NUMBER);
    private static final ScriptSignature NOTHING = ScriptSignature.of("Nothing");
    private static final IHostFunction FIRST = call -> {};
    private static final IHostFunction SECOND = call -> {};

    private static List<String> names(List<HostFunction> functions) {
        return functions.stream().map(HostFunction::qualifiedName).collect(Collectors.toList());
    }

    @Test
    void modulesOfEveryPluginInTheirOrderWithTheirFunctions() {
        Registrations registrations = EngineRegistry.Collect(
                plugin(Identifier.ENGINE_NAMESPACE, registry -> registry.scripting().module("sound")
                        .function("play", PLAY, FIRST).function("stop", NOTHING, SECOND)),
                List.of(plugin("game", registry -> {
                    registry.scripting().module("stone").function("holder", NOTHING, FIRST);
                    // The same plugin adds to its module in another call
                    registry.scripting().module("stone").function("give", NOTHING, SECOND);
                    registry.scripting().module("empty");
                })));

        List<HostModule> modules = registrations.scriptModules();
        assertEquals(List.of("sound", "stone", "empty"),
                modules.stream().map(HostModule::name).collect(Collectors.toList()));
        assertEquals(Identifier.ENGINE_NAMESPACE, modules.get(0).plugin());
        assertEquals("game", modules.get(1).plugin());
        assertEquals(List.of("sound.play", "sound.stop"), names(modules.get(0).functions()));
        assertEquals(List.of("stone.holder", "stone.give"), names(modules.get(1).functions()));
        assertTrue(modules.get(2).functions().isEmpty());

        HostFunction play = modules.get(0).functions().get(0);
        assertEquals("sound", play.module());
        assertEquals("play", play.name());
        assertSame(PLAY, play.signature());
        assertSame(FIRST, play.body());
        assertEquals(Identifier.ENGINE_NAMESPACE, play.plugin());
        assertEquals("sound.play(name: string, volume?: number)", play.toString());
        assertThrows(UnsupportedOperationException.class, () -> modules.add(modules.get(0)));
        assertThrows(UnsupportedOperationException.class, () -> modules.get(0).functions().clear());
    }

    @Test
    void aModuleOfTwoPluginsNamesBoth() {
        IllegalStateException collision = assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(
                ENGINE, List.of(plugin("game", registry -> registry.scripting().module("stone")),
                        plugin("mod", registry -> registry.scripting().module("stone")))));
        assertTrue(collision.getMessage().contains("stone") && collision.getMessage().contains("game")
                && collision.getMessage().contains("mod"), collision.getMessage());

        IllegalStateException twice = assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(
                ENGINE, List.of(plugin("game", registry -> registry.scripting().module("stone")
                        .function("holder", NOTHING, FIRST).function("holder", NOTHING, SECOND)))));
        assertTrue(twice.getMessage().contains("holder"), twice.getMessage());
    }

    @Test
    void aModReplacesAFunctionOrAWholeModule() {
        Registrations registrations = EngineRegistry.Collect(ENGINE, List.of(
                plugin("game", registry -> {
                    registry.scripting().module("stone").function("holder", NOTHING, FIRST)
                            .function("give", NOTHING, FIRST);
                    registry.scripting().module("sound").function("play", PLAY, FIRST)
                            .function("stop", NOTHING, FIRST);
                }),
                plugin("mod", registry -> {
                    registry.scripting().replaceFunction("stone", "give", PLAY, SECOND);
                    registry.scripting().replaceModule("sound").function("beep", NOTHING, SECOND);
                })));

        List<HostModule> modules = registrations.scriptModules();
        // At the same place, owned by the plugin that replaced
        assertEquals(List.of("stone", "sound"), modules.stream().map(HostModule::name).collect(Collectors.toList()));
        assertEquals("game", modules.get(0).plugin());
        assertEquals(List.of("stone.holder", "stone.give"), names(modules.get(0).functions()));
        HostFunction give = modules.get(0).functions().get(1);
        assertSame(SECOND, give.body());
        assertSame(PLAY, give.signature());
        assertEquals("mod", give.plugin());
        assertSame(FIRST, modules.get(0).functions().get(0).body());

        assertEquals("mod", modules.get(1).plugin());
        assertEquals(List.of("sound.beep"), names(modules.get(1).functions()));
    }

    @Test
    void aFunctionWrittenInLuaTakesFunctionsAndGivesTables() {
        ModuleGlue glue = new ModuleGlue("game/stone.lua", () -> new byte[0], List.of(), (service, ref) -> { });
        Registrations registrations = EngineRegistry.Collect(ENGINE, List.of(plugin("game", registry -> registry
                .scripting().module("stone").scriptFunction("each", ScriptSignature.of("Calls for each stone")
                        .argument("visit", EScriptType.FUNCTION).returns("stones", EScriptType.TABLE)).glue(glue))));
        HostModule stone = registrations.scriptModules().get(registrations.scriptModules().size() - 1);
        assertSame(glue, stone.glue());
        assertTrue(stone.functions().get(0).isScripted());
        assertFalse(stone.functions().get(0).isMethod());

        // A function of Java neither takes nor returns a function; one glue per module
        assertThrows(IllegalArgumentException.class, () -> EngineRegistry.Collect(ENGINE, List.of(plugin("game",
                registry -> registry.scripting().module("stone").function("each", ScriptSignature.of("")
                        .argument("visit", EScriptType.FUNCTION), call -> { })))));
        assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(ENGINE, List.of(plugin("game",
                registry -> registry.scripting().module("stone").glue(glue).glue(glue)))));
    }

    @Test
    void replaceOfWhatIsAbsentFails() {
        assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(ENGINE,
                List.of(plugin("mod", registry -> registry.scripting().replaceModule("absent")))));
        IllegalStateException module = assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(ENGINE,
                List.of(plugin("mod", registry -> registry.scripting().replaceFunction("absent", "play", PLAY,
                        FIRST)))));
        assertTrue(module.getMessage().contains("absent.play") && module.getMessage().contains("mod"),
                module.getMessage());
        assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(ENGINE, List.of(
                plugin("game", registry -> registry.scripting().module("sound")),
                plugin("mod", registry -> registry.scripting().replaceFunction("sound", "play", PLAY, FIRST)))));
    }

    private static void refused(Consumer<ScriptingSection> register) {
        assertThrows(IllegalArgumentException.class, () -> EngineRegistry.Collect(ENGINE,
                List.of(plugin("game", registry -> register.accept(registry.scripting())))));
    }

    @Test
    void refusedAndReservedNames() {
        for (String name : new String[]{"", "Sound", "2d", "my-module", "my.module", "_private", "été"}) {
            refused(scripting -> scripting.module(name));
            refused(scripting -> scripting.module("fine").function(name, NOTHING, FIRST));
        }
        // A word of Lua is the name of nothing: sound.end() cannot be written
        for (String word : new String[]{"end", "function", "nil", "local", "goto"}) {
            refused(scripting -> scripting.module(word));
            refused(scripting -> scripting.module("fine").function(word, NOTHING, FIRST));
        }
        // A global of the scripts or a library of Lua is not the name of a module
        for (String global : new String[]{"math", "string", "print", "require", "pcall", "io", "os", "debug", "java",
                "coroutine", "self", "type"})
            refused(scripting -> scripting.module(global));

        // But it may be the name of a function of a module: entity.type(), sound.next()
        Registrations registrations = EngineRegistry.Collect(ENGINE, List.of(plugin("game",
                registry -> registry.scripting().module("entity").function("type", NOTHING, FIRST)
                        .function("camelCase_2", NOTHING, FIRST))));
        assertEquals(List.of("entity.type", "entity.camelCase_2"),
                names(registrations.scriptModules().get(0).functions()));
    }

    @Test
    void frozenAfterTheSetup() {
        EngineRegistry[] kept = new EngineRegistry[1];
        ScriptingSection[] section = new ScriptingSection[1];
        ScriptingSection.Module[] module = new ScriptingSection.Module[1];
        EngineRegistry.Collect(ENGINE, List.of(plugin("game", registry -> {
            kept[0] = registry;
            section[0] = registry.scripting();
            module[0] = section[0].module("stone");
        })));

        assertThrows(IllegalStateException.class, () -> kept[0].scripting());
        assertThrows(IllegalStateException.class, () -> section[0].module("late"));
        assertThrows(IllegalStateException.class, () -> section[0].replaceModule("stone"));
        assertThrows(IllegalStateException.class, () -> section[0].replaceFunction("stone", "give", NOTHING, FIRST));
        assertThrows(IllegalStateException.class, () -> module[0].function("late", NOTHING, FIRST));
    }

    @Test
    void aSignatureIsCheckedWhenItIsWritten() {
        assertThrows(IllegalArgumentException.class, () -> NOTHING.argument("a-b", EScriptType.NUMBER));
        assertThrows(IllegalArgumentException.class,
                () -> NOTHING.argument("x", EScriptType.NUMBER).argument("x", EScriptType.NUMBER));
        // Nothing required after an optional argument
        assertThrows(IllegalArgumentException.class,
                () -> NOTHING.optional("volume", EScriptType.NUMBER).argument("name", EScriptType.STRING));
        assertThrows(IllegalArgumentException.class,
                () -> NOTHING.returns("x", EScriptType.NUMBER).returnsOptional("x", EScriptType.NUMBER));

        ScriptSignature signature = PLAY.returns("length", EScriptType.NUMBER)
                .returnsOptional("channel", EScriptType.INTEGER);
        assertEquals("(name: string, volume?: number) -> length: number, channel?: integer", signature.toString());
        assertEquals("Plays a sound", signature.description());
        assertEquals(2, signature.arguments().size());
        assertTrue(signature.arguments().get(1).optional());
        assertEquals(EScriptType.SYMBOL, signature.arguments().get(0).type());
        // Immutable: PLAY has no result
        assertTrue(PLAY.results().isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> signature.arguments().clear());
    }

    static class Player extends Entity {}

    @Test
    void entityMethodsAndCallbacksOfEveryPlugin() {
        Registrations registrations = EngineRegistry.Collect(plugin(Identifier.ENGINE_NAMESPACE, registry -> registry
                        .scripting().entityMethod(Entity.class, "x", NOTHING, (entity, call) -> {})
                        .docOnlyMethod(Entity.class, "send", NOTHING).docOnlyField(Entity.class, "props", "Props")
                        .callback("init", NOTHING)),
                List.of(plugin("game", registry -> registry.scripting()
                        .entityMethod(Player.class, "takeStone", NOTHING, (player, call) -> {})
                        .callback("onInteract", ScriptSignature.of("Interacts").argument("who", EScriptType.ENTITY))
                        .replaceEntityMethod(Entity.class, "x", NOTHING, (entity, call) -> {}))));
        EntityScriptApi api = registrations.entityScripting();
        assertEquals(List.of("x", "send", "props", "takeStone"),
                api.methods().stream().map(EntityMethod::name).collect(Collectors.toList()));
        assertEquals("game", api.methods().get(0).plugin(), "replaced, in its place");
        assertTrue(api.methods().get(1).isDocOnly());
        assertTrue(api.methods().get(2).isField());
        assertEquals(Player.class, api.methods().get(3).type());
        assertTrue(api.methods().get(3).toString().endsWith("Player:takeStone()"), api.methods().get(3).toString());
        assertEquals(List.of("init", "onInteract"),
                api.callbacks().stream().map(EntityCallback::name).collect(Collectors.toList()));
    }

    @Test
    void aNameIsOneMethodOrOneCallbackWhateverTheClass() {
        IPlugin engine = plugin(Identifier.ENGINE_NAMESPACE, registry -> registry.scripting()
                .entityMethod(Entity.class, "pull", NOTHING, (entity, call) -> {}).docOnlyMethod(Entity.class,
                        "send", NOTHING).callback("onInteract", NOTHING));
        IllegalStateException twice = assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(engine,
                List.of(plugin("game", registry -> registry.scripting()
                        .entityMethod(Player.class, "pull", NOTHING, (player, call) -> {})))));
        assertTrue(twice.getMessage().contains("mightylib and game"), twice.getMessage());
        assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(engine, List.of(plugin("game",
                registry -> registry.scripting().entityMethod(Player.class, "onInteract", NOTHING,
                        (player, call) -> {})))));
        assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(engine, List.of(plugin("game",
                registry -> registry.scripting().callback("pull", NOTHING)))));
        assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(engine, List.of(plugin("game",
                registry -> registry.scripting().callback("onInteract", NOTHING)))));
        // What the glue makes is not replaced
        assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(engine, List.of(plugin("game",
                registry -> registry.scripting().replaceEntityMethod(Entity.class, "send", NOTHING,
                        (entity, call) -> {})))));
        // A method takes no VALUE (a callback may)
        assertThrows(IllegalArgumentException.class, () -> EngineRegistry.Collect(engine, List.of(plugin("game",
                registry -> registry.scripting().entityMethod(Player.class, "give",
                        ScriptSignature.of("Gives").argument("what", EScriptType.VALUE), (player, call) -> {})))));
        assertThrows(IllegalArgumentException.class, () -> EngineRegistry.Collect(engine, List.of(plugin("game",
                registry -> registry.scripting().module("stone").function("give",
                        ScriptSignature.of("Gives").argument("what", EScriptType.VALUE), call -> {})))));
        assertThrows(IllegalArgumentException.class, () -> EngineRegistry.Collect(engine, List.of(plugin("game",
                registry -> registry.scripting().entityMethod(Player.class, "end", NOTHING, (player, call) -> {})))));
    }

    static class Counter extends EntityComponent {}

    @Test
    void componentsOfEveryPluginWithTheirFunctions() {
        Registrations registrations = EngineRegistry.Collect(plugin(Identifier.ENGINE_NAMESPACE, registry -> registry
                        .scripting().component(Counter.class, "counter").function("get", NOTHING, (c, call) -> {})
                        .function("add", NOTHING, (c, call) -> {})),
                List.of(plugin("game", registry -> registry.scripting()
                        .replaceComponentFunction("counter", "add", NOTHING, (c, call) -> {}))));
        ScriptedComponent counter = registrations.entityScripting().components().get(0);
        assertEquals("counter", counter.name());
        assertEquals(Counter.class, counter.type());
        assertEquals(List.of("get", "add"), counter.functions().stream().map(ScriptedComponent.Function::name)
                .collect(Collectors.toList()));
        assertEquals("game", counter.functions().get(1).plugin());

        IPlugin engine = plugin(Identifier.ENGINE_NAMESPACE, registry -> registry.scripting()
                .component(Counter.class, "counter").function("get", NOTHING, (c, call) -> {}));
        // One name, one class; no method nor callback of the name
        assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(engine, List.of(plugin("game",
                registry -> registry.scripting().component(Counter.class, "tally")))));
        assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(engine, List.of(plugin("game",
                registry -> registry.scripting().component(EntityComponent.class, "counter")))));
        assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(engine, List.of(plugin("game",
                registry -> registry.scripting().entityMethod(Entity.class, "counter", NOTHING, (e, call) -> {})))));
        assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(engine, List.of(plugin("game",
                registry -> registry.scripting().callback("counter", NOTHING)))));
        assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(engine, List.of(plugin("game",
                registry -> registry.scripting().component(Counter.class, "counter")
                        .function("get", NOTHING, (c, call) -> {})))));
        // The same plugin adds to its component in another call
        ScriptedComponent twice = EngineRegistry.Collect(plugin(Identifier.ENGINE_NAMESPACE, registry -> {
            registry.scripting().component(Counter.class, "counter").function("get", NOTHING, (c, call) -> {});
            registry.scripting().component(Counter.class, "counter").function("add", NOTHING, (c, call) -> {});
        }), List.of()).entityScripting().components().get(0);
        assertEquals(2, twice.functions().size());
    }

    @Test
    void sixtyFourCallbacksAtMost() {
        IPlugin many = plugin(Identifier.ENGINE_NAMESPACE, registry -> {
            for (int i = 0; i < ScriptingSection.MAX_CALLBACKS; ++i)
                registry.scripting().callback("on" + i, NOTHING);
        });
        assertEquals(ScriptingSection.MAX_CALLBACKS, EngineRegistry.Collect(many, List.of()).entityScripting()
                .callbacks().size());
        assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(many, List.of(plugin("game",
                registry -> registry.scripting().callback("onOneMore", NOTHING)))));
    }

    @Test
    void aResultEntitiesAddsItsTableOutLast() {
        ScriptSignature found = NOTHING.argument("script", EScriptType.SYMBOL)
                .returns("found", EScriptType.ENTITIES);
        assertEquals("(script: string, out?: entities) -> found: entities", found.toString());
        assertEquals(ScriptSignature.OUT, found.arguments().get(1).name());
        assertEquals("(carrier: entity, other?: entity) -> was?: entity", NOTHING
                .argument("carrier", EScriptType.ENTITY).optional("other", EScriptType.ENTITY)
                .returnsOptional("was", EScriptType.ENTITY).toString());

        // A result only, one at most, always given; the arguments before it
        assertThrows(IllegalArgumentException.class, () -> NOTHING.argument("all", EScriptType.ENTITIES));
        assertThrows(IllegalArgumentException.class, () -> NOTHING.optional("all", EScriptType.ENTITIES));
        assertThrows(IllegalArgumentException.class, () -> found.returns("more", EScriptType.ENTITIES));
        assertThrows(IllegalArgumentException.class, () -> NOTHING.returnsOptional("all", EScriptType.ENTITIES));
        assertThrows(IllegalArgumentException.class, () -> found.optional("x", EScriptType.NUMBER));
        // out is taken by the result
        assertThrows(IllegalArgumentException.class, () -> NOTHING.optional("out", EScriptType.NUMBER)
                .returns("found", EScriptType.ENTITIES));
        assertEquals(EScriptType.NUMBER, found.returns("count", EScriptType.NUMBER).results().get(1).type());
    }

    @Test
    void declarablesOfEveryPluginReplacedAndCollisionsNamed() {
        ScriptFields fields = ScriptFields.of("A lamp").field("strength", EScriptFieldType.NUMBER, "Strength");
        IDeclarationReader first = (entity, read) -> null;
        IDeclarationReader second = (entity, read) -> null;
        EntityScriptApi api = EngineRegistry.Collect(ENGINE, List.of(
                plugin("game", registry -> registry.scripting().declarable("lamp", fields, first)
                        .declarable("torch", fields, first)),
                plugin("mod", registry -> registry.scripting().replaceDeclarable("lamp", fields, second))))
                .entityScripting();
        assertEquals(List.of("lamp", "torch"), api.declarables().stream().map(ScriptDeclarable::name)
                .collect(Collectors.toList()), "a replaced one keeps its place");
        assertSame(second, api.declarables().get(0).reader());
        assertEquals("mod", api.declarables().get(0).plugin());
        assertEquals("number", api.declarables().get(0).fields().fields().get(0).type().label());

        IllegalStateException collision = assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(
                ENGINE, List.of(plugin("game", registry -> registry.scripting().declarable("lamp", fields, first)),
                        plugin("mod", registry -> registry.scripting().declarable("lamp", fields, second)))));
        assertTrue(collision.getMessage().contains("game") && collision.getMessage().contains("mod"),
                collision.getMessage());
        assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(ENGINE, List.of(plugin("mod",
                registry -> registry.scripting().replaceDeclarable("lamp", fields, second)))));
        refused(scripting -> scripting.declarable("Lamp", fields, first));
        refused(scripting -> scripting.declarable("end", fields, first));
        assertThrows(IllegalArgumentException.class, () -> fields.field("strength", EScriptFieldType.NUMBER, "Twice"));
        assertThrows(IllegalArgumentException.class, () -> fields.field("Big", EScriptFieldType.NUMBER, "Refused"));
    }
}
