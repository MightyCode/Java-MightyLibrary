package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import io.github.mightycode.mightylib.graphics.renderer.EBlendMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.FrameBuffer;
import io.github.mightycode.mightylib.graphics.renderer.internal.FullScreenPass;
import io.github.mightycode.mightylib.graphics.shader.ShaderValue;
import io.github.mightycode.mightylib.graphics.utils.GpuTimer;
import io.github.mightycode.mightylib.resources.EngineResources;

import static org.lwjgl.opengl.GL30.GL_COLOR;
import static org.lwjgl.opengl.GL30.glClearBufferfv;

/*
 * The glow of the lights in the air under a surface finer than the light image: drawn into an image of the same size
 * and on the same pixels as that one, then added at once over the surface. The pixels of the game are kept, and the
 * shadows are searched once per pixel of the image, however fine the surface is. Its objects are made at the first glow
 * drawn so. Main thread.
 */
final class AirLightImage {
    private static final float[] NOTHING = {0f, 0f, 0f, 0f};

    // How the surface reads the light image: utils/lightPixel.glsl
    private final ShaderValue surfaceScale;
    private final ShaderValue readOffset;
    private FrameBuffer image;
    private FullScreenPass pass;
    private final GpuTimer gpuTimer = new GpuTimer("light in the air");

    AirLightImage(ShaderValue surfaceScale, ShaderValue readOffset) {
        this.surfaceScale = surfaceScale;
        this.readOffset = readOffset;
    }

    // Binds the image, empty: the draws asked before go to their target. The target of the view is saved
    void begin(ViewTarget target, int width, int height) {
        image = Lighting2D.SizedImage(image, width, height);
        image.bindFrameBuffer();
        gpuTimer.begin();
        target.drawInto(width, height);
        glClearBufferfv(GL_COLOR, 0, NOTHING);
    }

    // The lights sent into the image, then the image added over the target of the view, given back
    void end(ViewTarget target) {
        image.unbindFrameBuffer();
        gpuTimer.end();
        target.giveBack();

        if (pass == null) {
            pass = new FullScreenPass(EngineResources.AIR_LIGHT_2D).optional(surfaceScale).optional(readOffset);
            pass.setBlendMode(EBlendMode.ADDITIVE);
        }
        // Another one once its size changed; its program still loading: added once loaded
        pass.material().setMainTexture(image);
        if (pass.material().isShaderLoaded())
            pass.display();
    }

    double gpuMillis() {
        return gpuTimer.lastMillis();
    }

    void release() {
        gpuTimer.release();
        if (pass != null) {
            pass.unload();
            pass = null;
        }
        if (image != null) {
            image.unload();
            image = null;
        }
    }
}
