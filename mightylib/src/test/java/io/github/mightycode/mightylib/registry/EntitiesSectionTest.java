package io.github.mightycode.mightylib.registry;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.IEntityFactory;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

// The entity factories of the plugins by class name: collisions, replace, order, freeze
class EntitiesSectionTest {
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
    private static final IEntityFactory LEVER = (object, context) -> new Entity("lever");
    private static final IEntityFactory DOOR = (object, context) -> new Entity("door");

    @Test
    void factoriesOfEveryPluginInTheirOrder() {
        Registrations registrations = EngineRegistry.Collect(ENGINE, List.of(
                plugin("game", registry -> registry.entities().register("Lever", LEVER)),
                plugin("mod", registry -> registry.entities().register("Door", DOOR))));
        assertSame(LEVER, registrations.entityFactories().get("Lever"));
        assertSame(DOOR, registrations.entityFactories().get("Door"));
        assertNull(registrations.entityFactories().get("lever"), "case sensitive");
        assertEquals(List.of("Lever", "Door"), List.copyOf(registrations.entityFactories().classNames()));
    }

    @Test
    void twoFactoriesForAClassNameBothPlugins() {
        IllegalStateException collision = assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(
                ENGINE, List.of(plugin("game", registry -> registry.entities().register("Lever", LEVER)),
                        plugin("mod", registry -> registry.entities().register("Lever", DOOR)))));
        assertTrue(collision.getMessage().contains("Lever") && collision.getMessage().contains("game")
                && collision.getMessage().contains("mod"), collision.getMessage());
        assertThrows(IllegalArgumentException.class, () -> EngineRegistry.Collect(ENGINE,
                List.of(plugin("game", registry -> registry.entities().register("", LEVER)))));
    }

    @Test
    void aModReplacesTheFactoryOfAClass() {
        Registrations registrations = EngineRegistry.Collect(ENGINE, List.of(
                plugin("game", registry -> registry.entities().register("Lever", LEVER)),
                plugin("mod", registry -> registry.entities().replace("Lever", DOOR))));
        assertSame(DOOR, registrations.entityFactories().get("Lever"));
        assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(ENGINE,
                List.of(plugin("mod", registry -> registry.entities().replace("Absent", DOOR)))));
    }

    @Test
    void frozenAfterTheSetup() {
        EngineRegistry[] kept = new EngineRegistry[1];
        EngineRegistry.Collect(ENGINE, List.of(plugin("game", registry -> kept[0] = registry)));
        assertThrows(IllegalStateException.class, () -> kept[0].entities());
    }
}
