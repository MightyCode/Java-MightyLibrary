package io.github.mightycode.mightylib.registry;

import io.github.mightycode.mightylib.graphics.renderer._2D.batch.BatchFormat;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.BatchFormats;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.EBatchAttributeType;
import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.InputAxis;
import io.github.mightycode.mightylib.inputs.InputManager;
import io.github.mightycode.mightylib.inputs.InputScheme;
import io.github.mightycode.mightylib.inputs.TestInputs;
import io.github.mightycode.mightylib.inputs.inputType.IAction;
import io.github.mightycode.mightylib.options.ChoiceType;
import io.github.mightycode.mightylib.options.IOptionValues;
import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.options.OptionDeclaration;
import io.github.mightycode.mightylib.options.OptionType;
import io.github.mightycode.mightylib.options.ToggleType;
import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.FakeLoader;
import io.github.mightycode.mightylib.resources.map.MapReadersTestAccess;
import io.github.mightycode.mightylib.resources.map.TextTileMapReader;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.source.FolderSource;
import io.github.mightycode.mightylib.resources.source.IResourceSource;
import io.github.mightycode.mightylib.resources.source.ResourceSources;
import io.github.mightycode.mightylib.resources.source.SourceEntry;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.SceneArguments;
import io.github.mightycode.mightylib.scenes.screen.IOptionBlockFactory;
import io.github.mightycode.mightylib.scenes.screen.IOptionWidgetFactory;
import io.github.mightycode.mightylib.scenes.screen.Screen;
import io.github.mightycode.mightylib.saves.SaveDeclaration;
import io.github.mightycode.mightylib.saves.SavedObject;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import static io.github.mightycode.mightylib.inputs.inputType.Bindings.any;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.button;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.format;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.key;
import static org.junit.jupiter.api.Assertions.*;

// The registration phase: order, collisions, replace, namespaces, freeze
class EngineRegistryTest {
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

    private static IPlugin engine(Consumer<EngineRegistry> register) {
        return plugin(Identifier.ENGINE_NAMESPACE, register);
    }

    private static final IPlugin EMPTY_ENGINE = engine(registry -> {});

    private static BaseCommand command(Identifier id) {
        return new BaseCommand(id, ECommandLevel.USER, "A command of the tests") {
            @Override
            protected void syntax(CommandNode root) {
                root.executes(context -> CommandResult.ok("done"));
            }
        };
    }

    @Test
    void engineFirstThenPluginsInTheirOrder() {
        List<String> calls = new ArrayList<>();
        FakeLoader engineLoader = new FakeLoader();
        OtherLoader gameLoader = new OtherLoader();

        Registrations registrations = EngineRegistry.Collect(
                engine(registry -> {
                    calls.add(registry.namespace());
                    registry.resources().add(engineLoader);
                }),
                List.of(plugin("game", registry -> {
                    calls.add(registry.namespace());
                    registry.resources().add(gameLoader);
                    registry.commands().register(command(registry.id("menu")));
                }), plugin("mod", registry -> calls.add(registry.namespace()))));

        assertEquals(List.of("mightylib", "game", "mod"), calls);
        assertEquals(List.of("mightylib", "game", "mod"), registrations.plugins());
        assertEquals(List.of(engineLoader, gameLoader), registrations.loaders());
        assertEquals(1, registrations.commands("game").size());
        assertTrue(registrations.commands("mod").isEmpty());
        assertTrue(registrations.isFrozen());
    }

    @Test
    void collisionNamesBothPlugins() {
        IllegalStateException loaders = assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(
                engine(registry -> registry.resources().add(new FakeLoader())),
                List.of(plugin("game", registry -> registry.resources().add(new FakeLoader())))));
        assertTrue(loaders.getMessage().contains("mightylib") && loaders.getMessage().contains("game"),
                loaders.getMessage());

