package io.github.mightycode.mightylib.registry;

import io.github.mightycode.mightylib.resources.map.MapResourceProperties;
import io.github.mightycode.mightylib.resources.script.ScriptData;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

// The properties of the map objects that name a resource: collisions, replace, order, freeze
class MapResourcesSectionTest {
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

    private static final IPlugin ENGINE = plugin(Identifier.ENGINE_NAMESPACE,
            registry -> registry.mapResources().resource("LuaScript", ScriptData.class));

    @Test
    void propertiesOfEveryPluginInTheirOrder() {
        Registrations registrations = EngineRegistry.Collect(ENGINE, List.of(
                plugin("game", registry -> registry.mapResources().resource("Picture", TextureData.class))));
        MapResourceProperties properties = registrations.mapResources();
        assertSame(ScriptData.class, properties.type("LuaScript"));
        assertSame(TextureData.class, properties.type("Picture"));
        assertNull(properties.type("luascript"), "case sensitive");
        assertEquals(List.of("LuaScript", "Picture"), List.copyOf(properties.properties()));
    }

    @Test
    void twoPluginsForAPropertyBothNamed() {
        IllegalStateException collision = assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(
                ENGINE, List.of(plugin("game", registry -> registry.mapResources().resource("Picture",
                                TextureData.class)),
                        plugin("mod", registry -> registry.mapResources().resource("Picture", ScriptData.class)))));
        assertTrue(collision.getMessage().contains("Picture") && collision.getMessage().contains("game")
                && collision.getMessage().contains("mod"), collision.getMessage());
        assertThrows(IllegalArgumentException.class, () -> EngineRegistry.Collect(ENGINE,
                List.of(plugin("game", registry -> registry.mapResources().resource("", ScriptData.class)))));
    }

    @Test
    void aModReplacesTheTypeOfAProperty() {
        Registrations registrations = EngineRegistry.Collect(ENGINE, List.of(
                plugin("mod", registry -> registry.mapResources().replace("LuaScript", TextureData.class))));
        assertSame(TextureData.class, registrations.mapResources().type("LuaScript"));
        assertThrows(IllegalStateException.class, () -> EngineRegistry.Collect(ENGINE,
                List.of(plugin("mod", registry -> registry.mapResources().replace("Absent", ScriptData.class)))));
    }

    @Test
    void frozenAfterTheSetup() {
        EngineRegistry[] kept = new EngineRegistry[1];
        Registrations registrations = EngineRegistry.Collect(ENGINE,
                List.of(plugin("game", registry -> kept[0] = registry)));
        assertThrows(IllegalStateException.class, () -> kept[0].mapResources());
        assertThrows(UnsupportedOperationException.class,
                () -> registrations.mapResources().properties().clear());
    }
}
