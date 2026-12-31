package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.renderer.EBlendMode;
import io.github.mightycode.mightylib.graphics.renderer.Material;
import io.github.mightycode.mightylib.graphics.renderer._2D.EFrameBufferFormat;
import io.github.mightycode.mightylib.graphics.renderer._2D.FrameBuffer;
import io.github.mightycode.mightylib.graphics.renderer._2D.IRenderTextureBindable;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer.internal.FullScreenPass;
import io.github.mightycode.mightylib.graphics.surface.BasicBindableObject;
import io.github.mightycode.mightylib.graphics.surface.TextureParameters;
import io.github.mightycode.mightylib.graphics.utils.GenDeleteResources;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.Logger;
import org.joml.Vector2f;

import java.util.List;

import static org.lwjgl.opengl.GL11.GL_MAX_TEXTURE_SIZE;
import static org.lwjgl.opengl.GL11.GL_RED;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_2D;
import static org.lwjgl.opengl.GL11.GL_NEAREST_MIPMAP_NEAREST;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_MIN_FILTER;
import static org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE;
import static org.lwjgl.opengl.GL11.glGetInteger;
import static org.lwjgl.opengl.GL11.glTexImage2D;
import static org.lwjgl.opengl.GL11.glTexParameteri;
import static org.lwjgl.opengl.GL12.GL_TEXTURE_BASE_LEVEL;
import static org.lwjgl.opengl.GL12.GL_TEXTURE_MAX_LEVEL;
import static org.lwjgl.opengl.GL30.GL_COLOR;
import static org.lwjgl.opengl.GL30.GL_COLOR_ATTACHMENT0;
import static org.lwjgl.opengl.GL30.GL_FRAMEBUFFER;
import static org.lwjgl.opengl.GL30.GL_FRAMEBUFFER_COMPLETE;
import static org.lwjgl.opengl.GL30.glCheckFramebufferStatus;
import static org.lwjgl.opengl.GL30.glClearBufferfv;
import static org.lwjgl.opengl.GL30.glFramebufferTexture2D;
import static org.lwjgl.opengl.GL33.GL_TEXTURE_SWIZZLE_A;

/*
 * The occlusion image of a lighting: one channel (R8), 1 where the light of the lights with shadows stops, drawn by the
 * camera of the light image (OcclusionCamera): its pixels are those of that image, with a margin of whole pixels around
 * it, the rectangle OcclusionRect gives. Its texture is only made larger (the capacity kept, the viewport on the part
 * used, at its bottom left): its top row is the top of the rectangle, like a view. Its texture has LEVELS reduced
 * levels, drawn after it, that say where a cell of 2, 4, 8 or 16 texels holds something: the paths of the shader jump
 * over the empty ones. Main thread.
 */
final class OcclusionImage implements IOcclusion2D {
    // A texture made larger by steps of this many pixels, not reallocated for each pixel of a growing rectangle
    private static final int STEP = 64;
    // The reduced levels (ML_SKIP_LEVELS of utils/shadow2D.glsl): STEP is a multiple of the cell of the last one
    private static final int LEVELS = 4;
    private static final float[] CLEAR = {0f, 0f, 0f, 0f};
    private static final float[] FULL = {1f, 1f, 1f, 1f};
    private static final int WHITE = 0xFFFFFFFF;

    private final OcclusionCamera camera = new OcclusionCamera();
    private final OcclusionRuns runs = new OcclusionRuns();
    private FrameBuffer target;
    // The targets of the levels 1 to LEVELS of its texture, in the context that made them
    private final int[] levels = new int[LEVELS];
    private GLContext levelsOwner;
    private FullScreenPass reduce;
    // The levels say that everything holds something: their program is still loading
    private boolean levelsFull;
    private Material material;
    // The debug view over the surface (Lighting2D.setShowOcclusion), made at its first use
    private Material overlay;
    private static final int OVERLAY = 0xFF33339A;
    private int maxTextureSize;

