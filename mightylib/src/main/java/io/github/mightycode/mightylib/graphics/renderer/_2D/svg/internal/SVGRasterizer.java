package io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal;

import io.github.mightycode.mightylib.graphics.GLResources;
import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.internal.GLStateCache;
import io.github.mightycode.mightylib.graphics.renderer.Mesh;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.BatchFormats;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.SharedGeometry2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.SharedRange;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.Batches2D;
import io.github.mightycode.mightylib.graphics.shader.Shader;
import io.github.mightycode.mightylib.graphics.shader.ShaderData;
import io.github.mightycode.mightylib.graphics.shader.ShaderUniforms;
import io.github.mightycode.mightylib.graphics.shader.ShaderValue;
import io.github.mightycode.mightylib.graphics.utils.GenDeleteResources;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.utils.Logger;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.lwjgl.BufferUtils;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.Arrays;

import static org.lwjgl.opengl.GL11.GL_BLEND;
import static org.lwjgl.opengl.GL11.GL_COLOR_BUFFER_BIT;
import static org.lwjgl.opengl.GL11.GL_COLOR_CLEAR_VALUE;
import static org.lwjgl.opengl.GL11.GL_LINEAR;
import static org.lwjgl.opengl.GL11.GL_NEAREST;
import static org.lwjgl.opengl.GL11.GL_ONE;
import static org.lwjgl.opengl.GL11.GL_ONE_MINUS_SRC_ALPHA;
import static org.lwjgl.opengl.GL11.GL_RGBA;
import static org.lwjgl.opengl.GL11.GL_SRC_ALPHA;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_2D;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_MAG_FILTER;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_MIN_FILTER;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_WRAP_S;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_WRAP_T;
import static org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE;
import static org.lwjgl.opengl.GL11.GL_VIEWPORT;
import static org.lwjgl.opengl.GL11.glClear;
import static org.lwjgl.opengl.GL11.glClearColor;
import static org.lwjgl.opengl.GL11.glGetFloatv;
import static org.lwjgl.opengl.GL11.glGetIntegerv;
import static org.lwjgl.opengl.GL11.glGetTexImage;
import static org.lwjgl.opengl.GL11.glTexImage2D;
import static org.lwjgl.opengl.GL11.glTexParameteri;
import static org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE;
import static org.lwjgl.opengl.GL14.glBlendFuncSeparate;
import static org.lwjgl.opengl.GL11.glBlendFunc;
import static org.lwjgl.opengl.GL21.GL_SRGB8_ALPHA8;
import static org.lwjgl.opengl.GL30.GL_COLOR_ATTACHMENT0;
import static org.lwjgl.opengl.GL30.GL_FRAMEBUFFER;
import static org.lwjgl.opengl.GL30.GL_FRAMEBUFFER_BINDING;
import static org.lwjgl.opengl.GL30.glBindFramebuffer;
import static org.lwjgl.opengl.GL30.glFramebufferTexture2D;

/*
 * Makes the SVG texture images (SVGTextureAtlas), on the main thread in the main context of the engine, at the start
 * of the rendering of a frame (outside of any batch: the binding of its framebuffer is a barrier). An image is its
 * level drawn alone (SharedGeometry2D.drawAlone, the program svg2D: the same vertices and shaders as the vector draw)
 * into its region, the box of the image (user units of the root) projected onto the region, the region and its margin
 * cleared to (0, 0, 0, 0) first; blending SRC_ALPHA, ONE_MINUS_SRC_ALPHA for the colors and ONE, ONE_MINUS_SRC_ALPHA
 * for the alpha: the image is premultiplied, its alpha exact. A layer of opacity (SVGGeometry.Layer, or an extra layer
 * of the source) is drawn into a work texture of its depth (cleared), then laid into its target by the program
 * texture2D with its opacity (a quad premultiplied, ONE, ONE_MINUS_SRC_ALPHA): exact where its shapes overlap. The
 * pages and work textures are GL_SRGB8_ALPHA8 as the framebuffers of the engine (a linear image is blended in linear
 * and encoded by the card, GL_FRAMEBUFFER_SRGB; a gamma one stored as written; texture2D gives both back). The
 * framebuffer, viewport, scissor, clear color and blending are given back afterwards.
 */
final class SVGRasterizer {
    private final GLResources glResources;
    private final Resources resources;
    private final SharedGeometry2D sharedGeometry;
    private final Batches2D batches;
    private final SVGGradientRows gradientRows;
    private Shader svgShader, textureShader;
    private int framebuffer;
    private Mesh quad;
    private int quadTexCoords;
    private final float[] texCoords = new float[8];

