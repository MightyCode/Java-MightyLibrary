package io.github.mightycode.mightylib.registry;

import io.github.mightycode.mightylib.achievements.Achievement;
import io.github.mightycode.mightylib.achievements.AchievementDeclaration;
import io.github.mightycode.mightylib.achievements.GameFact;
import io.github.mightycode.mightylib.achievements.PlayerCounter;
import io.github.mightycode.mightylib.entities.EntityCallback;
import io.github.mightycode.mightylib.entities.EntityFactories;
import io.github.mightycode.mightylib.entities.EntityMethod;
import io.github.mightycode.mightylib.entities.EntityScriptApi;
import io.github.mightycode.mightylib.entities.IEntityFactory;
import io.github.mightycode.mightylib.entities.ScriptDeclarable;
import io.github.mightycode.mightylib.entities.ScriptedComponent;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.BatchFormat;
import io.github.mightycode.mightylib.inputs.IInputManagerFactory;
import io.github.mightycode.mightylib.inputs.InputRegistry;
import io.github.mightycode.mightylib.inputs.InputScheme;
import io.github.mightycode.mightylib.inputs.internal.ControlRules;
import io.github.mightycode.mightylib.inputs.internal.InputsAccess;
import io.github.mightycode.mightylib.options.OptionDeclaration;
import io.github.mightycode.mightylib.options.OptionType;
import io.github.mightycode.mightylib.physics.CollisionCategories;
import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.IResourceReader;
import io.github.mightycode.mightylib.resources.ResourceLoader;
import io.github.mightycode.mightylib.resources.ResourceReaders;
import io.github.mightycode.mightylib.resources.map.MapResourceProperties;
import io.github.mightycode.mightylib.resources.source.IResourceSource;
import io.github.mightycode.mightylib.resources.source.ResourceSources;
import io.github.mightycode.mightylib.saves.SaveDeclaration;
import io.github.mightycode.mightylib.scenes.ISceneManagerFactory;
import io.github.mightycode.mightylib.scenes.SceneRegistry;
import io.github.mightycode.mightylib.scenes.screen.IOptionBlockFactory;
import io.github.mightycode.mightylib.scenes.screen.IOptionWidgetFactory;
import io.github.mightycode.mightylib.scenes.screen.ScreenRegistry;
import io.github.mightycode.mightylib.scripting.HostModule;
import io.github.mightycode.mightylib.services.ServiceDeclaration;
import io.github.mightycode.mightylib.services.ServiceKey;
import io.github.mightycode.mightylib.services.ServiceOrder;
import io.github.mightycode.mightylib.services.ServiceWrapping;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Everything the plugins registered (EngineRegistry.Collect), frozen once the last plugin is done: the engine reads it
 * to create its systems. Pure data: no GL, no engine.
 */
