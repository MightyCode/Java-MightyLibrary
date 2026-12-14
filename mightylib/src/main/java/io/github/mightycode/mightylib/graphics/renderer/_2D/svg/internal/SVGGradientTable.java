package io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal;

import io.github.mightycode.mightylib.graphics.GLResources;
import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.internal.GraphicsAccess;
import io.github.mightycode.mightylib.graphics.internal.IGLSharedState;
import io.github.mightycode.mightylib.graphics.renderer._2D.IRenderTextureBindable;
import io.github.mightycode.mightylib.graphics.utils.GenDeleteResources;
import io.github.mightycode.mightylib.utils.Logger;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;

import static org.lwjgl.opengl.GL11.GL_FLOAT;
import static org.lwjgl.opengl.GL11.GL_LINEAR;
import static org.lwjgl.opengl.GL11.GL_MAX_TEXTURE_SIZE;
import static org.lwjgl.opengl.GL11.GL_NEAREST;
import static org.lwjgl.opengl.GL11.GL_RGBA;
import static org.lwjgl.opengl.GL11.GL_RGBA8;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_2D;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_MAG_FILTER;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_MIN_FILTER;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_WRAP_S;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_WRAP_T;
import static org.lwjgl.opengl.GL11.GL_UNPACK_ALIGNMENT;
import static org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE;
import static org.lwjgl.opengl.GL11.glGetInteger;
import static org.lwjgl.opengl.GL11.glPixelStorei;
import static org.lwjgl.opengl.GL11.glTexImage2D;
import static org.lwjgl.opengl.GL11.glTexParameteri;
import static org.lwjgl.opengl.GL11.glTexSubImage2D;
import static org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE;
import static org.lwjgl.opengl.GL30.GL_RGBA32F;

/*
 * The gradient table of an engine on the GPU (GLResources.shared, one per engine and share group): two textures of
 * one row per gradient painted, the ramps (GL_RGBA8, not sRGB: the sRGB values themselves, filtered linearly between
 * texels, RAMP_TEXELS wide) and the parameters (GL_RGBA32F, 3 texels wide, read by texelFetch), bound on the units 1
 * and 2 of every SVG renderer (the same objects for all: a gradient never cuts a series of the batch). Their content
 * is the mirror of SVGGradientRows, sent by sync before a draw that reads it: the whole textures when the capacity
 * changed, else the rows changed. Deleted with GLResources. Main thread only.
 */
public final class SVGGradientTable implements IGLSharedState {
    // The units of the material of an SVG renderer
    public static final int RAMP_UNIT = 1;
    public static final int PARAMS_UNIT = 2;
    private static final int PARAM_TEXELS = SVGGradientMath.PARAM_FLOATS / 4;

    private int rampId = -1;
    private int paramsId = -1;
    // The capacity of the textures on the GPU (-1: not made), of the mirror they hold
    private int sentCapacity = -1;
    private int sentVersion = -1;

    private final IRenderTextureBindable ramps = new Unit(true);
    private final IRenderTextureBindable params = new Unit(false);

    private SVGGradientTable() {
    }

    // The table of these GL resources, made at the first call
    public static SVGGradientTable of(GLResources glResources) {
        return GraphicsAccess.glResources().shared(glResources, SVGGradientTable.class, SVGGradientTable::new);
    }

    // The most rows of a texture of the current context, at most SVGGradientRows.MAX_ROWS
    public static int MaxRows() {
        return Math.min(glGetInteger(GL_MAX_TEXTURE_SIZE), SVGGradientRows.MAX_ROWS);
    }

    public IRenderTextureBindable ramps() {
        return ramps;
    }

    public IRenderTextureBindable params() {
        return params;
    }