    // The work textures, by depth of layer (1 and more at index depth - 1), and their sizes
    private int[] work = new int[0];
    private int[] workWidths = new int[0], workHeights = new int[0];

    // The layers of the image being made (those of the geometry and the extra ones), sorted, with their parent
    private int[] layerFirst = new int[8], layerEnd = new int[8], layerParent = new int[8];
    private float[] layerOpacity = new float[8];
    private Integer[] layerOrder = new Integer[8];
    private int layerCount;

    // The values sent to the programs, reused
    private final Matrix4f projection = new Matrix4f();
    private final Matrix4f identity = new Matrix4f();
    private final Vector2f viewportSize = new Vector2f();
    private final ShaderValue projectionValue = new ShaderValue(ShaderUniforms.PROJECTION, Matrix4f.class, projection);
    private final ShaderValue viewValue = new ShaderValue(ShaderUniforms.VIEW, Matrix4f.class, identity);
    private final ShaderValue modelValue = new ShaderValue(ShaderUniforms.MODEL, Matrix4f.class, identity);
    private final ShaderValue viewportValue = new ShaderValue(ShaderUniforms.VIEWPORT_SIZE, Vector2f.class,
            viewportSize);
    private final ShaderValue linearValue = new ShaderValue(ShaderUniforms.LINEAR_COLORS, Integer.class, 0);
    private final ShaderValue tintValue = new ShaderValue(ShaderUniforms.TINT, Integer.class, -1);

    // The state given back
    private final IntBuffer savedInts = BufferUtils.createIntBuffer(16);
    private final FloatBuffer savedClear = BufferUtils.createFloatBuffer(16);

    // The image being made
    private SVGTextureImage image;
    private ISVGImageSource source;
    private SharedRange range;
    private boolean linear;

    SVGRasterizer(Engine engine, GLResources glResources, Resources resources, SVGGradientRows gradientRows) {
        this.gradientRows = gradientRows;
        this.glResources = glResources;
        this.resources = resources;
        this.sharedGeometry = SharedGeometry2D.of(engine);
        this.batches = Batches2D.of(engine);
    }

    // The programs are linked (acquired at the first call): false while they load
    private boolean programsReady() {
        if (svgShader == null) {
            svgShader = (Shader) glResources.acquire(
                    resources.getResourceOrFallback(ShaderData.class, EngineResources.SVG_2D), true);
            textureShader = (Shader) glResources.acquire(
                    resources.getResourceOrFallback(ShaderData.class, EngineResources.TEXTURE_2D), true);
        }
        return svgShader.isLoaded() && textureShader.isLoaded();
    }

    /*
     * Makes the image from its source (prepared) into the texture target (of targetWidth × targetHeight texels) at the
     * region (x, y) of its size; false when the programs still load. The state of GL given back.
     */
    boolean rasterize(SVGTextureImage image, ISVGImageSource source, int target, int x, int y) {
        if (!programsReady())
            return false;
        SVGGeometry geometry = source.geometry();
        range = geometry.range();
        if (range == null || range.isReleased())
            return false;
        this.image = image;
        this.source = source;
        this.linear = image.key().linear();
        int width = image.width(), height = image.height();
        sortLayers(geometry);

        GLContext.FlushCurrentDraws(GLContext.CAUSE_FRAMEBUFFER);
        GLStateCache state = GLContext.currentState();
        savedInts.clear();
        glGetIntegerv(GL_FRAMEBUFFER_BINDING, savedInts);
        int savedFramebuffer = savedInts.get(0);
        savedInts.clear();
        glGetIntegerv(GL_VIEWPORT, savedInts);
        int vx = savedInts.get(0), vy = savedInts.get(1), vw = savedInts.get(2), vh = savedInts.get(3);
        savedClear.clear();
        glGetFloatv(GL_COLOR_CLEAR_VALUE, savedClear);
        boolean scissor = state.isEnabled(GLStateCache.SCISSOR_TEST);

        if (framebuffer == 0)
            framebuffer = GenDeleteResources.GenFramebuffers();
        glBindFramebuffer(GL_FRAMEBUFFER, framebuffer);
        try {
            state.capability(GLStateCache.DEPTH_TEST, false);
            state.capability(GLStateCache.CULL_FACE, false);
            state.capability(GLStateCache.FRAMEBUFFER_SRGB, linear);
            glClearColor(0f, 0f, 0f, 0f);

            attach(target);
            // The region and its margin: nothing of an earlier image left
            clear(x - SVGAtlasPacker.MARGIN, y - SVGAtlasPacker.MARGIN, width + 2 * SVGAtlasPacker.MARGIN,
                    height + 2 * SVGAtlasPacker.MARGIN);
            drawRange(target, x, y, 0, 0, geometry.elementCount(), -1);
            if (Logger.isGLErrorCheck())
                Logger.CheckOpenGLError("SVG texture of " + image);
        } finally {
            // No target left attached: a texture deleted while attached to a framebuffer keeps its memory
            attach(0);
            glBindFramebuffer(GL_FRAMEBUFFER, savedFramebuffer);
            GLContext.setViewport(vx, vy, vw, vh);
            glClearColor(savedClear.get(0), savedClear.get(1), savedClear.get(2), savedClear.get(3));
            if (!scissor)
                state.disableScissor();
            this.image = null;
            this.source = null;
            this.range = null;
        }
        return true;
    }

