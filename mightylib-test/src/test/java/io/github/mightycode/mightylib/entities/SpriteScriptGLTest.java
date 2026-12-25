package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.shader.ShaderUniforms;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.IScriptRef;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Paths;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

// The sub-object sprite of a script (a renderer needs GL): visible, mirrored, its color changed in place, its offset
@MightySceneTest(config = SpriteScriptGLTest.Config.class)
class SpriteScriptGLTest {
    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return new EngineConfig().setResourcesFolder(Paths.get("target", "no-game-folder").toString());
        }
    }

    private static final String SCRIPT = String.join("\n",
            "return {",
            "  run = function(e)",
            "    e.sprite:setVisible(false)",
            "    e.sprite:setFlipX(true)",
            "    e.sprite:setColor(0.5, 0.25, 0)",
            "    e.sprite:setOffset(2, 3)",
            "    return e.sprite:isVisible(), e.sprite:flipX()",
            "  end,",
            "  back = function(e) e.sprite:setFlipX(false) e.sprite:setColor(1, 1, 1, 0.5) end,",
            "}");

    // A program of texture has no color: the color of the sprite is the tint of its texture
    @Test
    void theColorOfATexturedSpriteIsItsTint(SceneRunner runner) {
        runner.frames(1);
        try (Views.Scope ignored = Views.enter(runner.scene())) {
            RectangleRenderer renderer = new RectangleRenderer(EngineResources.TEXTURE_2D);
            assertTrue(renderer.material().isShaderLoaded());
            Entity lamp = new Entity("lamp");
            SpriteComponent sprite = lamp.add(new SpriteComponent(renderer));
            EntityWorld world = new EntityWorld();
            world.add(lamp);
            try {
                sprite.setColor(0.5f, 0.25f, 0, 1);
                assertEquals(new Color4f(0.5f, 0.25f, 0, 1), renderer.getTint());
                assertNull(renderer.getShaderValue(ShaderUniforms.COLOR), "a value its program does not have");
                sprite.setColor(1, 1, 1, 0.5f);
                assertEquals(new Color4f(1, 1, 1, 0.5f), renderer.getTint());
            } finally {
                world.clear();
            }
        }
    }

    @Test
    void theSpriteOfAScript(SceneRunner runner) {
        runner.frames(1);
        try (Views.Scope ignored = Views.enter(runner.scene())) {
            Engine engine = Views.engine();
            EntityScripts scripts = EntityScripts.of(engine);
            assertNotNull(scripts, EntityScripts.unavailable(engine));
            RectangleRenderer renderer = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
            renderer.setColorMode(new Color4f(1, 1, 1, 1));
            renderer.setSizePix(8, 8);
            Entity lamp = new Entity("lamp");
            SpriteComponent sprite = lamp.add(new SpriteComponent(renderer));
            EntityWorld world = new EntityWorld();
            world.add(lamp);
            IScriptRef helpers = engine.scripting().load("scripts/sprite.lua", SCRIPT.getBytes(StandardCharsets.UTF_8));
            IScriptRef table = scripts.table(lamp);
            Object color = renderer.getShaderValue(ShaderUniforms.COLOR).getObject();
            try {
                IScriptCall run = helpers.function("run").call().arg(table);
                assertTrue(run.invoke(2), engine.scripting().getClass().getSimpleName());
                assertFalse(run.bool(0));
                assertTrue(run.bool(1));
                assertFalse(sprite.isVisible());
                assertTrue(sprite.isFlippedX());
                assertEquals(2, sprite.offsetX());
                assertEquals(3, sprite.offsetY());
                assertSame(color, renderer.getShaderValue(ShaderUniforms.COLOR).getObject(), "changed in place");
                assertEquals(0.25f, ((Color4f) color).getG());
                assertEquals(1f, ((Color4f) color).getA(), "alpha 1 when left out");

                assertTrue(helpers.function("back").call().arg(table).invoke());
                assertFalse(sprite.isFlippedX());
                assertEquals(0.5f, ((Color4f) color).getA());
            } finally {
                table.release();
                helpers.release();
                world.clear();
            }
        }
    }
}