    // The rectangle of the last drawing, in pixels of the light image, and its scale
    private int x;
    private int y;
    private int width;
    private int height;
    // Those of the camera at zoom 1: the unit of the rectangles of the grids
    private float pixelsPerUnit = 1f;
    private float zoom = 1f;
    private boolean drawn;

    private int lastOccluders;
    // Of the occluder being drawn
    private final float[] corners = new float[8];
    private int lastCells;
    private int lastRects;

    // During a drawing: the batch and the state of the white rectangles
    private DrawBatch2D batch;
    private int state;
    private final OcclusionRuns.IRectSink sink = this::pixelRect;

    // The largest side the GPU allows, read once
    int maxTextureSize() {
        if (maxTextureSize == 0)
            maxTextureSize = Math.max(1, glGetInteger(GL_MAX_TEXTURE_SIZE));
        return maxTextureSize;
    }

    // Binds the image for the rectangle (made larger when it must): the draws asked before go to their target
    void bindForDrawing(OcclusionRect rect) {
        x = rect.x();
        y = rect.y();
        width = rect.width();
        height = rect.height();
        pixelsPerUnit = rect.pixelsPerUnit();
        zoom = rect.zoom();
        ensureCapacity(width, height);
        target.bindFrameBuffer();
    }

    // Draws the image bound over its rectangle, around what the camera of the light image shows: grids, occluders turned
    // on, then the drawers. The scissor is off.
    void draw(Lighting2D lighting, DrawBatch2D viewBatch, Camera2D lightCamera, OcclusionRect rect,
              List<IOccluderGrid2D> grids, OccluderList occluders, List<IOcclusionDrawer> drawers) {
        GLContext.setViewport(0, 0, width, height);
        glClearBufferfv(GL_COLOR, 0, CLEAR);
        camera.show(lightCamera, rect);

        batch = viewBatch;
        lastCells = 0;
        lastRects = 0;
        lastOccluders = 0;
        if (material == null) {
            material = new Material(EngineResources.COLOR_SHAPE_2D);
            material.setBlendMode(EBlendMode.NONE);
            material.retain();
        }
        // Its program still loading: the grids and the occluders are drawn once it is loaded
        state = batch.state(material, camera, ELightReception2D.NONE);
        if (state >= 0) {
            for (int i = 0; i < grids.size(); ++i) {
                lastRects += runs.emit(grids.get(i), rect.gridX(), rect.gridY(), rect.gridWidth(), rect.gridHeight(),
                        pixelsPerUnit, sink);
                lastCells += runs.cells();
            }
            drawOccluders(occluders);
        }
        for (int i = 0; i < drawers.size(); ++i) {
            Lighting2D.KeepOrder(batch);
            drawers.get(i).drawOcclusion(lighting, batch, camera);
        }
        batch = null;

        // The draws sent into the image
        target.unbindFrameBuffer();
        drawLevels();
        drawn = true;
    }

    // The levels 1 to LEVELS, each from the one before, over the part of the image drawn. Beyond it, the image holds
    // nothing: whatever the levels say there, a path finds the same
    private void drawLevels() {
        if (reduce == null) {
            reduce = new FullScreenPass(EngineResources.OCCLUSION_REDUCE);
            reduce.setBlendMode(EBlendMode.NONE);
        }
        if (!reduce.material().isShaderLoaded()) {
            for (int i = 0; i < LEVELS && !levelsFull; ++i) {
                levelsOwner.bindFramebuffer(levels[i]);
                glClearBufferfv(GL_COLOR, 0, FULL);
                levelsOwner.unbindFramebuffer(levels[i]);
            }
            levelsFull = true;
            return;
        }

        levelsFull = false;
        reduce.material().setMainTexture(target);
        for (int i = 0; i < LEVELS; ++i) {
            int cell = 2 << i;
            levelsOwner.bindFramebuffer(levels[i]);
            GLContext.setViewport(0, 0, (width + cell - 1) / cell, (height + cell - 1) / cell);
            // Only the level before is read while this one is drawn
            showLevels(i, i);
            reduce.display();
            levelsOwner.unbindFramebuffer(levels[i]);
        }
        showLevels(0, LEVELS);
        if (Logger.isGLErrorCheck())
            Logger.CheckOpenGLError("Reduced levels of the occlusion image");
    }