public final class Registrations {
    private final List<String> plugins = new ArrayList<>();
    final Entries<Class<? extends DataType>, ResourceLoader> loaders =
            new Entries<>("Loader of", Class::getSimpleName);
    final Entries<ReaderKey, IResourceReader<?>> readers = new Entries<>("Reader of", ReaderKey::toString);
    final Entries<Identifier, BaseCommand> commands = new Entries<>("Command", Identifier::toString);
    final Entries<Identifier, InputsSection.Input> inputs = new Entries<>("Input", Identifier::toString);
    final Entries<InputScheme, InputsSection.Scheme> inputSchemes = new Entries<>("Input scheme", InputScheme::toString);
    // The label of the gamepad of each player who has a group of their own
    final Map<Integer, String> gamepadLabels = new LinkedHashMap<>();
    // The sets, the inputs the player may change and how: apart from the bindings, which a plugin replaces
    final ControlRules controlRules = new ControlRules();
    final Entries<Identifier, ScenesSection.SceneEntry> scenes = new Entries<>("Scene", Identifier::toString);
    final Entries<Identifier, ScreensSection.ScreenEntry> screens = new Entries<>("Screen", Identifier::toString);
    final Entries<Identifier, OptionDeclaration<?>> options = new Entries<>("Option", Identifier::toString);
    // The options as the screens show them, page by page: moved by the plugins, the last registered at the end
    final List<Identifier> optionOrder = new ArrayList<>();
    // The pages the plugins put first
    final List<String> optionPages = new ArrayList<>();
    final Entries<Class<?>, IOptionWidgetFactory<?>> optionWidgets =
            new Entries<>("Widget of the options of the type", Class::getSimpleName);
    final Entries<Class<?>, IOptionBlockFactory<?>> optionBlocks =
            new Entries<>("Block of the options of the type", Class::getSimpleName);
    final Entries<Identifier, AchievementDeclaration> achievements = new Entries<>("Achievement", Identifier::toString);
    final Entries<Identifier, PlayerCounter> counters = new Entries<>("Counter", Identifier::toString);
    // Those an achievement or a counter waits for, as the first plugin that names them
    final Map<Identifier, GameFact<?>> facts = new HashMap<>();
    // By plugin, in their order
    private final Map<String, List<Consumer<? super Achievement>>> unlockListeners = new LinkedHashMap<>();
    final Entries<ServiceKey<?>, ServiceDeclaration<?>> services = new Entries<>("Service", ServiceKey::toString);
    // Around the service of their key, in the order of the calls (the plugins one after the other)
    final List<ServiceWrapping<?>> serviceWrappings = new ArrayList<>();
    final Entries<String, BatchFormat> batchFormats = new Entries<>("Batch format of the shader", name -> name);
    final Replaceable<ISceneManagerFactory> sceneManagerFactory = new Replaceable<>("Scene manager factory");
    final Replaceable<IInputManagerFactory> inputManagerFactory = new Replaceable<>("Input manager factory");
    final LifecycleHooks lifecycle = new LifecycleHooks();
    final Entries<String, IEntityFactory> entityFactories = new Entries<>("Entity factory of the class", name -> name);
    final Entries<String, Class<? extends DataType>> mapResources =
            new Entries<>("Resource of the map property", name -> name);
    final Entries<String, ScriptModuleEntry> scriptModules = new Entries<>("Script module", name -> name);
    final Entries<String, EntityMethod> entityMethods = new Entries<>("Entity method", name -> name);
    final Entries<String, EntityCallback> entityCallbacks = new Entries<>("Entity callback", name -> name);
    final Entries<String, ScriptComponentEntry> scriptComponents = new Entries<>("Script component", name -> name);
    final Entries<String, ScriptDeclarable> scriptDeclarables = new Entries<>("Script declarable", name -> name);
    final Entries<String, String> collisionCategoryNames = new Entries<>("Collision category", name -> name);
    // One by plugin, in their order
    final List<GameSavesSection> saveSections = new ArrayList<>();
    // The sources of resources of each plugin, in the order of the plugins then of the calls
    private final Map<String, List<IResourceSource>> sources = new LinkedHashMap<>();

    private boolean frozen;
    // Built at the freeze
    private InputRegistry inputRegistry;
    private SceneRegistry sceneRegistry;
    private ScreenRegistry screenRegistry;
    private EntityFactories entityFactorySet = EntityFactories.NONE;
    private MapResourceProperties mapResourceSet = MapResourceProperties.NONE;
    private List<HostModule> hostModules = Collections.emptyList();
    private EntityScriptApi entityScriptApi = EntityScriptApi.NONE;
    private List<ServiceDeclaration<?>> serviceOrder = Collections.emptyList();
    private CollisionCategories collisionCategorySet = CollisionCategories.DEFAULT;
    private List<SaveDeclaration> saveDeclarations = Collections.emptyList();

    Registrations() {}

    void addPlugin(String namespace) {
        plugins.add(namespace);
    }

    void addSource(String plugin, IResourceSource source) {
        sources.computeIfAbsent(plugin, key -> new ArrayList<>()).add(source);
    }

