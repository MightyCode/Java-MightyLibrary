package io.github.mightycode.mightylib.graphics.shader;

import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.GLElement;
import io.github.mightycode.mightylib.graphics.utils.GenDeleteResources;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryStack;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.lwjgl.opengl.GL20.*;
import static org.lwjgl.opengl.GL30.glBindFragDataLocation;
import static org.lwjgl.opengl.GL30.glGetFragDataLocation;
import static org.lwjgl.opengl.GL32C.GL_GEOMETRY_SHADER;

/**
 * The program of a ShaderData on the card, compiled and linked step by step (a stage per step, then the link).
 * A program that does not compile at its first loading makes the element failed (its users get the fallback);
 * one that does not compile on a hot reload keeps the previous program.
 * The programs are shared between the windows; the program in use is a state of each context (GLContext).
 */
public class Shader extends GLElement {
    private final ShaderData data;

    private int program = -1;
    // Version of the data the program was built from
    private int programVersion;
    // Version whose hot reload failed: not tried again until the data changes again
    private int rejectedVersion = -1;
    // Program being built (load or reload), from the sources taken at its start
    private Build build;

    // Changes with each new program (never reused, unlike the GL ids): a location found for a stamp stays valid
    private static long NextProgramStamp;
    // The outputs of the fragment shaders: the color, and how much it glows (utils/light2D.glsl)
    private static final String COLOR_OUTPUT = "FragColor";
    private static final String GLOW_OUTPUT = "mlGlowColor";
    private static final int GLOW_LOCATION = 1;
    private long programStamp;
    // The current program has an active sampler uniform
    private boolean samplesTextures;
    private boolean writesGlow;
    // The active vertex attributes of the current program (empty before the first one)
    private List<ShaderAttribute> attributes = Collections.emptyList();

    // These belong to the current program: emptied with each new program
    // Values sent, by location, to skip those unchanged
    private ShaderValue[] lastValues = new ShaderValue[16];
    // Uniform locations never change for a linked program
    private final HashMap<String, Integer> uniformLocations = new HashMap<>();
    // Uniforms already reported missing
    private final Set<String> missingUniforms = new HashSet<>();

    // Created by its ShaderData (createGLElement); package-private: FallbackShader is the only subclass
    Shader(ShaderData data) {
        this.data = data;
        addResourceDependency(data);
    }

    public ShaderData getData() {
        return data;
    }

    public boolean isDimension2DShader() {
        return data.isDimension2DShader();
    }

    // ---- Build, in steps ----

    // The sources and their version taken at the start: never a stage of a version with a stage of another
    private static final class Build {
        static final int VERTEX = 0, FRAGMENT = 1, GEOMETRY = 2, LINK = 3;

        final String vertex, fragment, geometry;
        // Files of the #line ids of each source, to translate the compiler log
        final List<String> vertexFiles, fragmentFiles, geometryFiles;
        final int version;
        int stage = VERTEX;
        int vertexId = -1, fragmentId = -1, geometryId = -1;

        Build(ShaderData data) {
            vertex = data.getVertexSource();
            fragment = data.getFragmentSource();
            geometry = data.getGeometrySource();
            version = data.getVersion();
            vertexFiles = data.getStageFiles(0);
            fragmentFiles = data.getStageFiles(1);
            geometryFiles = data.getStageFiles(2);
        }

        void delete() {
            vertexId = deleteStage(vertexId);
            fragmentId = deleteStage(fragmentId);
            geometryId = deleteStage(geometryId);
        }

        private static int deleteStage(int id) {
            if (id != -1)
                glDeleteShader(id);
            return -1;
        }
    }

