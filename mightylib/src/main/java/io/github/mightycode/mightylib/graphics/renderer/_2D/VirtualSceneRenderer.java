package io.github.mightycode.mightylib.graphics.renderer._2D;

import io.github.mightycode.mightylib.graphics.color.ERenderColorSpace;
import io.github.mightycode.mightylib.graphics.color.IColorService;
import io.github.mightycode.mightylib.graphics.color.PictureSettings;
import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.renderer.internal.FullScreenPass;
import io.github.mightycode.mightylib.graphics.shader.ShaderUniforms;
import io.github.mightycode.mightylib.graphics.shader.ShaderValue;
import io.github.mightycode.mightylib.graphics.surface.BasicBindableObject;
import io.github.mightycode.mightylib.graphics.surface.TextureParameters;
import io.github.mightycode.mightylib.main.EScaleMode;
import io.github.mightycode.mightylib.main.IView;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.WindowInfo;
import io.github.mightycode.mightylib.graphics.surface.IGLBindable;
import io.github.mightycode.mightylib.resources.EngineResources;

import java.util.function.BiConsumer;

import static org.lwjgl.opengl.GL11.GL_LINEAR;
import static org.lwjgl.opengl.GL11.GL_NEAREST;

/**
 * The framebuffer of a view (sRGB) and its final pass to the window: the shader of the view, or of the engine
 * (IColorService.finalPassShader, EngineResources.POST_PROCESSING by default), with the settings of the picture.
 * Drawn in the image rectangle of the window (Window.beginFinalPass).
 */
public final class VirtualSceneRenderer extends RectangleRenderer {
    private final FrameBuffer frameBuffer;
    // Pixels of the framebuffer per virtual pixel
    private int surfaceScale;
    private final PassValues values = new PassValues();
    private final WindowInfo info;
    // The surface is made by the engine: its filter follows the scale mode of the window (null: given by the view)
    private EScaleMode filteredFor;
    private final boolean ownSurface;
    // Final pass of another shader than the default one, created when the chosen shader changes
    private FullScreenPass otherPass;
    private String otherShader;
    private PassValues otherValues;

    /**
     * The surface of a view: the virtual size of its window, or that of the image in the window
     * (WindowInfo.getSurfaceScale), followed by followWindow. bindable: its parameters (filter, wrapping), kept; null
     * for a surface filtered as the scale mode of the window asks (INTEGER: nearest, FIT: linear), followed when the
     * mode changes.
     */
    public VirtualSceneRenderer(WindowInfo info, IGLBindable bindable){
        super(EngineResources.POST_PROCESSING);
        this.info = info;
        // Written to the window without the sRGB encoding: the final pass encodes itself
        setColorSpace(ERenderColorSpace.GAMMA);
        values.register(this::putOptionalValue);
        ownSurface = bindable == null;
        IGLBindable surface = ownSurface
                ? new BasicBindableObject().setQualityTexture(TextureParameters.LINEAR_PARAMETERS) : bindable;
        surfaceScale = info.getSurfaceScale();
        frameBuffer = new FrameBuffer(surface, info.getVirtualSizeRef().x * surfaceScale,
                info.getVirtualSizeRef().y * surfaceScale);
        followScaleMode();
    }

    /**
     * Gives the surface the size its window asks now (its virtual size, its factor, its resolution), the image on it lost
     * when it changes; the framebuffer stays the same object. Called before the view draws on it, never in the middle
     * of a frame.
     */
    public void followWindow() {
        surfaceScale = info.getSurfaceScale();
        frameBuffer.resize(info.getVirtualSizeRef().x * surfaceScale, info.getVirtualSizeRef().y * surfaceScale);
    }

    /** Pixels of the target of the draws per virtual pixel: those of this surface while it is bound, 1 elsewhere. */
    public int boundSurfaceScale() {
        return frameBuffer.isBound() ? surfaceScale : 1;
    }