    void addUnlockListener(String plugin, Consumer<? super Achievement> listener) {
        unlockListeners.computeIfAbsent(plugin, key -> new ArrayList<>()).add(listener);
    }

    // A registration failed: the engine won't build the stack, nothing else closes them
    void closeSources() {
        for (List<IResourceSource> ofPlugin : sources.values()) {
            for (IResourceSource source : ofPlugin)
                source.close();
        }
    }

    void freeze() {
        checkCounters();

        inputRegistry = new InputRegistry();
        for (InputsSection.Input input : inputs.values()) {
            if (input.action != null)
                inputRegistry.declareAction(input.action, input.actionBinding);
            else
                inputRegistry.declareAxis(input.axis, input.axisBinding);
        }
        gamepadLabels.forEach(inputRegistry::declareGamepad);
        inputSchemes.toMap().forEach((scheme, declared) -> {
            if (declared.label == null)
                inputRegistry.declareScheme(scheme, declared.player);
            else
                inputRegistry.declareScheme(scheme, declared.player, declared.label);
        });
        InputsAccess.registry().setRules(inputRegistry, controlRules);
        inputRegistry.freeze();

        sceneRegistry = new SceneRegistry();
        for (ScenesSection.SceneEntry scene : scenes.values())
            sceneRegistry.declare(scene.identifier, scene.type, scene.factory, scene.description, scene.arguments);
        sceneRegistry.freeze();

        screenRegistry = new ScreenRegistry();
        for (ScreensSection.ScreenEntry screen : screens.values())
            screenRegistry.declare(screen.identifier, screen.type, screen.factory, screen.description);
        screenRegistry.freeze();

        serviceOrder = ServiceOrder.Sort(services.values());

        EntityFactories.Builder factories = EntityFactories.builder();
        for (Map.Entry<String, IEntityFactory> entry : entityFactories.toMap().entrySet())
            factories.add(entry.getKey(), entry.getValue());
        entityFactorySet = factories.build();

        MapResourceProperties.Builder resourceProperties = MapResourceProperties.builder();
        for (Map.Entry<String, Class<? extends DataType>> entry : mapResources.toMap().entrySet())
            resourceProperties.add(entry.getKey(), entry.getValue());
        mapResourceSet = resourceProperties.build();

        List<HostModule> modules = new ArrayList<>();
        for (ScriptModuleEntry module : scriptModules.values())
            modules.add(new HostModule(module.name, module.plugin, module.functions.values(), module.glue));
        hostModules = Collections.unmodifiableList(modules);
        List<ScriptedComponent> components = new ArrayList<>();
        for (ScriptComponentEntry component : scriptComponents.values())
            components.add(new ScriptedComponent(component.type, component.name, component.functions.values(),
                    component.plugin));
        entityScriptApi = new EntityScriptApi(entityMethods.values(), entityCallbacks.values(), components,
                scriptDeclarables.values());

        CollisionCategories.Builder categories = CollisionCategories.builder();
        for (String category : collisionCategoryNames.values())
            categories.add(category);
        collisionCategorySet = categories.build();

        saveDeclarations = saveSections.stream().map(GameSavesSection::declaration)
                .collect(Collectors.toUnmodifiableList());

        frozen = true;
    }

    // An achievement may wait for a counter of another plugin, which declares it
    private void checkCounters() {
        for (AchievementDeclaration declaration : achievements.values())
            declaration.achievement().counter().ifPresent(counter -> {
                if (counters.get(counter.identifier()) == null)
                    throw new IllegalStateException("The achievement " + declaration.achievement() + " of "
                            + declaration.plugin() + " waits for the counter " + counter + ", which the plugin "
                            + counter.identifier().namespace() + " does not declare (registry.achievements().counter)");
            });
    }

    void checkOpen() {
        if (frozen)
            throw new IllegalStateException("The registry is frozen: register from IPlugin.register only");
    }

    public boolean isFrozen() {
        return frozen;
    }

    // Namespaces of the plugins, in registration order: the engine first
    public List<String> plugins() {
        return Collections.unmodifiableList(plugins);
    }

