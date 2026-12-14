package io.github.mightycode.mightylib.physics;

import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.registry.Registrations;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

// The named categories of collision: reserved ones, freeze in bits of the plugins' order, names, collisions, limit
class CollisionCategoriesTest {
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

    @Test
    void theReservedCategoriesComeFirst() {
        CollisionCategories categories = CollisionCategories.DEFAULT;
        assertEquals(List.of("solid", "actor"), categories.names());
        assertEquals(CollisionCategories.SOLID_BIT, categories.bit("solid"));
        assertEquals(CollisionCategories.ACTOR_BIT, categories.bit("actor"));
        assertEquals("actor", categories.name(CollisionCategories.ACTOR_BIT));
    }

    @Test
    void thePluginsCategoriesFrozenInTheirOrder() {
        Registrations registrations = EngineRegistry.Collect(ENGINE, List.of(
                plugin("game", registry -> registry.physics().category("player").category("enemy")),
                plugin("mod", registry -> registry.physics().category("ghost"))));
        CollisionCategories categories = registrations.collisionCategories();
        assertEquals(List.of("solid", "actor", "player", "enemy", "ghost"), categories.names());
        assertEquals(1 << 3, categories.bit("enemy"));
        assertEquals(1 | 1 << 4, categories.mask("solid", "ghost"));
        assertEquals(List.of("solid", "ghost"), categories.names(1 | 1 << 4 | 1 << 30));
        assertTrue(categories.has("ghost"));
        assertFalse(categories.has("wall"));
        IllegalArgumentException unknown = assertThrows(IllegalArgumentException.class,
                () -> categories.bit("wall"));
        assertTrue(unknown.getMessage().contains("wall") && unknown.getMessage().contains("enemy"),
                unknown.getMessage());
        assertThrows(IllegalArgumentException.class, () -> categories.name(1 << 5));
        assertThrows(IllegalArgumentException.class, () -> categories.name(3));
        assertEquals(List.of("solid", "actor"),
                EngineRegistry.Collect(ENGINE, List.of()).collisionCategories().names());
    }

    @Test
    void twoPluginsDeclaringACategoryBothNamed() {
        IllegalStateException collision = assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(
                ENGINE, List.of(plugin("game", registry -> registry.physics().category("enemy")),
                        plugin("mod", registry -> registry.physics().category("enemy")))));
        assertTrue(collision.getMessage().contains("enemy") && collision.getMessage().contains("game")
                && collision.getMessage().contains("mod"), collision.getMessage());
    }

    @Test
    void refusedAndReservedNames() {
        for (String name : new String[] {"solid", "actor", "Enemy", "1st", "", "a-b"}) {
            assertThrows(IllegalArgumentException.class, () -> EngineRegistry.Collect(ENGINE,
                    List.of(plugin("game", registry -> registry.physics().category(name)))), name);
        }
        assertThrows(IllegalArgumentException.class, () -> CollisionCategories.builder().add("solid"));
        assertThrows(IllegalStateException.class, () -> CollisionCategories.builder().add("a").add("a"));
    }

    @Test
    void thirtyTwoAtMost() {
        CollisionCategories.Builder builder = CollisionCategories.builder();
        for (int i = 0; i < CollisionCategories.MAX - 2; ++i)
            builder.add("c" + i);
        assertEquals(CollisionCategories.MAX, builder.build().names().size());
        assertEquals(1 << 31, builder.build().bit("c29"));
        assertThrows(IllegalStateException.class, () -> builder.add("one"));
        assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(ENGINE, List.of(plugin("game",
                registry -> {
                    for (int i = 0; i < CollisionCategories.MAX - 1; ++i)
                        registry.physics().category("c" + i);
                }))));
    }

    @Test
    void aCategoryRefusedForNumberIsNotKept() {
        Registrations registrations = EngineRegistry.Collect(ENGINE, List.of(plugin("game", registry -> {
            for (int i = 0; i < CollisionCategories.MAX; ++i) {
                try {
                    registry.physics().category("c" + i);
                } catch (IllegalStateException e) {
                    // The plugin goes on without it
                }
            }
        })));
        assertEquals(CollisionCategories.MAX, registrations.collisionCategories().names().size());
    }

    @Test
    void frozenAfterTheLastPlugin() {
        EngineRegistry[] kept = new EngineRegistry[1];
        EngineRegistry.Collect(ENGINE, List.of(plugin("game", registry -> kept[0] = registry)));
        assertThrows(IllegalStateException.class, () -> kept[0].physics());
    }
}
