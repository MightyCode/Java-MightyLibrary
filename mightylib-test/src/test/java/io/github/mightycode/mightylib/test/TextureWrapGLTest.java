package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.surface.ETextureWrap;
import io.github.mightycode.mightylib.graphics.surface.TextureParameters;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.texture.Texture;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import org.junit.jupiter.api.Test;

import static io.github.mightycode.mightylib.test.BatchPictures.inScene;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.lwjgl.opengl.GL12.*;

// The wrapping of a texture chosen apart from its quality ("wrap" of textures.json), as the card has it
@MightySceneTest(config = TextureUnloadGLTest.Config.class, sources = "src/test/resources/texture-unload")
class TextureWrapGLTest {
    @Test
    void theWrapWinsOverTheQualityAndStaysAfterAReload(SceneRunner runner) {
        inScene(runner, scene -> {
            Resources resources;
            Texture texture;
            TextureData data;
            try (Views.Scope ignored = Views.enter(scene)) {
                resources = Views.engine().resources();
                data = resources.getResource(TextureData.class, "unloadedPainting");
                data.setDefaultAspectTexture(TextureParameters.LINEAR_PARAMETERS);
                data.setWrap(ETextureWrap.REPEAT);
                texture = Views.engine().glResources().addElementOrReturnIfPresent(Texture.class, new Texture(data),
                        data.glElementName());
                resources.loadBatch("unloadpainting");
            }
            runner.engine().loadUntilDone();
            assertParameters(texture, GL_REPEAT);

            int version = data.getVersion();
            try (Views.Scope ignored = Views.enter(scene)) {
                resources.reload(data);
            }
            runner.engine().loadUntilDone();
            assertNotEquals(version, data.getVersion(), "reloaded");
            sendAgain(runner, texture);
            assertParameters(texture, GL_REPEAT);

            // Without it, that of the quality
            data.setWrap(null);
            try (Views.Scope ignored = Views.enter(scene)) {
                resources.reload(data);
            }
            runner.engine().loadUntilDone();
            sendAgain(runner, texture);
            assertParameters(texture, GL_CLAMP_TO_EDGE);

            try (Views.Scope ignored = Views.enter(scene)) {
                Views.engine().glResources().releaseResource(texture);
                resources.unloadBatch("unloadpainting");
            }
        });
    }

    // Asked, the version of the data is sent by one of the next frames
    private static void sendAgain(SceneRunner runner, Texture texture) {
        assertFalse(texture.isUpToDate());
        for (int step = 0; step < 20 && !texture.isUpToDate(); ++step)
            runner.engine().step();
    }

    private static void assertParameters(Texture texture, int wrap) {
        assertTrue(texture.isUpToDate());
        GLContext.currentState().activeTexture(0);
        GLContext.currentState().bindTexture(GL_TEXTURE_2D, texture.getRenderTextureId());
        assertEquals(wrap, glGetTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S));
        assertEquals(wrap, glGetTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T));
        assertEquals(GL_LINEAR, glGetTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER), "the filter of the quality");
    }
}