    /**
     * One step of the build: the compilation of a stage, then the link. The data changed since the start: started
     * again with its new sources. A source that does not compile or link throws a ResourceException, the build deleted.
     * @return the linked program, -1 while not done
     */
    private int buildStep() {
        if (build != null && build.version != data.getVersion() && data.isLoaded()) {
            build.delete();
            build = null;
        }

        if (build == null)
            build = new Build(data);

        try {
            switch (build.stage) {
                case Build.VERTEX:
                    build.vertexId = compile(GL_VERTEX_SHADER, "Vertex", build.vertex, build.vertexFiles);
                    build.stage = Build.FRAGMENT;
                    return -1;
                case Build.FRAGMENT:
                    build.fragmentId = compile(GL_FRAGMENT_SHADER, "Fragment", build.fragment, build.fragmentFiles);
                    build.stage = build.geometry != null ? Build.GEOMETRY : Build.LINK;
                    return -1;
                case Build.GEOMETRY:
                    build.geometryId = compile(GL_GEOMETRY_SHADER, "Geometry", build.geometry, build.geometryFiles);
                    build.stage = Build.LINK;
                    return -1;
                default:
                    return link();
            }
        } catch (ResourceException e) {
            build.delete();
            build = null;
            throw e;
        }
    }

    private int compile(int type, String name, String source, List<String> files) {
        if (source == null)
            throw new ResourceException(name + " source missing");

        int id = glCreateShader(type);
        Logger.CheckOpenGLError("Create " + name + " shader of " + getName() + " (id : " + id + ")");

        glShaderSource(id, source);
        glCompileShader(id);
        Logger.CheckOpenGLError("Compile " + name + " shader of " + getName() + " (id : " + id + ")");

        if (glGetShaderi(id, GL_COMPILE_STATUS) == GL_FALSE) {
            String log = ShaderPreprocessor.translateLog(glGetShaderInfoLog(id).trim(), files);
            glDeleteShader(id);
            throw new ResourceException(name + " shader does not compile:\n\t" + log);
        }

        return id;
    }

    private int link() {
        int id = GenDeleteResources.GenProgram();
        Logger.CheckOpenGLError("Create program of " + getName() + " (id : " + id + ")");

        glAttachShader(id, build.vertexId);
        if (build.geometryId != -1)
            glAttachShader(id, build.geometryId);
        glAttachShader(id, build.fragmentId);
        // The color, then its glow (utils/light2D.glsl), for the shaders that give no location themselves
        glBindFragDataLocation(id, 0, COLOR_OUTPUT);
        glBindFragDataLocation(id, GLOW_LOCATION, GLOW_OUTPUT);
        glLinkProgram(id);
        Logger.CheckOpenGLError("Link program of " + getName() + " (id : " + id + ")");

        // Once linked, the program keeps what it needs
        build.delete();

        if (glGetProgrami(id, GL_LINK_STATUS) == GL_FALSE) {
            String log = glGetProgramInfoLog(id);
            GenDeleteResources.DeleteProgram(id);
            throw new ResourceException("program does not link:\n\t" + log.trim());
        }

        return id;
    }

    // The new program replaces the current one: what was sent to the previous one is not in it
    private void setProgram(int newProgram, int version) {
        deleteProgram();
        program = newProgram;
        programVersion = version;
        programStamp = ++NextProgramStamp;
        samplesTextures = ReadsTextures(newProgram);
        writesGlow = glGetFragDataLocation(newProgram, GLOW_OUTPUT) == GLOW_LOCATION;
        attributes = ReadAttributes(newProgram);
        SetSamplerUnits(newProgram, data.getSamplers());
        build = null;
        afterLink();
    }

    // Called once a new program is in use (first load, hot reload)
    protected void afterLink() {}

    // The units of the samplers of its entry, sent once: the program stays in use
    private static void SetSamplerUnits(int program, Map<String, Integer> samplers) {
        if (samplers.isEmpty())
            return;
        GLContext.currentState().useProgram(program);
        for (Map.Entry<String, Integer> sampler : samplers.entrySet()) {
            int location = glGetUniformLocation(program, sampler.getKey());
            if (location >= 0)
                glUniform1i(location, sampler.getValue());
        }
        Logger.CheckOpenGLError("Set the sampler units of a program");
    }