    /*
     * Draws the elements of [first, end) into the target at (x, y): the runs between the layers inside the parent
     * layer drawn at once, each of those layers into the work texture of its depth, then laid with its opacity
     */
    private void drawRange(int target, int x, int y, int depth, int first, int end, int parent) {
        int cursor = first;
        for (int i = 0; i < layerCount; ++i) {
            if (layerParent[i] != parent)
                continue;
            if (cursor < layerFirst[i])
                drawElements(x, y, cursor, layerFirst[i]);
            int layerWork = workTexture(depth + 1);
            attach(layerWork);
            clear(0, 0, image.width(), image.height());
            drawRange(layerWork, 0, 0, depth + 1, layerFirst[i], layerEnd[i], i);
            attach(target);
            lay(layerWork, workWidths[depth], workHeights[depth], x, y, layerOpacity[i]);
            cursor = layerEnd[i];
        }
        if (cursor < end)
            drawElements(x, y, cursor, end);
    }

    // The elements of [first, end) drawn into the region at (x, y) of the target attached
    private void drawElements(int x, int y, int first, int end) {
        int width = image.width(), height = image.height();
        GLContext.setViewport(x, y, width, height);
        GLContext.currentState().scissor(x, y, width, height);
        float[] box = image.box();
        // The box onto the region: its minimum y on the first row (the top of the image, v0)
        projection.setOrtho(box[0], box[2], box[1], box[3], -1f, 1f);
        viewportSize.set(width, height);
        GLStateCache state = GLContext.currentState();
        state.blend(true, GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
        // Premultiplied colors, exact alpha
        glBlendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA);

        svgShader.use();
        send(svgShader, projectionValue);
        send(svgShader, viewValue);
        send(svgShader, viewportValue);
        linearValue.setObject(linear ? 1 : 0);
        send(svgShader, linearValue);
        SVGGradientTable gradientTable = SVGGradientTable.of(glResources);
        if (source.gradientRows() != null)
            gradientTable.sync(gradientRows);
        gradientTable.ramps().bindRenderTexture(SVGGradientTable.RAMP_UNIT);
        gradientTable.params().bindRenderTexture(SVGGradientTable.PARAMS_UNIT);

        int texels = source.writeTable(first, end);
        ByteBuffer instance = batches.aloneInstances(BatchFormats.SVG.instanceBytes());
        instance.putInt(0).putFloat(image.key().antialiasing() ? 1f : 0f).flip();
        sharedGeometry.drawAlone(range, instance, 1, source.table(), texels);
        // The cache knows the blending of SRC_ALPHA, ONE_MINUS_SRC_ALPHA only
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
    }

    // The work region (0, 0) of the image size laid into the region at (x, y) of the target, times the opacity
    private void lay(int workTexture, int workWidth, int workHeight, int x, int y, float opacity) {
        int width = image.width(), height = image.height();
        GLContext.setViewport(x, y, width, height);
        GLContext.currentState().scissor(x, y, width, height);
        GLStateCache state = GLContext.currentState();
        state.blend(true, GL_ONE, GL_ONE_MINUS_SRC_ALPHA);

        textureShader.use();
        projection.identity();
        send(textureShader, projectionValue);
        send(textureShader, viewValue);
        send(textureShader, modelValue);
        linearValue.setObject(linear ? 1 : 0);
        send(textureShader, linearValue);
        tintValue.setObject(PremultipliedTint(1f, 1f, 1f, opacity, linear));
        send(textureShader, tintValue);
        state.bindTexture(0, GL_TEXTURE_2D, workTexture);

        float u = (float) width / workWidth, v = (float) height / workHeight;
        texCoords[0] = 0f;
        texCoords[1] = 0f;
        texCoords[2] = u;
        texCoords[3] = 0f;
        texCoords[4] = u;
        texCoords[5] = v;
        texCoords[6] = 0f;
        texCoords[7] = v;
        Mesh mesh = quad();
        mesh.updateVbo(texCoords, quadTexCoords);
        mesh.draw();
    }