    // The sources of resources the plugin declared, in the order of its calls
    public List<IResourceSource> sources(String plugin) {
        return Collections.unmodifiableList(sources.getOrDefault(plugin, List.of()));
    }

    // The stack without the layer of the player
    public ResourceSources resourceSources(IResourceSource gameFolder) {
        return resourceSources(gameFolder, null);
    }

    /**
     * The stack of the sources of resources, from the lowest to the highest: those of the engine, the folder of the
     * game, those of the plugins in their order, then the layer of the player (null: none) above everything. When it
     * can't be built (a source declared twice), every source is closed before the exception goes up: nothing else
     * would close them.
     */
    public ResourceSources resourceSources(IResourceSource gameFolder, IResourceSource player) {
        ResourceSources.Builder builder = ResourceSources.builder();
        for (String plugin : plugins) {
            for (IResourceSource source : sources(plugin))
                builder.add(plugin, source);

            if (Identifier.ENGINE_NAMESPACE.equals(plugin))
                builder.add(ResourceSources.GAME_OWNER, gameFolder);
        }
        if (player != null)
            builder.add(ResourceSources.PLAYER_OWNER, player);

        try {
            return builder.build();
        } catch (RuntimeException e) {
            closeSources();
            gameFolder.close();
            if (player != null)
                player.close();
            throw e;
        }
    }

    // The batch format of each batch program, by shader name (a new map)
    public Map<String, BatchFormat> batchFormats() {
        return Collections.unmodifiableMap(batchFormats.toMap());
    }

    // A type of data and an extension of its files, in lower case
    static final class ReaderKey {
        private final Class<? extends DataType> type;
        private final String extension;

        ReaderKey(Class<? extends DataType> type, String extension) {
            this.type = Objects.requireNonNull(type, "type");
            this.extension = Objects.requireNonNull(extension, "extension").toLowerCase(Locale.ROOT);
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof ReaderKey))
                return false;