    // Sends what changed in the rows since the last call; nothing when nothing changed
    public void sync(SVGGradientRows rows) {
        if (rampId == -1) {
            rampId = GenDeleteResources.GenTexture();
            paramsId = GenDeleteResources.GenTexture();
            setUp(rampId, GL_LINEAR);
            setUp(paramsId, GL_NEAREST);
        }
        int capacity = Math.max(rows.capacity(), 1);
        if (capacity != sentCapacity || rows.version() != sentVersion) {
            send(rows, 0, capacity, true);
            sentCapacity = capacity;
            sentVersion = rows.version();
        } else {
            for (int start = rows.dirtyRunStart(0); start >= 0; ) {
                int end = rows.dirtyRunEnd(start);
                send(rows, start, end - start, false);
                start = rows.dirtyRunStart(end);
            }
        }
        rows.clearDirty();
    }

    private static void setUp(int texture, int filter) {
        GLContext.currentState().bindTexture(GL_TEXTURE_2D, texture);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, filter);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, filter);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
    }

    // The rows from first, count of them: the whole textures made again at the capacity when whole
    private void send(SVGGradientRows rows, int first, int count, boolean whole) {
        int available = Math.max(Math.min(count, rows.capacity() - first), 0);
        ByteBuffer rampBytes = MemoryUtil.memCalloc(count * SVGGradientMath.RAMP_BYTES);
        FloatBuffer paramFloats = MemoryUtil.memCallocFloat(count * SVGGradientMath.PARAM_FLOATS);
        try {
            rampBytes.put(rows.ramps(), first * SVGGradientMath.RAMP_BYTES, available * SVGGradientMath.RAMP_BYTES)
                    .clear();
            paramFloats.put(rows.params(), first * SVGGradientMath.PARAM_FLOATS,
                    available * SVGGradientMath.PARAM_FLOATS).clear();
            glPixelStorei(GL_UNPACK_ALIGNMENT, 4);

            GLContext.currentState().bindTexture(GL_TEXTURE_2D, rampId);
            if (whole) {
                glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, SVGGradientMath.RAMP_TEXELS, count, 0, GL_RGBA,
                        GL_UNSIGNED_BYTE, rampBytes);
            } else {
                glTexSubImage2D(GL_TEXTURE_2D, 0, 0, first, SVGGradientMath.RAMP_TEXELS, count, GL_RGBA,
                        GL_UNSIGNED_BYTE, rampBytes);
            }
            GLContext.currentState().bindTexture(GL_TEXTURE_2D, paramsId);
            if (whole) {
                glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA32F, PARAM_TEXELS, count, 0, GL_RGBA, GL_FLOAT,
                        paramFloats);
            } else {
                glTexSubImage2D(GL_TEXTURE_2D, 0, 0, first, PARAM_TEXELS, count, GL_RGBA, GL_FLOAT, paramFloats);
            }
            if (Logger.isGLErrorCheck())
                Logger.CheckOpenGLError("Send the SVG gradient table");
        } finally {
            MemoryUtil.memFree(rampBytes);
            MemoryUtil.memFree(paramFloats);
        }
    }

    @Override
    public void delete() {
        if (rampId != -1) {
            GenDeleteResources.DeleteTexture(rampId);
            GenDeleteResources.DeleteTexture(paramsId);
            rampId = paramsId = -1;
        }
        sentCapacity = sentVersion = -1;
    }

    // One of the two textures, as a material binds it
    private final class Unit implements IRenderTextureBindable {
        private final boolean ramp;

        Unit(boolean ramp) {
            this.ramp = ramp;
        }

        @Override
        public void bindRenderTexture(int position) {
            GLContext.currentState().activeTexture(position);
            int id = getRenderTextureId();
            GLContext.currentState().bindTexture(GL_TEXTURE_2D, Math.max(id, 0));
            if (Logger.isGLErrorCheck())
                Logger.CheckOpenGLError("Bind the SVG gradient table");
        }

        @Override
        public int getWidth() {
            return ramp ? SVGGradientMath.RAMP_TEXELS : PARAM_TEXELS;
        }

        @Override
        public int getHeight() {
            return Math.max(sentCapacity, 1);
        }

        @Override
        public int getRenderTextureId() {
            return ramp ? rampId : paramsId;
        }
    }
}
