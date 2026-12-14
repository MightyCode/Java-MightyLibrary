package io.github.mightycode.mightylib.scenes.camera.cameraComponents;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.IView;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.main.internal.EngineScriptModules;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.Camera3D;
import io.github.mightycode.mightylib.scripting.HostModule;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.IScriptRef;
import io.github.mightycode.mightylib.scripting.internal.LuaScriptService;
import io.github.mightycode.mightylib.scripting.internal.ScriptTestAccess;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.joml.Vector2f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

// The module camera of the engine: the center of the view, a shake given to the follow of the camera, refused on a
// view that is no scene and has no follow
class ScriptCameraModuleTest {
    private final List<LogEntry> logs = new CopyOnWriteArrayList<>();
    private final ILogListener listener = logs::add;
    private Camera2D camera;
    private LuaScriptService service;
    private IScriptRef helpers;

    @BeforeEach
    void setUp() throws ReflectiveOperationException {
        Logger.AddListener(listener);
        camera = new Camera2D(TestCameraInputs.windowInfo(480, 270), new Vector2f());
        camera.setPixelsPerUnit(16f);
        camera.setViewCenter(12f, 7f);
        IView view = new IView() {
            @Override
            public Engine engine() {
                return null;
            }

            @Override
            public WindowContext context() {
                return null;
            }

            @Override
            public Camera2D camera2D() {
                return camera;
            }

            @Override
            public Camera3D camera3D() {
                return null;
            }
        };
        IPlugin engine = new IPlugin() {
            @Override
            public String namespace() {
                return Identifier.ENGINE_NAMESPACE;
            }

            @Override
            public void register(EngineRegistry registry) {
                EngineScriptModules.Register(registry.scripting(), () -> null, null, () -> view);
            }
        };
        service = ScriptTestAccess.open(EngineRegistry.Collect(engine, List.of()).scriptModules()
                .toArray(new HostModule[0]));
        helpers = service.load("scripts/camera.lua", String.join("\n",
                "return {",
                "  position = function() local x, y = camera.position() return x, y end,",
                "  shake = function() camera.shake(0.3, 2) end,",
                "}").getBytes(StandardCharsets.UTF_8));
    }

    @AfterEach
    void tearDown() {
        service.terminate();
        Logger.RemoveListener(listener);
    }

    @Test
    void thePositionIsTheCenterOfTheView() {
        IScriptCall position = helpers.function("position").call();
        assertTrue(position.invoke(2), logs.toString());
        assertEquals(12, position.number(0));
        assertEquals(7, position.number(1));
    }

    @Test
    void aShakeGoesToTheFollowOfTheCamera() {
        assertFalse(helpers.function("shake").invoke(), "neither a scene nor a follow");
        assertTrue(logs.get(logs.size() - 1).message().contains("scripts/camera.lua:3: camera.shake: the view is not "
                + "a scene"), logs.toString());

        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera);
        try {
            assertTrue(helpers.function("shake").invoke(), logs.toString());
            assertTrue(follow.shake().isShaking());
        } finally {
            follow.unload();
        }
    }
}