    /*
     * The tint packed for the programs of texture (decoded by colorIn: the sRGB values in a linear draw): the color
     * times the opacity, premultiplied, so that a premultiplied texture times it is the image faded and tinted
     */
    static int PremultipliedTint(float red, float green, float blue, float opacity, boolean linear) {
        float r = red, g = green, b = blue;
        if (linear) {
            r = ToSRGB(ToLinear(r) * opacity);
            g = ToSRGB(ToLinear(g) * opacity);
            b = ToSRGB(ToLinear(b) * opacity);
        } else {
            r *= opacity;
            g *= opacity;
            b *= opacity;
        }
        return (Byte(r) << 24) | (Byte(g) << 16) | (Byte(b) << 8) | Byte(opacity);
    }

    static float ToLinear(float c) {
        return c <= 0.04045f ? c / 12.92f : (float) Math.pow((c + 0.055) / 1.055, 2.4);
    }

    static float ToSRGB(float c) {
        c = Math.max(c, 0f);
        return c <= 0.0031308f ? c * 12.92f : (float) (1.055 * Math.pow(c, 1.0 / 2.4) - 0.055);
    }

    private static int Byte(float value) {
        return Math.round(Math.max(0f, Math.min(1f, value)) * 255f);
    }

    // A uniform the program has (a value the compiler removed is ignored, not reported)
    private static void send(Shader shader, ShaderValue value) {
        shader.sendValue(shader.location(value.getName()), value);
    }