    // An active uniform of the program is a sampler (read when the program is linked)
    private static boolean ReadsTextures(int program) {
        int count = glGetProgrami(program, GL_ACTIVE_UNIFORMS);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer size = stack.mallocInt(1);
            IntBuffer type = stack.mallocInt(1);
            for (int i = 0; i < count; ++i) {
                glGetActiveUniform(program, i, size, type);
                if (IsSamplerType(type.get(0)))
                    return true;
            }
        }

        return false;
    }

    // The active vertex attributes of a linked program
    private static List<ShaderAttribute> ReadAttributes(int program) {
        int count = glGetProgrami(program, GL_ACTIVE_ATTRIBUTES);
        List<ShaderAttribute> read = new ArrayList<>(count);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer size = stack.mallocInt(1);
            IntBuffer type = stack.mallocInt(1);
            for (int i = 0; i < count; ++i) {
                String name = glGetActiveAttrib(program, i, size, type);
                read.add(new ShaderAttribute(name, glGetAttribLocation(program, name), type.get(0)));
            }
        }

        return Collections.unmodifiableList(read);
    }

    /**
     * The active vertex attributes of the current program (empty before it is linked; a new list with each new
     * program): checked against the format of a batch program (BatchFormat.check).
     */
    public List<ShaderAttribute> attributes() {
        return attributes;
    }

    // The GL types of the samplers (1D to cube arrays, shadow, integer, rectangle, buffer, multisample)
    static boolean IsSamplerType(int type) {
        return (type >= 0x8B5D && type <= 0x8B64) || (type >= 0x8DC0 && type <= 0x8DC5)
                || (type >= 0x8DC9 && type <= 0x8DD8) || (type >= 0x900C && type <= 0x900F)
                || (type >= 0x9108 && type <= 0x910D);
    }

    /**
     * The current program reads a texture (it has an active sampler uniform): known once linked, false before. A
     * batched draw binds the texture of its material for such a program, the white texture otherwise.
     */
    public boolean samplesTextures() {
        return samplesTextures;
    }

    /**
     * The current program writes how much its draw glows besides its color (utils/light2D.glsl): known once linked,
     * false before.
     */
    public boolean writesGlow() {
        return writesGlow;
    }

    private void deleteProgram() {
        if (program != -1) {
            // No context considers it bound anymore once deleted (its id can be reused)
            GenDeleteResources.DeleteProgram(program);
            Logger.CheckOpenGLError("Delete program of " + getName() + " (id : " + program + ")");
            program = -1;
        }

        Arrays.fill(lastValues, null);
        uniformLocations.clear();
        missingUniforms.clear();
    }

    @Override
    public boolean load(int remainingMilliseconds) {
        int built = buildStep();
        if (built == -1)
            return false;

        setProgram(built, build.version);
        return true;
    }

    // Its data was reloaded: built again by GLResources, the current program is used meanwhile
    private void checkVersion() {
        int version = data.getVersion();
        if (version != programVersion && version != rejectedVersion && data.isLoaded())
            requestReload();
    }

    @Override
    protected boolean reload(int remainingMilliseconds) {
        // Nothing being built, and the data being read again in place: the current program stays until it is loaded
        if (build == null) {
            int version = data.getVersion();
            if (!data.isLoaded() || version == programVersion || version == rejectedVersion)
                return true;
        }

        int built;
        try {
            built = buildStep();
        } catch (ResourceException e) {
            // The version that failed: buildStep starts again on the current version when the data changed
            rejectedVersion = data.getVersion();
            throw e;
        }

        if (built == -1)
            return false;

        setProgram(built, build.version);
        return true;
    }

    @Override
    public void unload(int remainingMilliseconds) {
        if (build != null) {
            build.delete();
            build = null;
        }

        deleteProgram();
        rejectedVersion = -1;
    }

    // ---- Use ----

    public void use() {
        checkVersion();

        if (!GLContext.currentState().useProgram(program))
            return;

        Engine.current().stats().countProgramBind();

        if (Logger.isGLErrorCheck())
            Logger.CheckOpenGLError("Use program of " + getName() + " (id : " + program + ")");
    }

    public void use(String message) {
        GLContext.currentState().useProgram(program);
        Logger.CheckOpenGLError(message);
    }

    /**
     * Identifies the current program: changes with each new program (first load, hot reload). The locations read
     * with one stamp are valid as long as the stamp does not change.
     */
    public long programStamp() {
        return programStamp;
    }

    // Location of the uniform in the current program, -1 when absent (or no program)
    public int location(String valueName) {
        if (program == -1)
            return -1;

        Integer location = uniformLocations.get(valueName);
        if (location == null) {
            location = glGetUniformLocation(program, valueName);
            uniformLocations.put(valueName, location);
        }

        return location;
    }

    public int getShaderId() {
        return program;
    }

    // False for the fallback: it has none of the uniforms of the shaders it replaces
    protected boolean reportsMissingUniforms() {
        return true;
    }

    // A uniform of a value not found in the current program (removed by the GLSL compiler when unused): reported once
    public void reportMissingUniform(String name) {
        if (reportsMissingUniforms() && missingUniforms.add(name))
            Logger.Error(Logger.CATEGORY_SHADERS, "Uniform " + name + " not found in shader " + getName()
                    + " (unused or absent), its values are ignored");
    }

    /**
     * Send the value to the uniform of its name in the current program, found by name (once per program): a value
     * sent at each draw rather keeps its location (location, sendValue). Reported once when absent.
     */
    public void sendValueToShader(ShaderValue value) {
        int link = location(value.getName());
        if (link == -1) {
            reportMissingUniform(value.getName());
            return;
        }

        sendValue(link, value);
    }

    /**
     * Send the value to the uniform at this location of the current program (location, valid for programStamp),
     * skipped when it is the last value sent there. Only this program gets it: a new one (hot reload, fallback) has
     * none of the values sent before, so a renderer keeps its values and sends them at each draw.
     */
    public void sendValue(int link, ShaderValue value) {
        if (link < 0)
            return;

        if (link >= lastValues.length)
            lastValues = Arrays.copyOf(lastValues, Math.max(link + 1, lastValues.length * 2));

        ShaderValue lastValue = lastValues[link];
        if (value.hasSameValue(lastValue) && !value.shouldForceUpdate())
            return;

        value.resetForceUpdate();

        // Remember the sent value, in place when possible to avoid allocating
        if (lastValue == null || !lastValue.copyValueFrom(value))
            lastValues[link] = value.copy();

        use();
        Engine.current().stats().countUniformUpload();

        if (value.getType() == Float.class) {
            glUniform1f(link, value.getFloat());
        } else if (value.getType() == Vector2f.class) {
            Vector2f v = value.getObjectTyped(Vector2f.class);
            glUniform2f(link, v.x, v.y);
        } else if (value.getType() == Vector2i.class) {
            Vector2i v = value.getObjectTyped(Vector2i.class);
            glUniform2i(link, v.x, v.y);
        } else if (value.getType() == Vector3f.class) {
            Vector3f v = value.getObjectTyped(Vector3f.class);
            glUniform3f(link, v.x, v.y, v.z);
        } else if (value.getType() == Vector4f.class) {
            Vector4f v = value.getObjectTyped(Vector4f.class);
            glUniform4f(link, v.x, v.y, v.z, v.w);
        } else if (value.getType() == Color4f.class) {
            glUniform1i(link, value.getObjectTyped(Color4f.class).toIntRGBA());
        } else if (value.getType() == Matrix4f.class) {
            // On the stack of the thread: two engines that draw on two threads never share the buffer
            try (MemoryStack stack = MemoryStack.stackPush()) {
                FloatBuffer matrix = stack.mallocFloat(16);
                value.getObjectTyped(Matrix4f.class).get(matrix);
                glUniformMatrix4fv(link, false, matrix);
            }
        } else if (value.getType() == Integer.class || value.getType() == Boolean.class) {
            Integer v = value.getObjectTyped(Integer.class);
            glUniform1i(link, v);
        } else {
            Logger.Error(Logger.CATEGORY_SHADERS, "Unknown shader value type " + value.getType() + " in shader " + getName());
        }
    }
}
