package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.TestFiles;
import io.github.mightycode.mightylib.entities.internal.EngineEntityScripting;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.registry.Registrations;
import io.github.mightycode.mightylib.resources.LibraryLoaders;
import io.github.mightycode.mightylib.resources.ResourceLoader;
import io.github.mightycode.mightylib.resources.ResourceReaders;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.script.ScriptData;
import io.github.mightycode.mightylib.resources.script.ScriptDataLoader;
import io.github.mightycode.mightylib.resources.source.FolderSource;
import io.github.mightycode.mightylib.resources.source.ResourceSources;
import io.github.mightycode.mightylib.scripting.HostModule;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.internal.LuaScriptService;
import io.github.mightycode.mightylib.scripting.internal.ScriptTestAccess;
import io.github.mightycode.mightylib.sounds.ISoundBuffers;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/*
 * A world of entities whose scripts are read from a folder of the test files (scripts/** of TestFiles.path(folder)),
 * with what the engine declares for them and what a plugin "test" adds; the log kept. Main thread of the test.
 */
final class ScriptedWorldFixture implements AutoCloseable {
    private static final long TIMEOUT_MILLISECONDS = 10_000;

    final List<LogEntry> logs = new CopyOnWriteArrayList<>();
    private final ILogListener listener = logs::add;
    final Registrations registrations;
    final LuaScriptService service;
    final EntityScripts scripts;
    final Resources resources;
    final EntityWorld world;

    ScriptedWorldFixture(String folder, Consumer<EngineRegistry> test) throws InterruptedException {
        this(TestFiles.path(folder), test);
    }

    // The scripts of a folder written by the test (scripts/**), which it may change and reload (reload)
    ScriptedWorldFixture(Path folder, Consumer<EngineRegistry> test) throws InterruptedException {
        this(folder, test, List.of());
    }

    // With the resources of more loaders read in the folder too (textures, sets of animations), by the readers of the
    // library
    ScriptedWorldFixture(String folder, Consumer<EngineRegistry> test, List<ResourceLoader> moreLoaders)
            throws InterruptedException {
        this(TestFiles.path(folder), test, moreLoaders);
    }

    ScriptedWorldFixture(Path folder, Consumer<EngineRegistry> test, List<ResourceLoader> moreLoaders)
            throws InterruptedException {
        this(folder, test, moreLoaders, null);
    }

    // soundBuffers: where the sounds of the folder are loaded, null for none
    ScriptedWorldFixture(Path folder, Consumer<EngineRegistry> test, List<ResourceLoader> moreLoaders,
                         ISoundBuffers soundBuffers) throws InterruptedException {
        Logger.AddListener(listener);
        MainThreadTestAccess.setCurrentAsMain();
        IPlugin engine = Plugin(Identifier.ENGINE_NAMESPACE,
                registry -> EngineEntityScripting.Register(registry.scripting()));
        registrations = EngineRegistry.Collect(engine, List.of(Plugin("test", test)));
        service = ScriptTestAccess.open(registrations.scriptModules().toArray(new HostModule[0]));
        scripts = new EntityScripts(service, EntityScriptsTest.Glue(), registrations.entityScripting());
        resources = new Resources(new Resources.AllResourcesMethod(), 1, ResourceSources.builder()
                .add(ResourceSources.GAME_OWNER, new FolderSource(folder)).build(),
                loaders(moreLoaders), ResourceReaders.of(moreLoaders.isEmpty() ? List.of() : LibraryLoaders.readers()));
        resources.setSoundBuffers(soundBuffers);
        resources.init();
        resources.load();
        pumpUntil(() -> true);
        world = new EntityWorld();
        world.setScriptSource(new ScriptSource(resources, scripts));
    }

    // The more loaders first: a set of animations reads its texture
    private List<ResourceLoader> loaders(List<ResourceLoader> moreLoaders) {
        List<ResourceLoader> loaders = new ArrayList<>(moreLoaders);
        loaders.add(new ScriptDataLoader(() -> service));
        return loaders;
    }

    // The resources processed until their loading ends and done is true
    void pumpUntil(BooleanSupplier done) throws InterruptedException {
        long end = System.currentTimeMillis() + TIMEOUT_MILLISECONDS;
        while (!resources.finishedCurrentLoading() || !done.getAsBoolean()) {
            if (System.currentTimeMillis() > end)
                fail("Scripts still loading after " + TIMEOUT_MILLISECONDS + " ms");
            resources.process(2);
            MainThreadTestAccess.processAll();
            Thread.sleep(1);
        }
        MainThreadTestAccess.processAll();
    }

    /**
     * Reloads the script of this name (its file changed by the test before), until the reload ends: a new version,
     * or the previous one kept (a file that cannot be read or run).
     */
    void reload(String script) throws InterruptedException {
        ScriptData data = resources.getResource(ScriptData.class, script);
        assertNotNull(data, script);
        resources.reload(data);
        pumpUntil(() -> true);
    }

    private static IPlugin Plugin(String namespace, Consumer<EngineRegistry> register) {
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

    List<String> messages(ELogLevel level) {
        return logs.stream().filter(entry -> entry.level() == level).map(LogEntry::message)
                .collect(Collectors.toList());
    }

    String errors() {
        return messages(ELogLevel.ERROR).toString();
    }

    // An entity of this box with the components given then the script, added to the world
    Entity scripted(String script, float x, float y, float width, float height, MapProperties properties,
                    EntityComponent... components) {
        Entity entity = new Entity(script).setBox(x, y, width, height);
        for (EntityComponent component : components)
            entity.add(component);
        entity.add(new ScriptComponent(script, properties));
        world.add(entity);
        return entity;
    }

    // A function of the script of the entity that is not a callback, called with self first
    IScriptCall call(Entity entity, String function) {
        IScriptCall call = EntityScriptsTest.CallOf(entity.component(ScriptComponent.class), function);
        assertNotNull(call, function);
        return call;
    }

    // The script of the entity is disabled with a failure that starts so, which the log has
    void assertDisabled(Entity entity, String failure) {
        ScriptComponent script = entity.component(ScriptComponent.class);
        assertTrue(script.isDisabled(), "disabled");
        assertTrue(script.failure().startsWith(failure), script.failure());
        assertTrue(messages(ELogLevel.ERROR).stream().anyMatch(line -> line.contains(failure)), errors());
    }

    @Override
    public void close() {
        world.clear();
        resources.unload();
        service.terminate();
        Logger.RemoveListener(listener);
    }
}