    // Read at each frame: a mode changed by the game takes effect at the next one
    private void followScaleMode() {
        if (!ownSurface || filteredFor == info.getScaleMode())
            return;

        filteredFor = info.getScaleMode();
        frameBuffer.setFilter(filteredFor == EScaleMode.INTEGER ? GL_NEAREST : GL_LINEAR);
    }

    // The whole window, in normalized device coordinates
    @Override
    protected float[] calculatePosition() {
        return FullScreenPass.WholeTarget();
    }

    // The pass of the current view (resolved at each frame: a change takes effect at once)
    @Override
    public void display() {
        followScaleMode();
        IView view = Views.current();
        IColorService colors = view.engine().colors();
        String shaderName = colors.resolveFinalPassShader(view.finalPassShader());
        PictureSettings picture = colors.resolvePicture(view.picture());

        if (EngineResources.POST_PROCESSING.equals(shaderName)) {
            releaseOtherPass();
            values.update(picture);
            super.display();
            return;
        }

        if (otherPass == null || !otherShader.equals(shaderName)) {
            releaseOtherPass();
            FullScreenPass pass = new FullScreenPass(shaderName);
            pass.setColorSpace(ERenderColorSpace.GAMMA);
            otherPass = pass;
            otherShader = shaderName;
            otherValues = new PassValues();
            otherValues.register((name, value) -> pass.optional(value));
        }
        otherValues.update(picture);
        otherPass.display();
    }

    /**
     * Draws the image of the last display again (unbindFrameBuff called before), by the same shader with the same
     * settings: the current view, which may not be the one of this surface any more, decides nothing.
     */
    public void displayAgain() {
        followScaleMode();
        if (otherPass != null)
            otherPass.display();
        else
            super.display();
    }

    /**
     * The last display showed its image: false while the shader of the final pass is on its way or when it failed.
     */
    public boolean isImageShown() {
        return (otherPass != null ? otherPass : this).material().isShaderLoaded();
    }

    // The shader drawing the final pass now
    public String finalPassShader() {
        return otherPass != null ? otherShader : EngineResources.POST_PROCESSING;
    }

    public FrameBuffer getFrameBuffer(){
        return frameBuffer;
    }


    /** The next draws go to the surface, the viewport is the whole of it. */
    public void bindFrameBuff(){
        frameBuffer.bindFrameBuffer();
        GLContext.setViewport(0, 0, frameBuffer.getWidth(), frameBuffer.getHeight(), surfaceScale);
    }


    public void unbindFrameBuff(){
        frameBuffer.unbindFrameBuffer();
        frameBuffer.bindRenderTexture();
    }

    private void releaseOtherPass() {
        if (otherPass != null) {
            otherPass.unload();
            otherPass = null;
            otherShader = null;
            otherValues = null;
        }
    }

    @Override
    public void unload() {
        super.unload();
        releaseOtherPass();
        frameBuffer.unload();
    }

    // The settings of the picture, sent when the shader of the pass has them
    private static final class PassValues {
        private final ShaderValue gamma = new ShaderValue(ShaderUniforms.GAMMA, Float.class, 1f);
        private final ShaderValue brightness = new ShaderValue(ShaderUniforms.BRIGHTNESS, Float.class, 1f);
        private final ShaderValue contrast = new ShaderValue(ShaderUniforms.CONTRAST, Float.class, 1f);
        private PictureSettings sent;

        void register(BiConsumer<String, ShaderValue> putOptionalValue) {
            putOptionalValue.accept(gamma.getName(), gamma);
            putOptionalValue.accept(brightness.getName(), brightness);
            putOptionalValue.accept(contrast.getName(), contrast);
        }

        // Immutable settings: the same object changes nothing
        void update(PictureSettings picture) {
            if (picture == sent)
                return;

            gamma.setObject(picture.gamma());
            brightness.setObject(picture.brightness());
            contrast.setObject(picture.contrast());
            sent = picture;
        }
    }
}