            ReaderKey key = (ReaderKey) other;
            return type == key.type && extension.equals(key.extension);
        }

        @Override
        public int hashCode() {
            return 31 * type.hashCode() + extension.hashCode();
        }

        @Override
        public String toString() {
            return type.getSimpleName() + " files " + extension;
        }
    }

    // The readers of every plugin by type and extension (a replaced extension keeps its place)
    public ResourceReaders readers() {
        ResourceReaders.Builder builder = ResourceReaders.builder();
        for (Map.Entry<ReaderKey, IResourceReader<?>> entry : readers.toMap().entrySet())
            builder.add(entry.getValue(), entry.getKey().extension);

        return builder.build();
    }

    // The loaders of every plugin, in registration order
    public List<ResourceLoader> loaders() {
        return Collections.unmodifiableList(loaders.values());
    }

    // The actions and axes of every plugin with their default bindings, frozen; null before the freeze
    public InputRegistry inputs() {
        return inputRegistry;
    }

    /** The entity factories of every plugin by class name, frozen; none before the freeze. */
    public EntityFactories entityFactories() {
        return entityFactorySet;
    }

    /** The properties of the map objects that name a resource, of every plugin, frozen; none before the freeze. */
    public MapResourceProperties mapResources() {
        return mapResourceSet;
    }

    /** The functions of Java of every plugin for the scripts, by module, frozen; none before the freeze. */
    public List<HostModule> scriptModules() {
        return hostModules;
    }

    /**
     * What the scripts of the entities see beyond the modules, of every plugin (methods by class, callbacks), frozen;
     * nothing before the freeze.
     */
    public EntityScriptApi entityScripting() {
        return entityScriptApi;
    }

    /**
     * The categories of collision of every plugin, reserved ones first, frozen in bits; the reserved ones only
     * before the freeze.
     */
    public CollisionCategories collisionCategories() {
        return collisionCategorySet;
    }

    /** What each plugin declares of the saves, in their order, frozen; empty before the freeze. */
    public List<SaveDeclaration> saves() {
        return saveDeclarations;
    }

    // The scenes of every plugin by name, frozen; null before the freeze
    public SceneRegistry scenes() {
        return sceneRegistry;
    }

    // The screens of every plugin by name, frozen; null before the freeze
    public ScreenRegistry screens() {
        return screenRegistry;
    }

    /** The options of every plugin, in registration order. */
    public List<OptionDeclaration<?>> options() {
        return Collections.unmodifiableList(options.values());
    }

    /** The achievements of every plugin, in registration order. */
    public List<AchievementDeclaration> achievements() {
        return Collections.unmodifiableList(achievements.values());
    }

    /** The counters of the player of every plugin, in registration order. */
    public List<PlayerCounter> counters() {
        return Collections.unmodifiableList(counters.values());
    }

    /** Those told of each achievement unlocked, by the namespace of their plugin, in the order of the plugins. */
    public Map<String, List<Consumer<? super Achievement>>> unlockListeners() {
        return Collections.unmodifiableMap(unlockListeners);
    }

    /** The same options in the order the screens show them in their page ({@link OptionsSection#moveAfter}). */
    public List<Identifier> optionOrder() {
        return Collections.unmodifiableList(optionOrder);
    }

    /** The pages of options shown first, in this order ({@link OptionsSection#pages}); empty for none. */
    public List<String> optionPages() {
        return Collections.unmodifiableList(optionPages);
    }

    /**
     * What makes the widget of the options of this type in a screen of options: the one of its class, else of the
     * nearest class it extends; null for none.
     */
    public <T> IOptionWidgetFactory<T> optionWidget(OptionType<T> type) {
        for (Class<?> each = type.getClass(); each != null; each = each.getSuperclass()) {
            @SuppressWarnings("unchecked") // Registered with the class of a type of these values (OptionsSection)
            IOptionWidgetFactory<T> factory = (IOptionWidgetFactory<T>) optionWidgets.get(each);
            if (factory != null)
                return factory;
        }
        return null;
    }

    /**
     * What makes the block of the options of a type in a screen of options, by the class it was registered with: the
     * one of the type, else the nearest class it extends that has one ({@link #optionBlockClass}); null for none.
     */
    public IOptionBlockFactory<?> optionBlock(Class<?> type) { return optionBlocks.get(type); }

    /** The class whose block shows the options of this type, null for none: they are shown one by one. */
    public Class<?> optionBlockClass(OptionType<?> type) {
        for (Class<?> each = type.getClass(); each != null; each = each.getSuperclass()) {
            if (optionBlocks.get(each) != null)
                return each;
        }
        return null;
    }

    // The wrappers of the services, in the order of the plugins: the last one of a service is the outermost
    public List<ServiceWrapping<?>> serviceWrappings() {
        return Collections.unmodifiableList(serviceWrappings);
    }

    // The services of every plugin in their order of creation (dependencies first), frozen; empty before the freeze
    public List<ServiceDeclaration<?>> services() {
        return serviceOrder;
    }

    // The factory of the scene managers (the engine's unless a plugin replaced it), null if none set it
    public ISceneManagerFactory sceneManagerFactory() {
        return sceneManagerFactory.get();
    }

    // The plugin whose scene manager factory is used, null if none
    public String sceneManagerFactoryPlugin() {
        return sceneManagerFactory.plugin();
    }

    // The factory of the input managers (the engine's unless a plugin replaced it), null if none set it
    public IInputManagerFactory inputManagerFactory() {
        return inputManagerFactory.get();
    }

    // The plugin whose input manager factory is used, null if none
    public String inputManagerFactoryPlugin() {
        return inputManagerFactory.plugin();
    }

    // The hooks of every plugin on the life of the engine, in the order of the plugins
    public LifecycleHooks lifecycle() {
        return lifecycle;
    }

    // The commands the plugin registered or replaced: it owns them
    public List<BaseCommand> commands(String plugin) {
        return Collections.unmodifiableList(commands.valuesOf(plugin));
    }
}