    // The levels of the texture its readers see
    private void showLevels(int first, int last) {
        target.bindRenderTexture(0);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_BASE_LEVEL, first);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAX_LEVEL, last);
    }

    // The levels of a texture just made
    private void createLevels() {
        levelsOwner = GLContext.current();
        target.bindRenderTexture(0);
        for (int i = 1; i <= LEVELS; ++i)
            glTexImage2D(GL_TEXTURE_2D, i, target.getFormat().internalFormat(), Math.max(1, target.getWidth() >> i),
                    Math.max(1, target.getHeight() >> i), 0, GL_RED, GL_UNSIGNED_BYTE, 0);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAX_LEVEL, LEVELS);
        // A texture is read beyond its first level only when its filter uses them
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST_MIPMAP_NEAREST);
        for (int i = 0; i < LEVELS; ++i) {
            levels[i] = GenDeleteResources.GenFramebuffers();
            levelsOwner.bindFramebuffer(levels[i]);
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, target.getRenderTextureId(),
                    i + 1);
            if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE)
                Logger.Error(Logger.CATEGORY_GL, "The level " + (i + 1) + " of the occlusion image is not complete");
            levelsOwner.unbindFramebuffer(levels[i]);
        }
        levelsFull = false;
        Logger.CheckOpenGLError("Create the levels of the occlusion image");
    }

    // Before their texture
    private void deleteLevels() {
        for (int i = 0; i < LEVELS; ++i) {
            if (levels[i] != 0)
                levelsOwner.deleteFramebuffer(levels[i]);
            levels[i] = 0;
        }
    }

    // Not drawn this frame (no light with shadows in the view): nothing occludes
    void skip() {
        drawn = false;
        lastOccluders = 0;
        lastCells = 0;
        lastRects = 0;
    }

    private void drawOccluders(OccluderList occluders) {
        int count = occluders.startDrawing();
        for (int i = 0; i < count; ++i) {
            Occluder2D occluder = occluders.drawnAt(i);
            if (occluder == null || !occluder.isEnabled())
                continue;

            // Its size may come from its anchor
            occluder.placeForDrawing();
            if (occluder.getWidth() <= 0f || occluder.getHeight() <= 0f)
                continue;
            occluder.drawnCorners(corners);
            batch.quad(state, 0, 0f,
                    corners[0], corners[1], 0f, 0f,
                    corners[2], corners[3], 1f, 0f,
                    corners[4], corners[5], 1f, 1f,
                    corners[6], corners[7], 0f, 1f,
                    WHITE);
            ++lastOccluders;
        }
    }

    // A rectangle of OcclusionRuns, in pixels of the camera at zoom 1
    private void pixelRect(int left, int top, int rectWidth, int rectHeight) {
        unitRect(left / pixelsPerUnit, top / pixelsPerUnit, (left + rectWidth) / pixelsPerUnit,
                (top + rectHeight) / pixelsPerUnit);
    }

    private void unitRect(float minX, float minY, float maxX, float maxY) {
        batch.quad(state, 0, 0f,
                minX, minY, 0f, 0f,
                maxX, minY, 1f, 0f,
                maxX, maxY, 1f, 1f,
                minX, maxY, 0f, 1f,
                WHITE);
    }

    private void ensureCapacity(int neededWidth, int neededHeight) {
        if (target != null && target.getWidth() >= neededWidth && target.getHeight() >= neededHeight)
            return;

        int newWidth = RoundUp(Math.max(neededWidth, target == null ? 0 : target.getWidth()));
        int newHeight = RoundUp(Math.max(neededHeight, target == null ? 0 : target.getHeight()));
        // The rectangle is never larger than the GPU allows (Lighting2D cuts it)
        int max = maxTextureSize();
        newWidth = Math.min(newWidth, max);
        newHeight = Math.min(newHeight, max);
        if (target != null) {
            // The draws asked before read the texture deleted (the glow of the lights in the air)
            GLContext.FlushCurrentDraws(GLContext.CAUSE_FRAMEBUFFER);
            deleteLevels();
            target.unload();
        }
        target = new FrameBuffer(new BasicBindableObject().setQualityTexture(TextureParameters.PIXEL_ART_PARAMETERS),
                newWidth, newHeight, EFrameBufferFormat.R8, false);
        // Its alpha is its red: the debug view is transparent where nothing occludes (the red read by the shadows
        // is not changed)
        GLContext.FlushCurrentDraws(GLContext.CAUSE_FRAMEBUFFER);
        GLContext.currentState().bindTexture(GL_TEXTURE_2D, target.getRenderTextureId());
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_SWIZZLE_A, GL_RED);
        Logger.CheckOpenGLError("Swizzle of the occlusion image : " + target.getRenderTextureId());
        createLevels();
        if (overlay != null)
            overlay.setMainTexture(target);
    }

    // The image drawn in translucent red over the surface bound, through the screen camera of the view: pixel on pixel,
    // at the place of the light image in the view (grid)
    void drawOverlay(DrawBatch2D batch, Camera2D screenCamera, LightGrid grid) {
        if (target == null)
            return;
        if (overlay == null) {
            overlay = new Material(EngineResources.TEXTURE_2D);
            overlay.setMainTexture(target);
            overlay.setBlendMode(EBlendMode.ALPHA);
            overlay.retain();
        }
        int overlayState = batch.state(overlay, screenCamera, ELightReception2D.NONE);
        if (overlayState < 0)
            return;

        float left = (float) (x - grid.margin() - grid.moveX());
        float top = (float) (y - grid.margin() - grid.moveY());
        float right = left + width;
        float bottom = top + height;
        // The top of the rectangle is the top row of its part of the texture
        float u = width / (float) target.getWidth();
        float v = height / (float) target.getHeight();
        batch.quad(overlayState, 0, 0f,
                left, top, 0f, v,
                right, top, u, v,
                right, bottom, u, 0f,
                left, bottom, 0f, 0f,
                OVERLAY);
    }

    private static int RoundUp(int size) {
        return Math.max(STEP, (size + STEP - 1) / STEP * STEP);
    }

    // Pixels of the image per pixel of the camera at zoom 1
    float zoom() {
        return zoom;
    }

    int lastOccluders() {
        return lastOccluders;
    }

    int lastCells() {
        return lastCells;
    }

    int lastRects() {
        return lastRects;
    }

    void release() {
        if (target != null) {
            deleteLevels();
            target.unload();
            target = null;
        }
        if (reduce != null) {
            reduce.unload();
            reduce = null;
        }
        if (material != null) {
            material.release();
            material = null;
        }
        if (overlay != null) {
            overlay.release();
            overlay = null;
        }
        drawn = false;
    }

    // ---- IOcclusion2D ----

    @Override
    public boolean isDrawn() {
        return drawn;
    }

    @Override
    public IRenderTextureBindable texture() {
        return target;
    }

    @Override
    public int x() {
        return x;
    }

    @Override
    public int y() {
        return y;
    }

    @Override
    public int width() {
        return width;
    }

    @Override
    public int height() {
        return height;
    }

    @Override
    public float pixelsPerUnit() {
        return pixelsPerUnit * zoom;
    }

    @Override
    public Vector2f toOcclusion(float worldX, float worldY, Vector2f out) {
        return camera.toTexel(worldX, worldY, out);
    }
}