    private void attach(int texture) {
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, texture, 0);
    }

    private static void clear(int x, int y, int width, int height) {
        GLContext.currentState().scissor(Math.max(0, x), Math.max(0, y), width, height);
        glClear(GL_COLOR_BUFFER_BIT);
    }

    // The quad of the layers laid, in clip space, made at the first use
    private Mesh quad() {
        if (quad == null) {
            quad = new Mesh(true);
            quad.addVboFloat(new float[]{-1f, -1f, 1f, -1f, 1f, 1f, -1f, 1f}, 2, Mesh.STATIC_STORE);
            quadTexCoords = quad.addVboFloat(texCoords, 2, Mesh.DYNAMIC_STORE);
            quad.setEbo(new int[]{0, 1, 2, 0, 2, 3});
            quad.retain();
        }
        return quad;
    }

    // The work texture of a depth (1 or more), at least the size of the image
    private int workTexture(int depth) {
        int index = depth - 1;
        if (index >= work.length) {
            work = Arrays.copyOf(work, depth);
            workWidths = Arrays.copyOf(workWidths, depth);
            workHeights = Arrays.copyOf(workHeights, depth);
        }
        int width = image.width(), height = image.height();
        if (work[index] != 0 && workWidths[index] >= width && workHeights[index] >= height)
            return work[index];
        if (work[index] != 0)
            GenDeleteResources.DeleteTexture(work[index]);
        int newWidth = Math.max(width, workWidths[index]), newHeight = Math.max(height, workHeights[index]);
        // A texel read once each (1 to 1): nearest
        work[index] = NewTexture(newWidth, newHeight, GL_NEAREST);
        workWidths[index] = newWidth;
        workHeights[index] = newHeight;
        return work[index];
    }

    // A texture GL_SRGB8_ALPHA8 of this size, without mipmaps, clamped
    static int NewTexture(int width, int height, int filter) {
        int texture = GenDeleteResources.GenTexture();
        GLStateCache state = GLContext.currentState();
        state.bindTexture(0, GL_TEXTURE_2D, texture);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_SRGB8_ALPHA8, width, height, 0, GL_RGBA, GL_UNSIGNED_BYTE, (ByteBuffer) null);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, filter);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, filter);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        if (Logger.isGLErrorCheck())
            Logger.CheckOpenGLError("SVG texture of " + width + " x " + height);
        return texture;
    }

    // A whole new texture cleared to (0, 0, 0, 0) by the framebuffer of the rasterizer (state given back)
    void clearTexture(int texture, int width, int height) {
        GLContext.FlushCurrentDraws(GLContext.CAUSE_FRAMEBUFFER);
        savedInts.clear();
        glGetIntegerv(GL_FRAMEBUFFER_BINDING, savedInts);
        int savedFramebuffer = savedInts.get(0);
        savedClear.clear();
        glGetFloatv(GL_COLOR_CLEAR_VALUE, savedClear);
        GLStateCache state = GLContext.currentState();
        boolean scissor = state.isEnabled(GLStateCache.SCISSOR_TEST);
        if (framebuffer == 0)
            framebuffer = GenDeleteResources.GenFramebuffers();
        glBindFramebuffer(GL_FRAMEBUFFER, framebuffer);
        attach(texture);
        glClearColor(0f, 0f, 0f, 0f);
        clear(0, 0, width, height);
        attach(0);
        glBindFramebuffer(GL_FRAMEBUFFER, savedFramebuffer);
        glClearColor(savedClear.get(0), savedClear.get(1), savedClear.get(2), savedClear.get(3));
        if (!scissor)
            state.disableScissor();
    }

    // The texels of a texture (RGBA, 4 bytes each, from its first row), as stored (premultiplied, sRGB values)
    static ByteBuffer Read(int texture, int width, int height) {
        ByteBuffer pixels = BufferUtils.createByteBuffer(width * height * 4);
        GLContext.currentState().bindTexture(0, GL_TEXTURE_2D, texture);
        glGetTexImage(GL_TEXTURE_2D, 0, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
        return pixels;
    }

    long workBytes() {
        long bytes = 0L;
        for (int i = 0; i < work.length; ++i)
            bytes += 4L * workWidths[i] * workHeights[i];
        return bytes;
    }

    int workTextureCount() {
        int count = 0;
        for (int texture : work)
            count += texture != 0 ? 1 : 0;
        return count;
    }

    // Every object deleted (main context current)
    void close() {
        for (int i = 0; i < work.length; ++i) {
            if (work[i] != 0)
                GenDeleteResources.DeleteTexture(work[i]);
        }
        work = new int[0];
        workWidths = workHeights = new int[0];
        if (framebuffer != 0) {
            GLContext.current().deleteFramebuffer(framebuffer);
            framebuffer = 0;
        }
        if (quad != null) {
            quad.release();
            quad = null;
        }
        if (svgShader != null) {
            glResources.releaseResource(svgShader);
            glResources.releaseResource(textureShader);
            svgShader = textureShader = null;
        }
    }

    // ---- Layers ----

    // The layers of the geometry and of the source, sorted by first element then longest, with their parent
    private void sortLayers(SVGGeometry geometry) {
        int fileLayers = geometry.layerCount();
        int extra = source.extraLayerCount();
        layerCount = fileLayers + extra;
        if (layerFirst.length < layerCount) {
            int size = Math.max(layerCount, layerFirst.length * 2);
            layerFirst = Arrays.copyOf(layerFirst, size);
            layerEnd = Arrays.copyOf(layerEnd, size);
            layerParent = Arrays.copyOf(layerParent, size);
            layerOpacity = Arrays.copyOf(layerOpacity, size);
            layerOrder = Arrays.copyOf(layerOrder, size);
        }
        int[] firsts = new int[layerCount], ends = new int[layerCount];
        float[] opacities = new float[layerCount];
        for (int i = 0; i < fileLayers; ++i) {
            SVGGeometry.Layer layer = geometry.layer(i);
            firsts[i] = layer.firstElement();
            ends[i] = layer.endElement();
            opacities[i] = layer.opacity();
        }
        for (int i = 0; i < extra; ++i) {
            firsts[fileLayers + i] = source.extraLayerFirst(i);
            ends[fileLayers + i] = source.extraLayerEnd(i);
            opacities[fileLayers + i] = source.extraLayerOpacity(i);
        }
        for (int i = 0; i < layerCount; ++i)
            layerOrder[i] = i;
        // An outer layer before the layers inside it; at equal ranges, the order given (the file outside a handle)
        Arrays.sort(layerOrder, 0, layerCount, (a, b) -> firsts[a] != firsts[b] ? Integer.compare(firsts[a], firsts[b])
                : ends[a] != ends[b] ? Integer.compare(ends[b], ends[a]) : Integer.compare(a, b));
        for (int i = 0; i < layerCount; ++i) {
            int from = layerOrder[i];
            layerFirst[i] = firsts[from];
            layerEnd[i] = ends[from];
            layerOpacity[i] = opacities[from];
            // The innermost earlier layer that holds it
            int parent = i - 1;
            while (parent >= 0 && !(layerFirst[parent] <= layerFirst[i] && layerEnd[i] <= layerEnd[parent]))
                parent = layerParent[parent];
            layerParent[i] = parent;
        }
    }
}