        IllegalStateException commands = assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(
                EMPTY_ENGINE,
                List.of(plugin("game", registry -> {
                    registry.commands().register(command(registry.id("menu")));
                    registry.commands().register(command(registry.id("menu")));
                }))));
        assertTrue(commands.getMessage().contains("game:menu"), commands.getMessage());

        // A module of the scripts is a global name of every script: one plugin per name
        IllegalStateException modules = assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(
                engine(registry -> registry.scripting().module("sound")),
                List.of(plugin("game", registry -> registry.scripting().module("sound")))));
        assertTrue(modules.getMessage().contains("sound") && modules.getMessage().contains("mightylib")
                && modules.getMessage().contains("game"), modules.getMessage());
    }

    // A later plugin replaces an entry of the engine or of another plugin: it owns it, at the same place
    @Test
    void replaceTakesTheEntryOfAPreviousPlugin() {
        BaseCommand engineHelp = command(Identifier.of("mightylib", "help"));
        BaseCommand gameHelp = command(Identifier.of("mightylib", "help"));
        FakeLoader gameLoader = new FakeLoader();

        Registrations registrations = EngineRegistry.Collect(
                engine(registry -> {
                    registry.commands().register(engineHelp);
                    registry.resources().add(new FakeLoader()).add(new OtherLoader());
                }),
                List.of(plugin("game", registry -> {
                    registry.commands().replace(gameHelp);
                    registry.resources().replace(gameLoader);
                })));

        assertTrue(registrations.commands("mightylib").isEmpty());
        assertEquals(List.of(gameHelp), registrations.commands("game"));
        assertSame(gameLoader, registrations.loaders().get(0));
        assertEquals(2, registrations.loaders().size());
    }

    private static final InputAction JUMP = InputAction.of("game:jump");
    private static final InputAction FREE = InputAction.of("game:free");
    private static final InputAxis LOOK = InputAxis.of("game:look");

    private static final IPlugin INPUTS_OF_A_GAME = plugin("game", registry -> registry.inputs()
            .action(JUMP, any(key(GLFW.GLFW_KEY_SPACE), button(Gamepad.BUTTON_SOUTH))).action(FREE).axis(LOOK));

    // The entries of an action on the keyboard, then on the gamepads
    private static List<String> entries(InputAction action, IPlugin... plugins) {
        InputManager inputs = TestInputs.Manager(EngineRegistry.Collect(EMPTY_ENGINE, List.of(plugins)).inputs());
        inputs.bindDefaults(true);
        List<IAction> entries = new ArrayList<>(inputs.bindings(action).entries(InputScheme.KEYBOARD_MOUSE));
        entries.addAll(inputs.bindings(action).gamepads());
        return entries.stream().map(entry -> format(entry)).collect(Collectors.toList());
    }

    private static IPlugin extension(String namespace, InputAction action, int key) {
        return plugin(namespace, registry -> registry.inputs().extend(action, key(key)));
    }

    // The defaults of the previous plugin are kept, in their order, and so is its hold on the action
    @Test
    void extendAddsAnInputAfterTheDefaults() {
        IPlugin mod = extension("mod", JUMP, GLFW.GLFW_KEY_W);
        assertEquals(List.of("key:SPACE", "key:W", "button:SOUTH"), entries(JUMP, INPUTS_OF_A_GAME, mod));
        assertEquals(List.of("key:SPACE", "key:W", "key:UP", "button:SOUTH"),
                entries(JUMP, INPUTS_OF_A_GAME, mod, extension("other", JUMP, GLFW.GLFW_KEY_UP)));
        assertEquals(List.of("key:F"), entries(FREE, INPUTS_OF_A_GAME, extension("mod", FREE, GLFW.GLFW_KEY_F)));
    }

    @Test
    void aLaterReplaceDropsWhatWasAdded() {
        IPlugin replacement = plugin("other", registry -> registry.inputs().replace(JUMP, key(GLFW.GLFW_KEY_J)));
        assertEquals(List.of("key:J"),
                entries(JUMP, INPUTS_OF_A_GAME, extension("mod", JUMP, GLFW.GLFW_KEY_W), replacement));
        assertEquals(List.of("key:J", "key:W"),
                entries(JUMP, INPUTS_OF_A_GAME, replacement, extension("mod", JUMP, GLFW.GLFW_KEY_W)));
    }

    @Test
    void onlyAKnownActionIsExtended() {
        String unknown = assertThrows(IllegalStateException.class, () -> entries(JUMP,
                extension("mod", JUMP, GLFW.GLFW_KEY_W), INPUTS_OF_A_GAME)).getMessage();
        assertTrue(unknown.contains("game:jump") && unknown.contains("mod"), unknown);

        String axis = assertThrows(IllegalStateException.class, () -> entries(JUMP, INPUTS_OF_A_GAME,
                extension("mod", InputAction.of("game:look"), GLFW.GLFW_KEY_W))).getMessage();
        assertTrue(axis.contains("is an axis"), axis);
    }

    private abstract static class Room extends Scene {}

    // The arguments of a scene go with it: a later plugin replaces them with the scene, null = any words
    @Test
    void replaceOfASceneReplacesItsArguments() {
        SceneArguments gameArguments = SceneArguments.create().required("room", Arguments.word(), "The room");
        SceneArguments modArguments = SceneArguments.create().optional("arrival", Arguments.integer(), "The arrival");
        Identifier room = Identifier.of("game", "room");
        Identifier free = Identifier.of("game", "free");

        Registrations registrations = EngineRegistry.Collect(EMPTY_ENGINE, List.of(
                plugin("game", registry -> registry.scenes()
                        .register(room, Room.class, () -> null, "A room", gameArguments)
                        .register(free, Room.class, () -> null, "Any words", gameArguments)),
                plugin("mod", registry -> registry.scenes()
                        .replace(room, Room.class, () -> null, "The room of the mod", modArguments)
                        .replace(free, Room.class, () -> null, "Any words again"))));

        assertSame(modArguments, registrations.scenes().find("game:room").arguments());
        assertNull(registrations.scenes().find("game:free").arguments());
    }

    private abstract static class Pause extends Screen {}

    // A mod replaces the pause of the game; registering it twice names the two plugins
    @Test
    void aLaterPluginReplacesAScreen() {
        Identifier pause = Identifier.of("game", "pause");
        IPlugin game = plugin("game",
                registry -> registry.screens().register(pause, Pause.class, () -> null, "The pause"));
        Registrations registrations = EngineRegistry.Collect(EMPTY_ENGINE, List.of(game,
                plugin("mod", registry -> registry.screens().replace(pause, Pause.class, () -> null, "Of the mod"))));
        assertEquals("Of the mod", registrations.screens().require(pause).description());
        assertThrows(IllegalStateException.class, () -> registrations.screens().declare(Identifier.of("game", "late"),
                Pause.class, () -> null, "Frozen"));
        assertThrows(IllegalArgumentException.class, () -> EngineRegistry.Collect(EMPTY_ENGINE, List.of(game,
                plugin("mod", registry -> registry.screens().register(pause, Pause.class, () -> null, "Not its own")))));
        assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(EMPTY_ENGINE, List.of(
                plugin("mod", registry -> registry.screens().replace(pause, Pause.class, () -> null, "Nothing there")))));
    }

    private static OptionDeclaration<?> onlyOption(Registrations registrations) {
        assertEquals(1, registrations.options().size());
        return registrations.options().get(0);
    }

    @Test
    void anOptionIsRegisteredOnceInItsNamespace() {
        Option<Boolean> subtitles = Option.toggle("game:subtitles", true);
        IPlugin game = plugin("game", registry -> registry.options().register(subtitles, (engine, value) -> {}));

        OptionDeclaration<?> declaration = onlyOption(EngineRegistry.Collect(EMPTY_ENGINE, List.of(game)));
        assertSame(subtitles, declaration.option());
        assertNotNull(declaration.effect());
        assertEquals("game", declaration.plugin());

        assertThrows(IllegalArgumentException.class, () -> EngineRegistry.Collect(EMPTY_ENGINE,
                List.of(game, plugin("mod", registry -> registry.options().register(subtitles)))));
        assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(EMPTY_ENGINE,
                List.of(plugin("game", registry -> registry.options().register(subtitles).register(subtitles)))));
    }

    // The replacement keeps the effect unless it gives its own, and the class of the values
    @Test
    void aLaterPluginReplacesAnOption() {
        Option<Float> volume = Option.range("game:volume", 1f, 0f, 1f, 0f);
        IPlugin game = plugin("game", registry -> registry.options().register(volume, (engine, value) -> {}));
        Option<Float> louder = Option.range("game:volume", 1f, 0f, 2f, 0f);

        Registrations kept = EngineRegistry.Collect(EMPTY_ENGINE,
                List.of(game, plugin("mod", registry -> registry.options().replace(louder))));
        assertSame(louder, onlyOption(kept).option());
        assertEquals("mod", onlyOption(kept).plugin());
        assertSame(onlyOption(EngineRegistry.Collect(EMPTY_ENGINE, List.of(game))).effect().getClass(),
                onlyOption(kept).effect().getClass());

        Registrations changed = EngineRegistry.Collect(EMPTY_ENGINE,
                List.of(game, plugin("mod", registry -> registry.options().replace(louder, (engine, value) -> {}))));
        assertNotSame(onlyOption(kept).effect().getClass(), onlyOption(changed).effect().getClass());

        assertThrows(IllegalArgumentException.class, () -> EngineRegistry.Collect(EMPTY_ENGINE, List.of(game,
                plugin("mod", registry -> registry.options().replace(Option.toggle("game:volume", true))))));
        assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(EMPTY_ENGINE,
                List.of(plugin("mod", registry -> registry.options().replace(volume)))));
    }

    @Test
    void theLastPluginGivesTheDefaultOfAnOption() {
        Option<Float> volume = Option.range("game:volume", 1f, 0f, 1f, 0f);
        IPlugin game = plugin("game", registry -> registry.options().register(volume));

        OptionDeclaration<?> declaration = onlyOption(EngineRegistry.Collect(EMPTY_ENGINE, List.of(game,
                plugin("first", registry -> registry.options().defaultValue(volume, 0.5f)),
                plugin("second", registry -> registry.options().defaultValue(volume, 0.25f)))));
        assertEquals(0.25f, declaration.option().defaultValue());
        assertEquals("game", declaration.plugin());
        assertEquals(1f, volume.defaultValue());

        assertThrows(IllegalArgumentException.class, () -> EngineRegistry.Collect(EMPTY_ENGINE, List.of(game,
                plugin("mod", registry -> registry.options().defaultValue(volume, 3f)))));
        assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(EMPTY_ENGINE,
                List.of(plugin("mod", registry -> registry.options().defaultValue(volume, 0.5f)))));
    }

    @Test
    void aPluginHidesTheOptionOfAnother() {
        Option<Float> volume = Option.range("game:volume", 1f, 0f, 1f, 0f).label("Volume");
        IPlugin game = plugin("game", registry -> registry.options().register(volume, (engine, value) -> {}));

        OptionDeclaration<?> declaration = onlyOption(EngineRegistry.Collect(EMPTY_ENGINE, List.of(game,
                plugin("mod", registry -> registry.options().hide(volume)))));
        assertTrue(declaration.option().isHidden());
        assertEquals("Volume", declaration.option().label());
        assertEquals("game", declaration.plugin());
        assertNotNull(declaration.effect());
        assertFalse(volume.isHidden());

        assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(EMPTY_ENGINE,
                List.of(plugin("mod", registry -> registry.options().hide(volume)))));
    }

    private static final Option<Boolean> FIRST = Option.toggle("game:first", true).page("Sound");
    private static final Option<Boolean> SECOND = Option.toggle("game:second", true).page("Sound");
    private static final Option<Boolean> THIRD = Option.toggle("game:third", true).page("Sound");
    private static final Option<Boolean> FOURTH = Option.toggle("game:fourth", true).page("Sound");
    private static final Option<Boolean> ELSEWHERE = Option.toggle("game:elsewhere", true).page("Picture");
    private static final IPlugin FIVE_OPTIONS = plugin("game", registry -> registry.options()
            .register(FIRST).register(SECOND).register(THIRD).register(FOURTH).register(ELSEWHERE));

    private static void assertOrder(Consumer<OptionsSection> moves, Option<?>... expected) {
        Registrations registrations = EngineRegistry.Collect(EMPTY_ENGINE,
                List.of(FIVE_OPTIONS, plugin("mod", registry -> moves.accept(registry.options()))));
        List<Identifier> identifiers = new ArrayList<>();
        for (Option<?> option : expected)
            identifiers.add(option.identifier());
        assertEquals(identifiers, registrations.optionOrder());
        List<Identifier> registered = new ArrayList<>();
        registrations.options().forEach(declaration -> registered.add(declaration.option().identifier()));
        assertEquals(List.of(FIRST.identifier(), SECOND.identifier(), THIRD.identifier(), FOURTH.identifier(),
                ELSEWHERE.identifier()), registered.subList(0, 5), "the registrations stay in their order");
    }

    @Test
    void optionsMoveNextToAnother() {
        assertOrder(options -> {}, FIRST, SECOND, THIRD, FOURTH, ELSEWHERE);
        assertOrder(options -> options.moveAfter(FIRST, FOURTH), FIRST, FOURTH, SECOND, THIRD, ELSEWHERE);
        assertOrder(options -> options.moveAfter(FOURTH, FIRST), SECOND, THIRD, FOURTH, FIRST, ELSEWHERE);
        assertOrder(options -> options.moveBefore(FIRST, THIRD), THIRD, FIRST, SECOND, FOURTH, ELSEWHERE);
        assertOrder(options -> options.moveBefore(FOURTH, FIRST), SECOND, THIRD, FIRST, FOURTH, ELSEWHERE);
        // In the order given, from both sides of the anchor
        assertOrder(options -> options.moveAfter(SECOND, FOURTH, FIRST), SECOND, FOURTH, FIRST, THIRD, ELSEWHERE);
        assertOrder(options -> options.moveBefore(SECOND, FOURTH, FIRST), FOURTH, FIRST, SECOND, THIRD, ELSEWHERE);
        // One after the other: the last call is the nearest
        assertOrder(options -> options.moveAfter(FIRST, THIRD).moveAfter(FIRST, FOURTH),
                FIRST, FOURTH, THIRD, SECOND, ELSEWHERE);
    }

    @Test
    void aMovedOptionKeepsItsPlace() {
        Option<Boolean> late = Option.toggle("mod:late", true).page("Sound");
        assertOrder(options -> options.moveBefore(FIRST, FOURTH).replace(FOURTH.label("Of the mod")).hide(FOURTH)
                        .defaultValue(FOURTH, false).register(late),
                FOURTH, FIRST, SECOND, THIRD, ELSEWHERE, late);
    }

    @Test
    void mistakesOfAMoveAreRefused() {
        Option<Boolean> unknown = Option.toggle("game:unknown", true).page("Sound");
        List<Consumer<OptionsSection>> notRegistered = List.of(options -> options.moveAfter(unknown, FIRST),
                options -> options.moveBefore(FIRST, SECOND, unknown));
        for (Consumer<OptionsSection> move : notRegistered)
            assertThrows(IllegalStateException.class, () -> assertOrder(move));

        List<Consumer<OptionsSection>> mistakes = List.of(options -> options.moveAfter(FIRST),
                options -> options.moveAfter(FIRST, SECOND, FIRST), options -> options.moveBefore(FIRST, SECOND, SECOND));
        for (Consumer<OptionsSection> move : mistakes)
            assertThrows(IllegalArgumentException.class, () -> assertOrder(move));
    }

    // The page of the declaration counts, not the one of the constant the plugin has
    @Test
    void anOptionOfAnotherPageDoesNotMove() {
        List<LogEntry> logs = new CopyOnWriteArrayList<>();
        ILogListener listener = logs::add;
        Logger.AddListener(listener);
        try {
            assertOrder(options -> options.moveAfter(FIRST, ELSEWHERE, FOURTH),
                    FIRST, FOURTH, SECOND, THIRD, ELSEWHERE);
            assertEquals(1, warnings(logs, "game:elsewhere"));

            logs.clear();
            assertOrder(options -> options.replace(ELSEWHERE.page("Sound")).moveAfter(FIRST, ELSEWHERE),
                    FIRST, ELSEWHERE, SECOND, THIRD, FOURTH);
            assertEquals(0, warnings(logs, "game:elsewhere"));
            assertOrder(options -> options.replace(FOURTH.page("Picture")).moveAfter(FIRST, FOURTH),
                    FIRST, SECOND, THIRD, FOURTH, ELSEWHERE);
            assertEquals(1, warnings(logs, "game:fourth"));
        } finally {
            Logger.RemoveListener(listener);
        }
    }

    private static long warnings(List<LogEntry> logs, String text) {
        return logs.stream().filter(entry -> entry.level() == ELogLevel.WARNING && entry.message().contains(text))
                .count();
    }

    @Test
    void thePagesOfTheLastPluginComeFirst() {
        Registrations registrations = EngineRegistry.Collect(EMPTY_ENGINE, List.of(
                plugin("game", registry -> registry.options().pages("Game", "Sound", "Picture")),
                plugin("mod", registry -> registry.options().pages("Game", "Mod"))));
        assertEquals(List.of("Game", "Mod", "Sound", "Picture"), registrations.optionPages());
    }

    // A type of a game, and one that extends it
    private static class InitialsType implements OptionType<String> {
        @Override
        public Class<String> valueClass() { return String.class; }

        @Override
        public Object write(String value) { return value; }

        @Override
        public String read(Object json) { return json.toString(); }

        @Override
        public String constrain(String value, IOptionValues values) { return value; }
    }

    private static final class LongInitialsType extends InitialsType {}

    @Test
    void theWidgetsOfTheOptionsByTheirType() {
        IOptionWidgetFactory<String> mine = (option, look, change) -> null;
        IOptionWidgetFactory<Boolean> first = (option, look, change) -> null, second = (option, look, change) -> null;
        IPlugin engine = engine(registry -> registry.options().widget(ToggleType.class, first));
        OptionType<Boolean> toggle = Option.toggle("game:hints", true).type();

        Registrations registrations = EngineRegistry.Collect(engine,
                List.of(plugin("game", registry -> registry.options().widget(InitialsType.class, mine))));
        assertSame(first, registrations.optionWidget(toggle));
        assertSame(mine, registrations.optionWidget(new InitialsType()));
        assertSame(mine, registrations.optionWidget(new LongInitialsType()), "of the class it extends");
        assertNull(registrations.optionWidget(Option.integer("game:lives", 3, 1, 9).type()));

        assertSame(second, EngineRegistry.Collect(engine, List.of(plugin("mod",
                registry -> registry.options().replaceWidget(ToggleType.class, second)))).optionWidget(toggle));
        IOptionWidgetFactory<Object> choices = (option, look, change) -> null;
        assertSame(choices, EngineRegistry.Collect(engine, List.of(plugin("game",
                        registry -> registry.options().widget(ChoiceType.TypeClass(), choices))))
                .optionWidget(Option.choice("game:language", "en", List.of("en", "fr")).type()));

        assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(engine,
                List.of(plugin("mod", registry -> registry.options().widget(ToggleType.class, second)))));
        assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(engine,
                List.of(plugin("mod", registry -> registry.options().replaceWidget(InitialsType.class, mine)))));
    }

    // The options of a type and of those that extend it have one block; the class it was registered with tells which
    @Test
    void blocksByTypeOfOptions() {
        IOptionBlockFactory<String> first = (options, look, draft) -> null, second = (options, look, draft) -> null;
        IPlugin engine = engine(registry -> registry.options().block(InitialsType.class, first));
        Registrations registrations = EngineRegistry.Collect(engine, List.of());
        assertSame(InitialsType.class, registrations.optionBlockClass(new InitialsType()));
        assertSame(InitialsType.class, registrations.optionBlockClass(new LongInitialsType()));
        assertNull(registrations.optionBlockClass(Option.toggle("game:hints", true).type()));
        assertSame(first, registrations.optionBlock(InitialsType.class));
        assertNull(registrations.optionBlock(LongInitialsType.class));

        assertSame(second, EngineRegistry.Collect(engine, List.of(plugin("mod",
                registry -> registry.options().replaceBlock(InitialsType.class, second)))).optionBlock(InitialsType.class));
        assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(engine,
                List.of(plugin("mod", registry -> registry.options().block(InitialsType.class, second)))));
        assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(engine,
                List.of(plugin("mod", registry -> registry.options().replaceBlock(LongInitialsType.class, second)))));
    }

    // The formats of the batch programs: by shader name, a collision names both plugins, a later plugin replaces
    @Test
    void batchFormatsByShaderName() {
        BatchFormat mine = BatchFormat.builder("mine").vertex("aPos", 2, EBatchAttributeType.FLOAT).build();
        Registrations registrations = EngineRegistry.Collect(
                engine(registry -> registry.shaders().batchFormat("sprite2D", BatchFormats.SPRITE)
                        .batchFormat("other", BatchFormats.SPRITE)),
                List.of(plugin("game", registry -> registry.shaders().replaceBatchFormat("other", mine)
                        .batchFormat("myShape", mine))));

        assertEquals(List.of("sprite2D", "other", "myShape"), List.copyOf(registrations.batchFormats().keySet()));
        assertSame(mine, registrations.batchFormats().get("other"));

        IllegalStateException twice = assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(
                engine(registry -> registry.shaders().batchFormat("sprite2D", BatchFormats.SPRITE)),
                List.of(plugin("game", registry -> registry.shaders().batchFormat("sprite2D", mine)))));
        assertTrue(twice.getMessage().contains("mightylib") && twice.getMessage().contains("game"));
        assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(EMPTY_ENGINE,
                List.of(plugin("game", registry -> registry.shaders().replaceBatchFormat("none", mine)))));
    }

    // Readers of the files by type and extension: the engine's, those of the plugins; one per extension
    @Test
    void readersOfTheFilesByExtension() {
        MapReadersTestAccess.FakeMapReader fake = new MapReadersTestAccess.FakeMapReader();
        Registrations registrations = EngineRegistry.Collect(
                engine(registry -> registry.resources().reader(new TextTileMapReader())),
                List.of(plugin("game", registry -> registry.resources().reader(fake))));
        assertInstanceOf(TextTileMapReader.class, registrations.readers().find(TileMap.class, "a.tilemap"));
        assertSame(fake, registrations.readers().find(TileMap.class, "a.fakemap"));

        IllegalStateException twice = assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(
                engine(registry -> registry.resources().reader(new TextTileMapReader())),
                List.of(plugin("game", registry -> registry.resources().reader(new TextTileMapReader())))));
        assertTrue(twice.getMessage().contains("mightylib") && twice.getMessage().contains("game")
                && twice.getMessage().contains(".tilemap"), twice.getMessage());

        TextTileMapReader mine = new TextTileMapReader();
        Registrations replaced = EngineRegistry.Collect(
                engine(registry -> registry.resources().reader(new TextTileMapReader())),
                List.of(plugin("game", registry -> registry.resources().replaceReader(mine))));
        assertSame(mine, replaced.readers().find(TileMap.class, "a.tilemap"));
        assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(EMPTY_ENGINE,
                List.of(plugin("game", registry -> registry.resources().replaceReader(mine)))));
    }

    @Test
    void replaceOfAnAbsentEntryFails() {
        assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(EMPTY_ENGINE,
                List.of(plugin("game", registry -> registry.commands().replace(command(registry.id("menu")))))));
        assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(EMPTY_ENGINE,
                List.of(plugin("game", registry -> registry.resources().replace(new FakeLoader())))));
    }

    // A plugin registers the identifiers of its namespace only
    @Test
    void otherNamespaceIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> EngineRegistry.Collect(EMPTY_ENGINE,
                List.of(plugin("game", registry -> registry.commands().register(command(Identifier.of("mod", "x")))))));
        assertThrows(IllegalArgumentException.class, () -> EngineRegistry.Collect(EMPTY_ENGINE,
                List.of(plugin("game", registry -> registry.commands().register(
                        command(Identifier.of("mightylib", "help")))))));
    }

    @Test
    void namespacesOfThePlugins() {
        assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(EMPTY_ENGINE,
                List.of(plugin("game", registry -> {}), plugin("game", registry -> {}))));
        assertThrows(IllegalArgumentException.class, () -> EngineRegistry.Collect(EMPTY_ENGINE,
                List.of(plugin("mightylib", registry -> {}))));
        assertThrows(IllegalArgumentException.class, () -> EngineRegistry.Collect(EMPTY_ENGINE,
                List.of(plugin("Bad Name", registry -> {}))));
        assertThrows(IllegalArgumentException.class, () -> EngineRegistry.Collect(plugin("game", registry -> {}),
                List.of()));
    }

    // A registry kept by a plugin can't be used after the phase
    @Test
    void registryIsFrozenAfterThePhase() {
        EngineRegistry[] kept = new EngineRegistry[1];
        Registrations registrations = EngineRegistry.Collect(EMPTY_ENGINE,
                List.of(plugin("game", registry -> kept[0] = registry)));

        assertTrue(registrations.isFrozen());
        assertThrows(IllegalStateException.class, () -> kept[0].resources());
        assertThrows(IllegalStateException.class, () -> kept[0].commands());
        assertThrows(IllegalStateException.class, () -> kept[0].options());
        assertThrows(IllegalStateException.class, () -> kept[0].scripting());
        assertThrows(UnsupportedOperationException.class, () -> registrations.loaders().add(new FakeLoader()));
    }

    @Test
    void sourcesOfResourcesEngineThenGameThenPlugins() {
        FolderSource engineSource = new FolderSource("engine");
        FolderSource game = new FolderSource("game");
        FolderSource first = new FolderSource("first");
        FolderSource second = new FolderSource("second");
        FolderSource mod = new FolderSource("mod");

        Registrations registrations = EngineRegistry.Collect(engine(registry -> registry.resources().source(engineSource)),
                List.of(plugin("game", registry -> registry.resources().source(first).source(second)),
                        plugin("other", registry -> {}),
                        plugin("mod", registry -> registry.resources().source(mod))));

        assertEquals(List.of(first, second), registrations.sources("game"));
        assertTrue(registrations.sources("other").isEmpty());

        ResourceSources stack = registrations.resourceSources(game);
        assertEquals(List.of(engineSource, game, first, second, mod), stack.sources());
        assertEquals("mightylib", stack.owner(engineSource));
        assertEquals(ResourceSources.GAME_OWNER, stack.owner(game));
        assertEquals("game", stack.owner(second));
        assertEquals("mod", stack.owner(mod));
    }

    // An empty source that records its closing
    private static final class ClosingSource implements IResourceSource {
        int closed;

        @Override
        public String name() {
            return "closing";
        }

        @Override
        public boolean exists(String path) {
            return false;
        }

        @Override
        public boolean isFolder(String path) {
            return false;
        }

        @Override
        public InputStream open(String path) throws IOException {
            throw new NoSuchFileException(path);
        }

        @Override
        public long size(String path) {
            return -1;
        }

        @Override
        public List<SourceEntry> list(String folder) {
            return List.of();
        }

        @Override
        public Optional<Path> localFile(String path) {
            return Optional.empty();
        }

        @Override
        public void close() {
            ++closed;
        }
    }

    @Test
    void sourcesClosedWhenTheStackCanNotBeBuilt() {
        ClosingSource twice = new ClosingSource();
        ClosingSource other = new ClosingSource();
        ClosingSource game = new ClosingSource();
        Registrations registrations = EngineRegistry.Collect(EMPTY_ENGINE,
                List.of(plugin("game", registry -> registry.resources().source(other).source(twice)),
                        plugin("mod", registry -> registry.resources().source(twice))));

        assertThrows(IllegalArgumentException.class, () -> registrations.resourceSources(game));
        assertTrue(other.closed > 0);
        assertTrue(twice.closed > 0);
        assertEquals(1, game.closed);
    }

    @Test
    void classpathSourceOfAPluginUnderItsNamespace() {
        Registrations registrations = EngineRegistry.Collect(EMPTY_ENGINE,
                List.of(plugin("game", registry -> registry.resources().classpath().folder("folder"))));

        List<IResourceSource> sources = registrations.sources("game");
        assertEquals("classpath:assets/game/", sources.get(0).name());
        assertEquals("folder:folder/", sources.get(1).name());
    }

    @Test
    void sourcesFrozenAfterThePhase() {
        ResourcesSection[] kept = new ResourcesSection[1];
        Registrations registrations = EngineRegistry.Collect(EMPTY_ENGINE,
                List.of(plugin("game", registry -> kept[0] = registry.resources())));
        assertThrows(IllegalStateException.class, () -> kept[0].folder("late"));
        assertThrows(IllegalStateException.class, () -> kept[0].classpath());
        assertThrows(UnsupportedOperationException.class,
                () -> registrations.sources("game").add(new FolderSource("late")));
    }

    // A second type of data, different from FakeData
    private static class OtherLoader extends FakeLoader {
        @Override
        public Class<? extends DataType> getType() {
            return OtherData.class;
        }

        @Override
        public String getResourceNameType() {
            return "Other";
        }
    }

    private abstract static class OtherData extends DataType {
        OtherData() {
            super(TYPE_SET_UP.IMMEDIATELY_IN_CURRENT_CONTEXT, "other");
        }
    }

    // ---- Saves ----

    private static SavedObject<Object> savedObject(String identifier) {
        return SavedObject.of(identifier, Object::new, json -> new Object(), value -> new JSONObject());
    }

    @Test
    void whatEachPluginKeepsInTheSaves() {
        SavedObject<Object> bag = savedObject("game:bag");
        SavedObject<Object> quests = savedObject("game:quests");
        List<SaveDeclaration> saves = EngineRegistry.Collect(EMPTY_ENGINE, List.of(
                plugin("game", registry -> registry.saves().version(3).object(bag).object(quests)
                        .upgrade(2, save -> {}).upgrade(1, save -> {})),
                plugin("mod", registry -> {}))).saves();
        assertEquals(List.of("mightylib", "game", "mod"),
                saves.stream().map(SaveDeclaration::namespace).collect(Collectors.toList()));
        assertEquals(List.of(bag, quests), saves.get(1).objects());
        assertEquals(List.of(1, 3, 1), saves.stream().map(SaveDeclaration::version).collect(Collectors.toList()));
    }

    private static <E extends Exception> void refusedSaves(Class<E> failure, Consumer<GameSavesSection> declare) {
        assertThrows(failure, () -> EngineRegistry.Collect(EMPTY_ENGINE,
                List.of(plugin("game", registry -> declare.accept(registry.saves())))));
    }

    @Test
    void theMistakesOfThePluginInTheSavesStopTheEngine() {
        refusedSaves(IllegalArgumentException.class, saves -> saves.object(savedObject("other:bag")));
        refusedSaves(IllegalStateException.class,
                saves -> saves.object(savedObject("game:bag")).object(savedObject("game:bag")));
        refusedSaves(IllegalArgumentException.class, saves -> saves.version(0));
        refusedSaves(IllegalStateException.class, saves -> saves.version(1).version(1));

        // The steps: at the start of the engine, never in front of a player
        refusedSaves(IllegalStateException.class, saves -> saves.version(2));
        refusedSaves(IllegalStateException.class, saves -> saves.version(3).upgrade(1, save -> {}));
        refusedSaves(IllegalStateException.class, saves -> saves.version(3).upgrade(2, save -> {}));
        refusedSaves(IllegalStateException.class, saves -> saves.upgrade(1, save -> {}));
        refusedSaves(IllegalStateException.class, saves -> saves.version(2).upgrade(1, save -> {}).upgrade(2, save -> {}));
        refusedSaves(IllegalStateException.class, saves -> saves.version(2).upgrade(1, save -> {}).upgrade(1, save -> {}));
        refusedSaves(IllegalArgumentException.class, saves -> saves.upgrade(0, save -> {}));

        GameSavesSection[] kept = new GameSavesSection[1];
        EngineRegistry.Collect(EMPTY_ENGINE, List.of(plugin("game", registry -> kept[0] = registry.saves())));
        assertThrows(IllegalStateException.class, () -> kept[0].version(2));
        assertThrows(IllegalStateException.class, () -> kept[0].upgrade(1, save -> {}));
        assertThrows(IllegalStateException.class, () -> kept[0].object(savedObject("game:bag")));
    }
}
