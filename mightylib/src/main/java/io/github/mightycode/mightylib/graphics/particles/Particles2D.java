package io.github.mightycode.mightylib.graphics.particles;

import io.github.mightycode.mightylib.graphics.particles.internal.ParticleSystems;
import io.github.mightycode.mightylib.graphics.particles.internal.ParticlesAccess;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.BatchFormats;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.ViewCullBounds;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.IView;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.utils.DrawFraction;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.main.utils.IClock;
import io.github.mightycode.mightylib.main.utils.IUpdatableDisplayable;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import io.github.mightycode.mightylib.physics.arcade.IArcadeGrid;
import io.github.mightycode.mightylib.random.internal.EngineRandom;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectData;
import io.github.mightycode.mightylib.scenes.camera.Camera;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.internal.Durations;

import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.function.Consumer;

import static io.github.mightycode.mightylib.graphics.particles.ParticleBuffer.*;

/**
 * The living particles of a world of entities ({@code EntityWorld.particles()}) or of a scene, which then makes its
 * own, updates it at each tick and draws it at each frame. An effect is played at once ({@link #burst}) or by an
 * emitter that lasts ({@link #stream}); the particles are simulated on the processor, one step per tick, and drawn
 * between their two last states. Main thread of the engine.
 */
public final class Particles2D implements IUpdatableDisplayable {
    // An empty group of particles gives its arrays back after so many seconds
    private static final float RECYCLE_AFTER = 1f;
    // The step of a warm-up without engine
    private static final float DEFAULT_STEP = 1 / 60f;
    // Part of a particle under which the last one of a duration misses only by the rounding of the sums of its ticks
    private static final float BIRTH_ROUNDING = 1e-3f;
    private static final boolean BIG_ENDIAN = ByteOrder.nativeOrder() == ByteOrder.BIG_ENDIAN;
    // A particle crosses so many cells of the grid in a step at most: faster, it may cross a wall
    private static final int MAX_CELLS_PER_STEP = 256;
    // A particle that touches the grid is placed at 1/64 of its last move from what it touched
    private static final int CONTACT_HALVES = 6;
    private static final float TURN = (float) (2 * Math.PI);
    // Births per second above which no group is large enough, whatever the lifetime
    private static final float MOST_PER_SECOND = 1e6f;

    private final GameTime time;
    // Those of the engine, null without engine or out of its main thread
    private final ParticleSystems systems;
    private String name;
    private boolean listed;
    private IClock clock;
    private double updatedAt = Double.NaN;
    private final DrawFraction drawFraction = new DrawFraction();
    private Random random = EngineRandom.Effects();

    private final Map<ParticleEffectData, EffectState> effects = new IdentityHashMap<>();
    private final List<EffectState> effectList = new ArrayList<>();
    // In the order of their creation, and in the order they are drawn
    private final List<ParticlePool> pools = new ArrayList<>();
    private final List<ParticlePool> drawOrder = new ArrayList<>();
    private final List<ParticlePool> freePools = new ArrayList<>();
    private final List<ParticleStream> streams = new ArrayList<>();
    // The last one given
    private int streamNumber;
    private final List<ParticleStream> freeStreams = new ArrayList<>();
    // Changes when a pool leaves: what was found before is looked for again
    private int poolGeneration;

    private final EmissionPoint point = new EmissionPoint();
    private final float[] color = new float[4];
    private final int[] box = new int[4];
    private IArcadeGrid grid;
    private float pixelsPerUnit = 1f;
    private long refused;
    private long simulationNanos;
    // A shape or a behavior of the game runs: it cannot change what is being simulated
    private boolean inCallback;

    // The drawing: the camera asked (null: the 2D camera of the view drawn), then what a pass of draws keeps
    private Camera camera;
    private final ViewCullBounds bounds = new ViewCullBounds();
    private DrawBatch2D drawBatch;
    private Camera drawCamera;
    private float drawAt;
    private int drawCursor;
    private int drawToLayer;
    private int lastFromLayer = Integer.MAX_VALUE;
    private int drawn;
    // For the tests: told each group a pass reaches, in its order, drawn or not (nothing is without window)
    Consumer<ParticlePool> drawProbe;

    static {
        ParticlesAccess.setParticles(new ParticlesAccess.IParticlesAccess() {
            @Override
            public void visitGroups(Particles2D particles, ParticlesAccess.IGroupVisitor visitor) {
                particles.visitGroups(visitor);
            }

            @Override
            public ParticleStream stream(Particles2D particles, ParticleEffectData effect, float x, float y,
                                         ParticleOptions options, float rate, float timeScale, float fillWidth,
                                         float fillHeight) {
                return particles.stream(effect, x, y, options, rate, timeScale, fillWidth, fillHeight);
            }

            @Override
            public void wake(ParticleStream stream, double absence) {
                stream.particles.wake(stream, absence);
            }
        });
    }

    /** {@link #Particles2D(String)} named {@code particles}. */
    public Particles2D() {
        this("particles");
    }

    /**
     * Particles that follow the time of the game of the engine of the current thread ({@link #setClock} for another
     * clock); without engine (tests), they have no clock and are updated by {@link #update(float)}.
     *
     * @param name what the command {@code particles} calls them, followed by #2, #3... when already taken
     */
    public Particles2D(String name) {
        Objects.requireNonNull(name, "name");
        Engine engine = Engine.currentOrNull();
        time = engine != null ? engine.time() : null;
        clock = engine != null ? engine.time().game() : null;
        systems = engine != null && engine.mainThread().isCurrent() ? ParticleSystems.of(engine) : null;
        this.name = name;
        list();
    }

    /** What the command {@code particles} calls these particles. */
    public String name() {
        return name;
    }

    // Listed for the command particles until unloaded, again once they play an effect
    private void list() {
        if (systems == null || listed)
            return;
        listed = true;
        name = systems.register(this, name);
    }

    /** The clock followed by {@link #update()}; {@code null} without engine. */
    public IClock clock() {
        return clock;
    }

    /**
     * Gives these particles their own clock: a child of the time of the game to pause or slow them down alone, the
     * real time for those of a menu.
     *
     * @return these particles
     */
    public Particles2D setClock(IClock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
        updatedAt = Double.NaN;
        drawFraction.reset();
        return this;
    }

    /**
     * The generator every random value of the particles is drawn from: one with a seed gives the same particles at
     * each run. By default the stream {@code effects()} of the engine of their creation ({@code Engine.random()}),
     * shared with the other effects.
     *
     * @return these particles
     */
    public Particles2D setRandom(Random random) {
        this.random = Objects.requireNonNull(random, "random");
        return this;
    }

    /**
     * The grid the particles of the emitters that collide read (the one of the physics of the game), at each step:
     * the center of a particle is stopped by a solid cell, by the boxes of a cell that has some, and by the top of
     * a one-way cell when it falls onto it. Neither the bodies nor the moving platforms stop a particle.
     *
     * @param grid          {@code null} for none: no particle collides
     * @param pixelsPerUnit how many pixels of the grid make one unit of the world
     * @return these particles
     * @throws IllegalArgumentException when {@code pixelsPerUnit} is not above 0 or not finite
     */
    public Particles2D setGrid(IArcadeGrid grid, float pixelsPerUnit) {
        if (!(pixelsPerUnit > 0) || Float.isInfinite(pixelsPerUnit))
            throw new IllegalArgumentException("pixels per unit above 0 expected, got " + pixelsPerUnit);
        this.grid = grid;
        this.pixelsPerUnit = pixelsPerUnit;
        return this;
    }

    /** {@code null} without grid. */
    public IArcadeGrid grid() {
        return grid;
    }

    /** How many pixels of the {@link #grid()} make one unit of the world. */
    public float pixelsPerUnit() {
        return pixelsPerUnit;
    }

    /**
     * Where the frame drawn now is between the start of the last update (0) and its end (1): the particles are
     * drawn there between their two last states.
     */
    public float drawFraction() {
        return drawFraction.get(time, clock);
    }

    // ---- Playing an effect ----

    /** {@link #burst(ParticleEffectData, float, float, ParticleOptions)} without options. */
    public void burst(ParticleEffectData effect, float x, float y) {
        burst(effect, x, y, ParticleOptions.NONE);
    }

    /**
     * Plays an effect once at a point of the world: the bursts of its emitters are born at once, and its emitters
     * that have a rate and a duration emit there until it ends. Everything is checked before a particle is born.
     *
     * @throws IllegalArgumentException when the effect is not loaded, when the position is not finite, when an
     *                                  emitter emits without end (an effect for {@link #stream}), or when an
     *                                  emitter is placed in a frame and the options give none, or when no
     *                                  emitter has the clip or the region of the options
     */
    public void burst(ParticleEffectData effect, float x, float y, ParticleOptions options) {
        EffectState state = check(effect, x, y, options, false);
        EmitterState[] emitters = state.emitters;
        for (int i = 0; i < emitters.length; ++i) {
            if (state.effect.isFollowUp(i))
                continue;
            EmitterState emitter = emitters[i];
            int count = burstOf(emitter.emitter, options);
            if (count == 0)
                continue;
            ParticlePool pool = sharedPool(emitter, options.layer(), options.depth(), Frame(emitter, options), null);
            for (int k = 0; k < count; ++k)
                born(pool, 0, x, y, options, 0, 0);
        }
        if (!state.hasTimedEmitter)
            return;

        // Its emitters that last: a stream it never sees, closed by itself
        ParticleStream stream = freeStreams.isEmpty() ? new ParticleStream(this, 0)
                : freeStreams.remove(freeStreams.size() - 1);
        stream.ofBurst = true;
        stream.closed = false;
        stream.effect = state;
        stream.options.copy(options);
        stream.place(x, y);
        stream.generation = -1;
        resolve(stream);
        for (int i = 0; i < stream.runCount; ++i) {
            stream.runs[i].untilBirth = 0;
            stream.runs[i].elapsed = 0;
            stream.runs[i].local = null;
        }
        stream.emitting = true;
        streams.add(stream);
    }

    /** {@link #stream(ParticleEffectData, float, float, ParticleOptions)} without options. */
    public ParticleStream stream(ParticleEffectData effect, float x, float y) {
        return stream(effect, x, y, ParticleOptions.NONE);
    }

    /**
     * Starts an emitter that lasts at a point of the world, which the game then moves, stops and closes: the bursts
     * of the emitters of the effect are born at once, those that have a rate emit until stopped (or for their
     * duration), after their warm-up. The options are copied. Everything is checked before a particle is born.
     *
     * @throws IllegalArgumentException when the effect is not loaded, when the position is not finite, or when an
     *                                  emitter is placed in a frame and the options give none, or when no
     *                                  emitter has the clip or the region of the options
     */
    public ParticleStream stream(ParticleEffectData effect, float x, float y, ParticleOptions options) {
        return stream(effect, x, y, options, 1f, 1f, -1, -1);
    }

    // At these scales of the rates and of the time, and over this area unless its width is below 0, from its warm-up on
    private ParticleStream stream(ParticleEffectData effect, float x, float y, ParticleOptions options, float rate,
                                  float timeScale, float fillWidth, float fillHeight) {
        EffectState state = check(effect, x, y, options, true);
        ParticleStream stream = new ParticleStream(this, nextStreamNumber());
        stream.setRate(rate);
        stream.setTimeScale(timeScale);
        stream.effect = state;
        stream.options.copy(options);
        if (fillWidth >= 0)
            stream.setFill(fillWidth, fillHeight);
        stream.place(x, y);
        resolve(stream);
        streams.add(stream);
        start(stream, true);
        return stream;
    }

    // Never 0, the one of the bursts
    private int nextStreamNumber() {
        if (++streamNumber == 0)
            ++streamNumber;
        return streamNumber;
    }

    private EffectState check(ParticleEffectData effect, float x, float y, ParticleOptions options,
                              boolean continuous) {
        refuseInCallback();
        Objects.requireNonNull(effect, "effect");
        Objects.requireNonNull(options, "options");
        if (!Float.isFinite(x) || !Float.isFinite(y))
            throw new IllegalArgumentException("a finite position expected, got " + x + ", " + y);
        if (effect.hasFailed())
            throw new IllegalArgumentException("the particle effect '" + effect.getDataName() + "' failed to load");
        if (effect.effect() == null)
            throw new IllegalArgumentException("the particle effect '" + effect.getDataName() + "' is not loaded");
        EffectState state = effectState(effect);
        if (!continuous && state.endless != null)
            throw new IllegalArgumentException("the emitter " + state.endless + " of the particle effect '"
                    + effect.getDataName() + "' emits without end: play it with stream, or give it a duration");
        if (state.hasFrameSpace && options.frame() == null)
            throw new IllegalArgumentException("the particle effect '" + effect.getDataName() + "' places particles "
                    + "in a frame: give one with the options");
        checkImage(state, options);
        return state;
    }

    // The clip or the region of the options is one of an emitter at least: a name badly written is not silent
    private static void checkImage(EffectState state, ParticleOptions options) {
        if (options.clip() == null && options.region() < 0)
            return;
        boolean clip = options.clip() == null;
        boolean region = options.region() < 0;
        for (int i = 0; i < state.emitters.length; ++i) {
            if (state.effect.isFollowUp(i))
                continue;
            clip = clip || state.emitters[i].canPlay(options.clip());
            region = region || options.region() < state.emitters[i].image.regionCount();
        }
        if (!clip)
            throw new IllegalArgumentException("no emitter of the particle effect '" + state.data.getDataName()
                    + "' has a set of animations with the clip '" + options.clip() + "'");
        if (!region)
            throw new IllegalArgumentException("no emitter of the particle effect '" + state.data.getDataName()
                    + "' has a region " + options.region());
    }

    // A shape or a behavior is called in the middle of a birth or of a step
    private void refuseInCallback() {
        if (inCallback)
            throw new IllegalStateException("called from a shape or a behavior of the particles: it only changes the "
                    + "particles it receives");
    }

    private static ParticleFrame2D Frame(EmitterState emitter, ParticleOptions options) {
        return emitter.emitter.space() == EParticleSpace.FRAME ? options.frame() : null;
    }

    // ---- Effects and their versions ----

    private EffectState effectState(ParticleEffectData data) {
        EffectState state = effects.get(data);
        if (state == null) {
            list();
            state = new EffectState(data);
            effects.put(data, state);
            effectList.add(state);
            state.version = data.getVersion();
            describe(state, data.effect());
        } else if (state.version != data.getVersion()) {
            state.version = data.getVersion();
            // Unloaded meanwhile: the particles alive keep the effect they were born from
            if (data.effect() != null && data.effect() != state.effect)
                describe(state, data.effect());
        }
        return state;
    }

    // Reads an effect, or its new version: the emitters kept by name keep their particles, the others lose them
    private void describe(EffectState state, ParticleEffect effect) {
        EmitterState[] old = state.emitters;
        EmitterState[] emitters = new EmitterState[effect.emitterCount()];
        state.hasFrameSpace = false;
        state.endless = null;
        state.hasTimedEmitter = false;
        state.overflowTold = false;
        for (int i = 0; i < emitters.length; ++i) {
            String name = effect.name(i);
            ParticleEmitter emitter = effect.emitter(i);
            EmitterState kept = null;
            for (int j = 0; old != null && j < old.length; ++j) {
                if (old[j] != null && old[j].name.equals(name)) {
                    kept = old[j];
                    old[j] = null;
                }
            }
            if (kept == null) {
                kept = new EmitterState(state);
                kept.describe(name, i, emitter, effect.imageOf(i));
            } else {
                int places = kept.places();
                int capacity = kept.emitter.capacity();
                kept.describe(name, i, emitter, effect.imageOf(i));
                if (kept.places() != places || emitter.capacity() != capacity)
                    resize(kept, capacity);
                for (int j = 0; j < pools.size(); ++j) {
                    ParticlePool pool = pools.get(j);
                    if (pool.state != kept)
                        continue;
                    reorder(pool, pool.baseLayer, pool.depth);
                    // A constant color is computed at the birth only: once more with the new one
                    pool.buffer.tinted = true;
                }
            }
            emitters[i] = kept;
            state.hasFrameSpace |= emitter.space() == EParticleSpace.FRAME;
            if (!effect.isFollowUp(i) && emitter.rate() > 0) {
                if (emitter.duration() == Float.POSITIVE_INFINITY)
                    state.endless = name;
                else
                    state.hasTimedEmitter = true;
            }
        }
        state.effect = effect;
        state.emitters = emitters;
        ++state.generation;
        // What was found before names emitters that may be gone
        ++poolGeneration;
        for (int j = 0; old != null && j < old.length; ++j) {
            if (old[j] != null)
                drop(old[j]);
        }
        for (EmitterState emitter : emitters)
            emitter.readImages();
    }

    // The capacity of an emitter changed: its groups take the new one, but those that grew beyond the old one
    private void resize(EmitterState emitter, int oldCapacity) {
        emitter.free.clear();
        int capacity = emitter.emitter.capacity();
        for (int i = 0; i < pools.size(); ++i) {
            ParticlePool pool = pools.get(i);
            if (pool.state == emitter)
                resize(pool, pool.capacity > oldCapacity ? Math.max(capacity, pool.capacity) : capacity);
        }
    }

    // The particles of a group move to arrays for this many, the oldest left out
    private static void resize(ParticlePool pool, int capacity) {
        ParticleBuffer from = pool.buffer;
        ParticleBuffer to = new ParticleBuffer(pool.state.places(capacity));
        int kept = Math.min(from.end - from.first, capacity);
        int start = from.end - kept;
        System.arraycopy(from.data, start * FLOATS, to.data, 0, kept * FLOATS);
        System.arraycopy(from.meta, start * INTS, to.meta, 0, kept * INTS);
        System.arraycopy(from.instances, start * INSTANCE_WORDS, to.instances, 0, kept * INSTANCE_WORDS);
        to.end = kept;
        to.tinted = from.tinted;
        pool.buffer = to;
        pool.capacity = capacity;
    }

    // A full group takes a larger capacity for a particle born over an area; false when it cannot: at the largest, or
    // its particles never end and would fill any
    private boolean grow(ParticlePool pool) {
        if (pool.state.emitter.lifetime() == null)
            return false;
        if (pool.capacity >= ParticlePool.LARGEST) {
            tellOverflow(pool);
            return false;
        }
        resize(pool, Math.min(ParticlePool.LARGEST, Integer.highestOneBit(pool.capacity) << 1));
        return true;
    }

    // Once per version of an effect: its areas need more particles than a group can hold
    private void tellOverflow(ParticlePool pool) {
        EmitterState state = pool.state;
        if (state.effect.overflowTold)
            return;
        state.effect.overflowTold = true;
        double needed = 0;
        for (int i = 0; i < streams.size(); ++i) {
            ParticleStream stream = streams.get(i);
            ParticleOptions options = stream.options;
            // Those of a sleeping entity ask for nothing
            if (!stream.emitting || stream.effect != state.effect || !options.fills()
                    || state.effect.effect.isFollowUp(state.index)
                    || (pool.owner != null ? stream != pool.owner : options.layer() != pool.baseLayer
                    || options.depth() != pool.depth || Frame(state, options) != pool.frame))
                continue;
            ParticleEmitter emitter = state.emitter;
            needed += ((double) emitter.rate() * stream.rate() * Math.min(emitter.lifetime().max(), emitter.duration())
                    + emitter.burst().max()) * options.area();
        }
        Logger.Warn(Logger.CATEGORY_RESOURCES, "The emitter " + state.name + " of the particle effect '"
                + state.effect.data.getDataName() + "' fills areas that need "
                + (needed > pool.capacity ? "about " + Math.round(needed) + " particles at once, more than the "
                : "more particles at once than the ") + pool.capacity + " of a group: they are less dense than asked; "
                + "a lower rate, burst or lifetime, or smaller areas");
    }

    // An emitter left its effect: its particles leave with it
    private void drop(EmitterState emitter) {
        for (int i = pools.size() - 1; i >= 0; --i) {
            if (pools.get(i).state == emitter)
                removePool(i);
        }
        emitter.free.clear();
        releaseDrawData(emitter);
    }

    // The emitters of the effect of a stream, by index, looked for again when the effect changed
    private void resolve(ParticleStream stream) {
        EffectState effect = stream.effect;
        if (stream.generation == effect.generation)
            return;
        EmitterState[] emitters = effect.emitters;
        ParticleStream.Run[] old = stream.runs;
        int oldCount = stream.runCount;
        ParticleStream.Run[] runs = old;
        boolean fresh = stream.generation < 0;
        if (fresh) {
            // A stream reused by a burst: its runs are reused too
            if (runs.length < emitters.length) {
                runs = new ParticleStream.Run[emitters.length];
                System.arraycopy(old, 0, runs, 0, old.length);
            }
            for (int i = 0; i < emitters.length; ++i) {
                if (runs[i] == null)
                    runs[i] = new ParticleStream.Run();
                runs[i].state = emitters[i];
            }
        } else {
            runs = new ParticleStream.Run[emitters.length];
            for (int i = 0; i < emitters.length; ++i) {
                for (int j = 0; j < oldCount; ++j) {
                    if (old[j] != null && old[j].state == emitters[i]) {
                        runs[i] = old[j];
                        old[j] = null;
                    }
                }
                if (runs[i] == null) {
                    runs[i] = new ParticleStream.Run();
                    runs[i].state = emitters[i];
                }
            }
        }
        stream.runs = runs;
        stream.runCount = emitters.length;
        stream.generation = effect.generation;
    }

    // ---- Pools ----

    // Paced: the stream whose speed its particles go at, null at the speed of the others
    private ParticlePool sharedPool(EmitterState emitter, int baseLayer, float depth, ParticleFrame2D frame,
                                    ParticleStream paced) {
        ParticlePool last = emitter.lastPool;
        if (last != null && last.baseLayer == baseLayer && last.depth == depth && last.frame == frame
                && last.paced == paced)
            return last;
        List<ParticlePool> shared = emitter.pools;
        for (int i = 0; i < shared.size(); ++i) {
            ParticlePool pool = shared.get(i);
            if (pool.baseLayer == baseLayer && pool.depth == depth && pool.frame == frame && pool.paced == paced) {
                emitter.lastPool = pool;
                return pool;
            }
        }
        ParticlePool pool = newPool(emitter, baseLayer, depth, frame, null);
        pool.paced = paced;
        shared.add(pool);
        emitter.lastPool = pool;
        return pool;
    }

    // The pool of the particles of this emitter that follow a stream
    private ParticlePool localPool(ParticleStream stream, EmitterState emitter) {
        // Asked by a follow-up too, before the stream has seen a new version of its effect
        resolve(stream);
        ParticleStream.Run run = stream.runs[emitter.index];
        if (run.local == null)
            run.local = newPool(emitter, stream.options.layer(), stream.options.depth(), null, stream);
        return run.local;
    }

    private ParticlePool newPool(EmitterState emitter, int baseLayer, float depth, ParticleFrame2D frame,
                                 ParticleStream owner) {
        ParticlePool pool = freePools.isEmpty() ? new ParticlePool() : freePools.remove(freePools.size() - 1);
        pool.state = emitter;
        pool.capacity = emitter.emitter.capacity();
        pool.buffer = emitter.free.isEmpty() ? new ParticleBuffer(emitter.places())
                : emitter.free.remove(emitter.free.size() - 1);
        pool.baseLayer = baseLayer;
        pool.layer = baseLayer + emitter.emitter.layer();
        pool.depth = depth;
        pool.frame = frame;
        pool.owner = owner;
        pool.then = null;
        pool.peak = 0;
        pool.refused = 0;
        pool.emptyFor = 0;
        pool.frameJumps = 0;
        pool.readOffset(false);
        pool.resetBounds();
        pool.listed = true;
        pools.add(pool);
        ++emitter.poolCount;
        insertInDrawOrder(pool);
        return pool;
    }

    // A pool goes to another place of the drawing order: its stream or its emitter changed layer or depth
    private void reorder(ParticlePool pool, int baseLayer, float depth) {
        int layer = baseLayer + pool.state.emitter.layer();
        pool.baseLayer = baseLayer;
        if (pool.layer == layer && pool.depth == depth)
            return;
        drawOrder.remove(pool);
        pool.layer = layer;
        pool.depth = depth;
        insertInDrawOrder(pool);
    }

    // After the pools of the same layer and depth: the newest drawn last
    private void insertInDrawOrder(ParticlePool pool) {
        int low = 0;
        int high = drawOrder.size();
        while (low < high) {
            int middle = (low + high) >>> 1;
            ParticlePool other = drawOrder.get(middle);
            if (other.layer < pool.layer || (other.layer == pool.layer && other.depth <= pool.depth))
                low = middle + 1;
            else
                high = middle;
        }
        drawOrder.add(low, pool);
    }

    private void removePool(int index) {
        ParticlePool pool = pools.get(index);
        int last = pools.size() - 1;
        pools.set(index, pools.get(last));
        pools.remove(last);
        drawOrder.remove(pool);
        EmitterState emitter = pool.state;
        if (pool.owner == null)
            emitter.pools.remove(pool);
        else {
            // Whatever its index: the stream may not have seen the last version of its effect
            for (int i = 0; i < pool.owner.runCount; ++i) {
                if (pool.owner.runs[i].local == pool)
                    pool.owner.runs[i].local = null;
            }
        }
        emitter.lastPool = null;
        ++poolGeneration;
        if (--emitter.poolCount == 0)
            releaseDrawData(emitter);

        ParticleBuffer buffer = pool.buffer;
        buffer.first = 0;
        buffer.end = 0;
        if (buffer.places() == emitter.places())
            emitter.free.add(buffer);
        pool.buffer = null;
        pool.state = null;
        pool.owner = null;
        pool.paced = null;
        pool.frame = null;
        pool.then = null;
        pool.listed = false;
        freePools.add(pool);
    }

    // ---- Births ----

    // How many particles the burst of an emitter gives birth to
    private int burstOf(ParticleEmitter emitter, ParticleOptions options) {
        if (!options.fills())
            return Math.round(emitter.burst().pick(random));
        if (emitter.burst().max() == 0)
            return 0;
        float count = Math.min(emitter.burst().pick(random) * options.area(), MostAtOnce(emitter));
        // The part of a particle left is a chance: small areas would never have any
        int whole = (int) count;
        return random.nextFloat() < count - whole ? whole + 1 : whole;
    }

    // Over an area: births at once above which no group of this emitter is large enough, one more than it holds
    private static int MostAtOnce(ParticleEmitter emitter) {
        return Math.min(Math.max(ParticlePool.LARGEST, emitter.capacity()), Integer.MAX_VALUE - 1) + 1;
    }

    // Particles born per second, on average
    private static float RateOf(ParticleEmitter emitter, ParticleStream stream) {
        float rate = emitter.rate() * stream.rate();
        return Math.min(stream.options.fills() ? rate * stream.options.area() : rate, MOST_PER_SECOND);
    }

    // How much is emitted between two births, in particles born on average. At each moment a birth has the same
    // chance, whatever came before (a Poisson process): the draw is exponential, of mean 1. Counted in particles and
    // not in seconds, it holds when the rate or the area changes, and gives the same births whatever the tick
    private double untilBirth(ParticleEmitter emitter) {
        return emitter.isRegular() ? 1 : -Math.log(1 - random.nextDouble());
    }

    // What an emitter leaves out of this much to emit: over an area, the births that a group cannot hold are not
    // worth drawing (the margin is well above what chance adds or removes)
    private static double LeftOut(double emitted, ParticleEmitter emitter, ParticleOptions options) {
        if (!options.fills())
            return 0;
        double most = MostAtOnce(emitter);
        return Math.max(0, emitted - most - 8 * Math.sqrt(most));
    }

    // The place of the first birth in what is emitted now
    private double firstBirth(ParticleStream.Run run, double leftOut) {
        if (leftOut > 0 || run.untilBirth <= 0)
            run.untilBirth = untilBirth(run.state.emitter);
        return leftOut + run.untilBirth;
    }

    // A place for one more particle, -1 when the emitter is full and refuses
    private int place(ParticlePool pool, boolean fills) {
        EmitterState state = pool.state;
        if (state.failed) {
            refuse(pool);
            return -1;
        }
        boolean full = pool.alive() >= pool.capacity;
        if (full && fills)
            full = !grow(pool);
        ParticleBuffer buffer = pool.buffer;
        if (full) {
            if (state.emitter.whenFull() == EWhenFull.REFUSE) {
                refuse(pool);
                return -1;
            }
            // The oldest leaves its place; its arrays are packed once in a while, not at each birth
            buffer.data[buffer.first * FLOATS + AGE] = ENDED;
            ++buffer.first;
        }
        if (buffer.end == buffer.places())
            pack(buffer);
        pool.emptyFor = 0;
        int index = buffer.end++;
        if (buffer.end - buffer.first > pool.peak)
            pool.peak = buffer.end - buffer.first;
        return index;
    }

    private void refuse(ParticlePool pool) {
        ++pool.refused;
        ++refused;
        if (systems != null)
            systems.countRefused();
    }

    // A particle of a root emitter, born at a point of the world, of the stream of this number
    private void born(ParticlePool pool, int stream, float worldX, float worldY, ParticleOptions options, float age,
                      float step) {
        int index = place(pool, options.fills());
        if (index < 0)
            return;
        float x = worldX;
        float y = worldY;
        if (pool.owner != null) {
            x = 0;
            y = 0;
        } else if (pool.frame != null) {
            x -= pool.frame.x();
            y -= pool.frame.y();
        }
        pool.buffer.meta[index * INTS + STREAM] = stream;
        EmitterState state = pool.state;
        int region = options.region() < state.image.regionCount() ? options.region() : -1;
        if (!init(pool, index, x, y, options.rotation(), options.scaleX(), options.scaleY(), options.tint(),
                options.velocityX(), options.velocityY(), age, step, -1, -1, region, state.clipIndex(options.clip()),
                options.fillWidth(), options.fillHeight(), options.fills()))
            giveBack(pool.buffer);
    }

    // The place of the last particle, that is not born; none left when its emitter failed
    private static void giveBack(ParticleBuffer buffer) {
        if (buffer.end > buffer.first)
            --buffer.end;
    }

    // Fills a new particle, born over an area unless the width of that is below 0; false when it has already ended
    // (born long enough ago during a warm-up) or when the shape of its emitter threw
    private boolean init(ParticlePool pool, int index, float x, float y, float turn, float scaleX, float scaleY,
                         int tint, float addedX, float addedY, float age, float step, float width, float height,
                         int image, int clip, float fillWidth, float fillHeight, boolean fills) {
        EmitterState state = pool.state;
        ParticleEmitter emitter = state.emitter;
        Random random = this.random;
        float offsetX;
        float offsetY;
        float direction;
        if (fillWidth >= 0) {
            offsetX = (random.nextFloat() - 0.5f) * fillWidth;
            offsetY = (random.nextFloat() - 0.5f) * fillHeight;
            direction = emitter.direction() != null ? emitter.direction().pick(random) : random.nextFloat() * TURN;
        } else {
            inCallback = true;
            try {
                emitter.shape().emit(random, point);
            } catch (RuntimeException e) {
                fail(state, "shape " + emitter.shape(), e);
                return false;
            } finally {
                inCallback = false;
            }
            offsetX = point.x() * scaleX;
            offsetY = point.y() * scaleY;
            direction = emitter.direction() != null ? emitter.direction().pick(random) : point.direction();
        }
        direction += turn;
        if (turn != 0) {
            float cos = (float) Math.cos(turn);
            float sin = (float) Math.sin(turn);
            float turned = offsetX * cos - offsetY * sin;
            offsetY = offsetX * sin + offsetY * cos;
            offsetX = turned;
        }
        float speed = emitter.speed().pick(random);
        float life = emitter.lifetime() == null ? Float.POSITIVE_INFINITY : emitter.lifetime().pick(random);
        if (state.playsClip)
            image = state.clips[clip].firstImage;
        else if (image < 0)
            image = state.imageCount > 1 ? random.nextInt(state.imageCount) : 0;
        else
            image %= state.imageCount;
        if (width < 0 || emitter.size() != null) {
            width = emitter.size() != null ? emitter.size().pick(random) : state.imageWidths[image];
            height = width * state.imageHeights[image] / state.imageWidths[image];
            width *= scaleX;
            height *= scaleY;
        }
        float rotation = emitter.rotation().pick(random) + turn;
        float spin = emitter.spin().pick(random);
        float gravityX = emitter.gravityX().pick(random);
        float gravityY = emitter.gravityY().pick(random);

        ParticleBuffer buffer = pool.buffer;
        float[] data = buffer.data;
        int at = index * FLOATS;
        data[at + X] = x + offsetX;
        data[at + Y] = y + offsetY;
        data[at + PREVIOUS_X] = x + offsetX;
        data[at + PREVIOUS_Y] = y + offsetY;
        data[at + VELOCITY_X] = speed == 0 ? addedX : (float) Math.cos(direction) * speed + addedX;
        data[at + VELOCITY_Y] = speed == 0 ? addedY : (float) Math.sin(direction) * speed + addedY;
        data[at + AGE] = 0;
        data[at + LIFE] = life;
        data[at + WIDTH] = width;
        data[at + HEIGHT] = height;
        data[at + ROTATION] = rotation;
        data[at + PREVIOUS_ROTATION] = rotation;
        data[at + SPIN] = spin;
        data[at + GRAVITY_X] = gravityX;
        data[at + GRAVITY_Y] = gravityY;
        buffer.meta[index * INTS + TINT] = tint;
        buffer.meta[index * INTS + IMAGE] = image;
        buffer.meta[index * INTS + FLAGS] = clip << CLIP_SHIFT | (fills ? FILLS : 0);

        // Born during the step, or during a warm-up: it has already lived a little
        while (age > 0) {
            float seconds = Math.min(age, step);
            age -= seconds;
            data[at + AGE] += seconds;
            if (Durations.IsOver(life - data[at + AGE]))
                return false;
            advance(pool, at, seconds, DragFactor(emitter, seconds));
            // Died on the grid before the end of the warm-up: its follow-up would have started then
            if (age > 0 && data[at + LIFE] == 0)
                return false;
        }
        present(pool, state, index, true);
        return true;
    }

    private static float DragFactor(ParticleEmitter emitter, float seconds) {
        return emitter.drag() > 0 ? (float) Math.exp(-emitter.drag() * seconds) : 1f;
    }

    // The speed, the gravity and the friction of one particle over a step
    private void advance(ParticlePool pool, int at, float seconds, float drag) {
        if ((pool.buffer.meta[at / FLOATS * INTS + FLAGS] & STOPPED) != 0)
            return;
        ParticleEmitter emitter = pool.state.emitter;
        float[] data = pool.buffer.data;
        float velocityX = (data[at + VELOCITY_X] + data[at + GRAVITY_X] * seconds) * drag;
        float velocityY = (data[at + VELOCITY_Y] + data[at + GRAVITY_Y] * seconds) * drag;
        data[at + VELOCITY_X] = velocityX;
        data[at + VELOCITY_Y] = velocityY;
        if (grid != null && emitter.collision() != EParticleCollision.NONE) {
            move(pool, at / FLOATS, seconds);
        } else {
            data[at + X] += velocityX * seconds;
            data[at + Y] += velocityY * seconds;
        }
        data[at + ROTATION] += data[at + SPIN] * seconds;
    }

    // ---- Grid ----

    // Moves a particle by its speed over a step, a cell at a time at most, one axis then the other: what it
    // touches tells the side it bounces from
    private void move(ParticlePool pool, int index, float seconds) {
        ParticleEmitter emitter = pool.state.emitter;
        float[] data = pool.buffer.data;
        int at = index * FLOATS;
        float scale = pixelsPerUnit;
        float offsetX = pool.offsetX;
        float offsetY = pool.offsetY;
        float x = data[at + X];
        float y = data[at + Y];
        float velocityX = data[at + VELOCITY_X];
        float velocityY = data[at + VELOCITY_Y];
        float cells = Math.max(Math.abs(velocityX), Math.abs(velocityY)) * seconds * scale / grid.cellSize();
        int steps = cells <= 1 ? 1 : (int) Math.min(MAX_CELLS_PER_STEP, Math.ceil(cells));
        float step = seconds / steps;
        boolean bounces = emitter.collision() == EParticleCollision.BOUNCE;
        boolean touched = false;
        for (int i = 0; i < steps && !touched; ++i) {
            float nextX = x + velocityX * step;
            if (velocityX != 0 && blocks((nextX + offsetX) * scale, (y + offsetY) * scale, 0, false)) {
                // Up to what it touches, by halves of the way
                for (int half = 0; half < CONTACT_HALVES; ++half) {
                    float middle = (x + nextX) * 0.5f;
                    if (blocks((middle + offsetX) * scale, (y + offsetY) * scale, 0, false))
                        nextX = middle;
                    else
                        x = middle;
                }
                velocityX = -velocityX * emitter.bounce();
                touched = !bounces;
            } else {
                x = nextX;
            }
            if (touched)
                break;
            float nextY = y + velocityY * step;
            if (velocityY != 0 && blocks((x + offsetX) * scale, (nextY + offsetY) * scale, (y + offsetY) * scale,
                    velocityY > 0)) {
                float fromY = (y + offsetY) * scale;
                for (int half = 0; half < CONTACT_HALVES; ++half) {
                    float middle = (y + nextY) * 0.5f;
                    if (blocks((x + offsetX) * scale, (middle + offsetY) * scale, fromY, velocityY > 0))
                        nextY = middle;
                    else
                        y = middle;
                }
                velocityY = -velocityY * emitter.bounce();
                touched = !bounces;
            } else {
                y = nextY;
            }
        }
        data[at + X] = x;
        data[at + Y] = y;
        data[at + VELOCITY_X] = velocityX;
        data[at + VELOCITY_Y] = velocityY;
        if (!touched)
            return;
        if (emitter.collision() == EParticleCollision.DIE) {
            // Ended at this step, where it touched: its follow-up starts there
            data[at + LIFE] = 0;
        } else {
            data[at + VELOCITY_X] = 0;
            data[at + VELOCITY_Y] = 0;
            data[at + SPIN] = 0;
            pool.buffer.meta[index * INTS + FLAGS] |= STOPPED;
        }
    }

    // Whether this point of the grid, in its pixels, stops a particle; a one-way cell (or box) only one that
    // falls onto its top from above
    private boolean blocks(float x, float y, float fromY, boolean falls) {
        IArcadeGrid grid = this.grid;
        int size = grid.cellSize();
        float localX = x - grid.originX();
        float localY = y - grid.originY();
        int column = (int) Math.floor(localX / size);
        int row = (int) Math.floor(localY / size);
        EArcadeCell cell = grid.cell(column, row);
        if (cell == EArcadeCell.EMPTY)
            return false;
        float cellTop = grid.originY() + row * size;
        int count = grid.hasBoxes() ? grid.boxCount(column, row) : 0;
        if (count <= 0)
            return cell == EArcadeCell.SOLID || (falls && fromY <= cellTop);

        float inX = localX - column * size;
        float inY = localY - row * size;
        int[] box = this.box;
        for (int i = 0; i < count; ++i) {
            grid.box(column, row, i, box);
            if (inX < box[0] || inX >= box[0] + box[2] || inY < box[1] || inY >= box[1] + box[3])
                continue;
            // A solid cell may have one-way boxes, a one-way cell no solid one
            if (cell == EArcadeCell.SOLID && grid.boxKind(column, row, i) == EArcadeCell.SOLID)
                return true;
            if (falls && fromY <= cellTop + box[1])
                return true;
        }
        return false;
    }

    // What is drawn of a particle is made ready: its size, its color, its frame; its box is counted
    private void present(ParticlePool pool, EmitterState state, int index, boolean born) {
        ParticleBuffer buffer = pool.buffer;
        ParticleEmitter emitter = state.emitter;
        float[] data = buffer.data;
        int at = index * FLOATS;
        float age = data[at + AGE];
        float life = data[at + LIFE];
        float time = life == Float.POSITIVE_INFINITY ? 0 : (age >= life ? 1 : age / life);
        float scale = state.staticScale ? emitter.scale().value(0) : emitter.scale().evaluate(time);
        float width = data[at + WIDTH] * scale;
        float height = data[at + HEIGHT] * scale;
        int[] instances = buffer.instances;
        int word = index * INSTANCE_WORDS;
        instances[word + 2] = Float.floatToRawIntBits(width);
        instances[word + 3] = Float.floatToRawIntBits(height);

        if (born || !state.staticColor || buffer.tinted) {
            float[] color = this.color;
            emitter.color().evaluate(time, color, 0);
            int tint = buffer.meta[index * INTS + TINT];
            float alpha = color[3] * emitter.alpha().evaluate(time);
            int rgba = Channel(color[0], tint & 0xFF) | Channel(color[1], tint >>> 8 & 0xFF) << 8
                    | Channel(color[2], tint >>> 16 & 0xFF) << 16 | Channel(alpha, tint >>> 24) << 24;
            instances[word + INSTANCE_COLOR] = BIG_ENDIAN ? Integer.reverseBytes(rgba) : rgba;
        }
        if (state.playsClip)
            buffer.meta[index * INTS + IMAGE] = state.clips[buffer.meta[index * INTS + FLAGS] >>> CLIP_SHIFT]
                    .image(age);

        // Half the sum of its sides: at least half its diagonal, whatever its turn
        float margin = (Math.abs(width) + Math.abs(height)) * 0.5f;
        float x = data[at + X];
        float y = data[at + Y];
        float previousX = data[at + PREVIOUS_X];
        float previousY = data[at + PREVIOUS_Y];
        pool.minX = Math.min(pool.minX, Math.min(x, previousX) - margin);
        pool.minY = Math.min(pool.minY, Math.min(y, previousY) - margin);
        pool.maxX = Math.max(pool.maxX, Math.max(x, previousX) + margin);
        pool.maxY = Math.max(pool.maxY, Math.max(y, previousY) + margin);
    }

    // A component of the color (0 to 1) times one of the tint (0 to 255), as a byte
    private static int Channel(float component, int tint) {
        float value = component * tint + 0.5f;
        // Written so that NaN gives 0
        if (!(value > 0))
            return 0;
        return value >= 255 ? 255 : (int) value;
    }

    // ---- Streams ----

    // The bursts of the emitters of a stream are born, their durations start again
    void start(ParticleStream stream, boolean warmUp) {
        refuseInCallback();
        resolve(stream);
        stream.emitting = true;
        ParticleOptions options = stream.options;
        float step = time != null ? time.fixedDeltaTime() : DEFAULT_STEP;
        for (int i = 0; i < stream.runCount; ++i) {
            ParticleStream.Run run = stream.runs[i];
            run.untilBirth = 0;
            run.elapsed = 0;
            if (stream.effect.effect.isFollowUp(i))
                continue;
            ParticleEmitter emitter = run.state.emitter;
            int count = burstOf(emitter, options);
            for (int k = 0; k < count; ++k)
                born(poolOf(stream, run), stream.number, stream.x(), stream.y(), options, 0, 0);

            if (!warmUp || emitter.rate() == 0 || emitter.warmUp() == 0 || !(step > 0))
                continue;
            // As if it had emitted for so long: each particle born then lives what it has lived since
            float warm = Math.min(emitter.warmUp(), emitter.duration());
            bornBefore(stream, run, warm, 0, step);
            run.elapsed = warm;
        }
    }

    // A stream stopped for these seconds goes on as if it had not been
    private void wake(ParticleStream stream, double absence) {
        refuseInCallback();
        if (stream.closed || stream.emitting)
            return;
        resolve(stream);
        stream.emitting = true;
        float step = time != null ? time.fixedDeltaTime() : DEFAULT_STEP;
        for (int i = 0; i < stream.runCount; ++i) {
            ParticleStream.Run run = stream.runs[i];
            ParticleEmitter emitter = run.state.emitter;
            if (stream.effect.effect.isFollowUp(i) || emitter.rate() == 0 || run.isOver())
                continue;
            // Its duration may have ended meanwhile, so long ago
            double ended = Math.max(0, absence - (emitter.duration() - run.elapsed));
            run.elapsed += absence;
            double seconds = Math.min(emitter.warmUp(), absence) - ended;
            if (seconds > 0 && step > 0)
                bornBefore(stream, run, (float) seconds, (float) ended, step);
        }
    }

    // The births of an emitter during these seconds, that ended so long ago: each particle has lived what it has
    // lived since
    private void bornBefore(ParticleStream stream, ParticleStream.Run run, float seconds, float ended, float step) {
        ParticleEmitter emitter = run.state.emitter;
        double emitted = (double) RateOf(emitter, stream) * seconds;
        // Written so that NaN (a rate of 0 over an area without bounds) gives none
        if (!(emitted > 0))
            return;
        double birth = firstBirth(run, LeftOut(emitted, emitter, stream.options));
        for (; birth <= emitted; birth += untilBirth(emitter))
            born(poolOf(stream, run), stream.number, stream.x(), stream.y(), stream.options,
                    ended + (float) (1 - birth / emitted) * seconds, step);
        run.untilBirth = birth - emitted;
    }

    private ParticlePool poolOf(ParticleStream stream, ParticleStream.Run run) {
        EmitterState emitter = run.state;
        if (emitter.emitter.space() == EParticleSpace.LOCAL && !stream.ofBurst)
            return localPool(stream, emitter);
        return sharedPool(emitter, stream.options.layer(), stream.options.depth(), Frame(emitter, stream.options),
                stream.timeScale() == 1f ? null : stream);
    }

    // The particles of a stream born among those of the others go to a group at its speed. The one it left when it came
    // back to the normal speed still goes at its speed
    private void takeApart(ParticleStream stream) {
        for (int i = 0, count = pools.size(); i < count; ++i) {
            ParticlePool pool = pools.get(i);
            if (pool.owner == null && pool.paced == null && pool.state.effect == stream.effect)
                takeApart(stream, pool);
        }
    }

    private void takeApart(ParticleStream stream, ParticlePool from) {
        ParticleBuffer source = from.buffer;
        ParticlePool to = null;
        for (int index = source.first; index < source.end; ++index) {
            int at = index * FLOATS;
            if (source.meta[index * INTS + STREAM] != stream.number || source.data[at + AGE] < 0)
                continue;
            if (to == null) {
                to = sharedPool(from.state, from.baseLayer, from.depth, from.frame, stream);
                // Drawn from where its frame was at the last step
                to.offsetX = from.offsetX;
                to.offsetY = from.offsetY;
                to.frameJumps = from.frameJumps;
                to.buffer.tinted |= source.tinted;
            }
            int place = place(to, (source.meta[index * INTS + FLAGS] & FILLS) != 0);
            // No room left there: it stays at the speed of the others
            if (place < 0)
                break;
            ParticleBuffer target = to.buffer;
            System.arraycopy(source.data, at, target.data, place * FLOATS, FLOATS);
            System.arraycopy(source.meta, index * INTS, target.meta, place * INTS, INTS);
            System.arraycopy(source.instances, index * INSTANCE_WORDS, target.instances, place * INSTANCE_WORDS,
                    INSTANCE_WORDS);
            source.data[at + AGE] = ENDED;
        }
        if (to != null)
            pack(source);
    }

    // The particles that follow a stream leave with it
    void removeLocal(ParticleStream stream) {
        for (int i = 0; i < stream.runCount; ++i) {
            ParticlePool pool = stream.runs[i].local;
            if (pool != null && pool.listed) {
                pool.buffer.first = 0;
                pool.buffer.end = 0;
            }
        }
    }

    // The births of a stream during a step, spread over the step and over the way of the stream
    private void emit(ParticleStream stream, float seconds) {
        resolve(stream);
        float fromX = stream.previousX;
        float fromY = stream.previousY;
        float toX = stream.x();
        float toY = stream.y();
        boolean lasts = false;
        for (int i = 0; i < stream.runCount && stream.emitting; ++i) {
            if (stream.effect.effect.isFollowUp(i))
                continue;
            ParticleStream.Run run = stream.runs[i];
            ParticleEmitter emitter = run.state.emitter;
            if (emitter.rate() == 0 || run.isOver())
                continue;
            // A burst always ends: its emitter lost its duration in a new version of the effect
            if (stream.ofBurst && emitter.duration() == Float.POSITIVE_INFINITY)
                continue;
            double left = emitter.duration() - run.elapsed;
            run.elapsed += seconds;
            // Its last step goes to its end: every particle of its duration is born when they are regular
            boolean ends = run.isOver();
            float span = ends ? (float) left : seconds;
            lasts |= !ends;
            double emitted = (double) RateOf(emitter, stream) * span;
            if (!(emitted > 0))
                continue;
            double birth = firstBirth(run, LeftOut(emitted, emitter, stream.options));
            double end = ends && emitter.isRegular() ? emitted + BIRTH_ROUNDING : emitted;
            for (; birth <= end; birth += untilBirth(emitter)) {
                // When, in the step, this particle is born
                float moment = Math.min(1, (float) (birth / emitted) * span / seconds);
                float age = seconds * (1 - moment);
                born(poolOf(stream, run), stream.number, fromX + (toX - fromX) * moment,
                        fromY + (toY - fromY) * moment, stream.options, age, age);
            }
            run.untilBirth = birth - emitted;
        }
        stream.previousX = toX;
        stream.previousY = toY;
        if (stream.ofBurst && !lasts)
            stream.closed = true;
    }

    // ---- Simulation ----

    /**
     * Updates the particles by the delta of their clock when it moved at the last tick: in a pause or a freeze,
     * nothing moves and nothing is born. Called once per tick by the scene that made these particles (a world of
     * entities updates its own); a second call in the same tick does nothing.
     *
     * @throws IllegalStateException without a clock (particles created without engine)
     */
    @Override
    public void update() {
        if (clock == null)
            throw new IllegalStateException("These particles have no clock (created without engine): setClock");
        if (!clock.advanced())
            return;
        double now = clock.now();
        if (now == updatedAt)
            return;
        updatedAt = now;
        update(clock.delta());
    }

    /** Does nothing. */
    @Override
    public void postUpdate() {}

    /**
     * One step of the simulation: the particles alive move and end, the follow-ups of those that end are born, then
     * the streams give birth. Always runs, whatever the clock: for particles moved by hand (tests, a fixed step of
     * the game), {@link #update()} otherwise. A step of 0 seconds or less does nothing.
     *
     * @param seconds the duration of the step
     */
    public void update(float seconds) {
        refuseInCallback();
        if (!(seconds > 0))
            return;
        long start = System.nanoTime();
        drawFraction.updated(clock, seconds);
        for (int i = 0; i < effectList.size(); ++i) {
            EffectState effect = effectList.get(i);
            effectState(effect.data);
            for (EmitterState emitter : effect.emitters)
                emitter.readImages();
        }

        for (int i = 0; i < streams.size(); ++i) {
            ParticleStream stream = streams.get(i);
            boolean apart = stream.timeScale() != 1f;
            if (apart && !stream.apart)
                takeApart(stream);
            stream.apart = apart;
        }

        // Every pool moves before any gives birth to follow-ups: those wait for the next step
        int count = pools.size();
        for (int i = 0; i < count; ++i) {
            ParticlePool pool = pools.get(i);
            pool.readOffset(true);
            // The particles that follow a stream are drawn where it is, in depth too
            if (pool.owner != null)
                reorder(pool, pool.owner.options.layer(), pool.owner.options.depth());
            if (pool.buffer.end > 0)
                move(pool, seconds * pool.timeScale());
        }
        for (int i = 0; i < count; ++i) {
            ParticlePool pool = pools.get(i);
            if (pool.buffer.end > 0)
                finish(pool);
        }
        for (int i = streams.size() - 1; i >= 0; --i) {
            ParticleStream stream = streams.get(i);
            float streamSeconds = seconds * stream.timeScale();
            if (!stream.closed && stream.emitting && streamSeconds > 0)
                emit(stream, streamSeconds);
            else if (!stream.closed) {
                stream.previousX = stream.x();
                stream.previousY = stream.y();
            }
            if (stream.closed) {
                int last = streams.size() - 1;
                streams.set(i, streams.get(last));
                streams.remove(last);
                if (stream.ofBurst)
                    freeStreams.add(stream);
            }
        }
        for (int i = pools.size() - 1; i >= 0; --i) {
            ParticlePool pool = pools.get(i);
            if (pool.buffer.end > pool.buffer.first) {
                pool.emptyFor = 0;
                continue;
            }
            pool.emptyFor += seconds;
            // A stream still open keeps the pool of the particles that follow it
            if (pool.emptyFor >= RECYCLE_AFTER && (pool.owner == null || pool.owner.closed))
                removePool(i);
        }
        simulationNanos = System.nanoTime() - start;
        if (systems != null)
            systems.countStep(simulationNanos);
    }

    // The particles of a pool live a step longer: their speed, their way, the behaviors of the game. 0 seconds, those of
    // a stopped stream: drawn where they are
    private void move(ParticlePool pool, float seconds) {
        EmitterState state = pool.state;
        ParticleEmitter emitter = state.emitter;
        ParticleBuffer buffer = pool.buffer;
        float[] data = buffer.data;
        float drag = DragFactor(emitter, seconds);
        int first = buffer.first;
        int end = buffer.end;
        // Without grid too: those already stopped stay
        boolean collides = emitter.collision() != EParticleCollision.NONE;
        for (int at = first * FLOATS, stop = end * FLOATS; at < stop; at += FLOATS) {
            float age = data[at + AGE];
            if (age < 0)
                continue;
            data[at + AGE] = age + seconds;
            if (collides) {
                // Its speed, then its way through the grid
                data[at + PREVIOUS_X] = data[at + X];
                data[at + PREVIOUS_Y] = data[at + Y];
                data[at + PREVIOUS_ROTATION] = data[at + ROTATION];
                advance(pool, at, seconds, drag);
                continue;
            }
            float velocityX = (data[at + VELOCITY_X] + data[at + GRAVITY_X] * seconds) * drag;
            float velocityY = (data[at + VELOCITY_Y] + data[at + GRAVITY_Y] * seconds) * drag;
            data[at + VELOCITY_X] = velocityX;
            data[at + VELOCITY_Y] = velocityY;
            float x = data[at + X];
            float y = data[at + Y];
            data[at + PREVIOUS_X] = x;
            data[at + PREVIOUS_Y] = y;
            data[at + X] = x + velocityX * seconds;
            data[at + Y] = y + velocityY * seconds;
            float rotation = data[at + ROTATION];
            data[at + PREVIOUS_ROTATION] = rotation;
            data[at + ROTATION] = rotation + data[at + SPIN] * seconds;
        }

        List<IParticleBehavior> behaviors = emitter.behaviors();
        for (int i = 0; seconds > 0 && i < behaviors.size(); ++i) {
            inCallback = true;
            try {
                behaviors.get(i).update(buffer, seconds);
            } catch (RuntimeException e) {
                fail(state, "behavior " + behaviors.get(i), e);
                return;
            } finally {
                inCallback = false;
            }
        }
    }

    // The particles of a pool that ended leave and start their follow-ups, the others are made ready to be drawn
    private void finish(ParticlePool pool) {
        EmitterState state = pool.state;
        ParticleBuffer buffer = pool.buffer;
        float[] data = buffer.data;
        int first = buffer.first;
        int end = buffer.end;
        pool.resetBounds();
        boolean ended = first > 0;
        boolean follows = state.effect.effect.then(state.index) >= 0;
        for (int index = first; index < end; ++index) {
            int at = index * FLOATS;
            float age = data[at + AGE];
            if (age < 0)
                continue;
            if (Durations.IsOver(data[at + LIFE] - age)) {
                if (follows)
                    follow(pool, index);
                data[at + AGE] = ENDED;
                ended = true;
                continue;
            }
            present(pool, state, index, false);
        }
        buffer.tinted = false;
        if (ended)
            pack(buffer);
    }

    // A shape or a behavior of a game threw: reported once, its emitter gives no particle until its effect changes
    private void fail(EmitterState state, String culprit, RuntimeException error) {
        Logger.LogException("The " + culprit + " of the emitter " + state.name + " of the particle effect '"
                + state.effect.data.getDataName() + "' threw: its particles are removed, and no other is born until "
                + "the effect changes", error);
        state.failed = true;
        for (int i = 0; i < pools.size(); ++i) {
            ParticlePool pool = pools.get(i);
            if (pool.state == state) {
                pool.buffer.first = 0;
                pool.buffer.end = 0;
                pool.buffer.tinted = false;
            }
        }
    }

    // The follow-up of an emitter starts where one of its particles ends
    private void follow(ParticlePool pool, int index) {
        EmitterState state = pool.state;
        EmitterState next = state.effect.emitters[state.effect.effect.then(state.index)];
        ParticlePool target = pool.then;
        if (target == null || pool.thenGeneration != poolGeneration) {
            target = pool.owner != null ? localPool(pool.owner, next)
                    : sharedPool(next, pool.baseLayer, pool.depth, pool.frame, pool.paced);
            pool.then = target;
            pool.thenGeneration = poolGeneration;
        }
        ParticleBuffer buffer = pool.buffer;
        int at = index * FLOATS;
        float x = buffer.data[at + X];
        float y = buffer.data[at + Y];
        float rotation = buffer.data[at + ROTATION];
        float width = Float.intBitsToFloat(buffer.instances[index * INSTANCE_WORDS + 2]);
        float height = Float.intBitsToFloat(buffer.instances[index * INSTANCE_WORDS + 3]);
        int tint = buffer.meta[index * INTS + TINT];
        int image = buffer.meta[index * INTS + IMAGE];
        // The clip chosen by the options goes on in a follow-up that draws the same image
        int clip = next.image == state.image
                ? next.clipIndex(state.clips[buffer.meta[index * INTS + FLAGS] >>> CLIP_SHIFT].name) : 0;
        boolean fills = (buffer.meta[index * INTS + FLAGS] & FILLS) != 0;
        int count = Math.round(next.emitter.burst().pick(random));
        for (int k = 0; k < count; ++k) {
            int place = place(target, fills);
            if (place < 0)
                return;
            target.buffer.meta[place * INTS + STREAM] = buffer.meta[index * INTS + STREAM];
            if (!init(target, place, x, y, rotation, 1, 1, tint, 0, 0, 0, 0, width, height, image, clip,
                    -1, -1, fills))
                giveBack(target.buffer);
        }
    }

    // Packs the particles alive at the start of the arrays, in their order: the oldest stays first
    private static void pack(ParticleBuffer buffer) {
        float[] data = buffer.data;
        int write = 0;
        int run = -1;
        int end = buffer.end;
        for (int index = buffer.first; index <= end; ++index) {
            boolean alive = index < end && data[index * FLOATS + AGE] >= 0;
            if (alive) {
                if (run < 0)
                    run = index;
            } else if (run >= 0) {
                int length = index - run;
                if (run != write) {
                    System.arraycopy(data, run * FLOATS, data, write * FLOATS, length * FLOATS);
                    System.arraycopy(buffer.meta, run * INTS, buffer.meta, write * INTS, length * INTS);
                    System.arraycopy(buffer.instances, run * INSTANCE_WORDS, buffer.instances,
                            write * INSTANCE_WORDS, length * INSTANCE_WORDS);
                }
                write += length;
                run = -1;
            }
        }
        buffer.first = 0;
        buffer.end = write;
    }

    // ---- Drawing ----

    /**
     * The camera the particles are drawn through.
     *
     * @param camera {@code null} (by default) for the 2D camera of the view that draws them
     * @return these particles
     */
    public Particles2D setCamera(Camera camera) {
        this.camera = camera;
        return this;
    }

    /** Draws every particle: {@link #drawLayers} of every layer. */
    @Override
    public void display() {
        drawLayers(Integer.MIN_VALUE, Integer.MAX_VALUE);
    }

    /**
     * Draws the particles whose layer is in [fromLayer, toLayer) ({@link Integer#MAX_VALUE}: every layer from
     * fromLayer on), by layer, then depth, then age of their group: what a scene draws between its own draws. Each
     * group of particles is one draw of the 2D batch of the current view, culled as a whole; nothing is drawn in an
     * engine without window. Main thread of the engine that draws.
     */
    public void drawLayers(int fromLayer, int toLayer) {
        drawBegin(fromLayer, toLayer);
        drawEnd();
    }

    /**
     * Starts a pass over the particles whose layer is in [fromLayer, toLayer), for a game that draws them between
     * its own sorted draws: before each of its draws, {@link #drawBefore}; after the last one, {@link #drawEnd}.
     */
    public void drawBegin(int fromLayer, int toLayer) {
        // A pass that starts at or before the last one starts a new frame
        if (fromLayer <= lastFromLayer)
            drawn = 0;
        lastFromLayer = fromLayer;
        drawToLayer = toLayer;
        int low = 0;
        int high = drawOrder.size();
        while (low < high) {
            int middle = (low + high) >>> 1;
            if (drawOrder.get(middle).layer < fromLayer)
                low = middle + 1;
            else
                high = middle;
        }
        drawCursor = low;
        IView view = Views.currentOrNull();
        drawBatch = view == null || view.engine().isHeadless() ? null : view.batch2D();
        // Without window, a view may have no camera
        drawCamera = drawBatch == null ? null : (camera != null ? camera : view.camera2D());
        drawAt = drawFraction();
    }

    /**
     * Draws the particles of the pass that come before a draw of this layer and depth: those of a lower layer, or of
     * the same layer and a lower depth. At the same layer and depth, the particles are drawn after.
     */
    public void drawBefore(int layer, float depth) {
        List<ParticlePool> order = drawOrder;
        while (drawCursor < order.size()) {
            ParticlePool pool = order.get(drawCursor);
            if (beyond(pool.layer) || pool.layer > layer || (pool.layer == layer && pool.depth >= depth))
                return;
            draw(pool);
            ++drawCursor;
        }
    }

    /** Draws what is left of the pass started by {@link #drawBegin}. */
    public void drawEnd() {
        List<ParticlePool> order = drawOrder;
        while (drawCursor < order.size() && !beyond(order.get(drawCursor).layer))
            draw(order.get(drawCursor++));
        drawBatch = null;
        drawCamera = null;
    }

    // After the layers of the pass
    private boolean beyond(int layer) {
        return drawToLayer != Integer.MAX_VALUE && layer >= drawToLayer;
    }

    // One pool, one draw: each particle between its two last states, in the batch of the view
    private void draw(ParticlePool pool) {
        if (drawProbe != null)
            drawProbe.accept(pool);
        DrawBatch2D batch = drawBatch;
        ParticleBuffer buffer = pool.buffer;
        int first = buffer.first;
        int count = buffer.end - first;
        if (batch == null || drawCamera == null || count == 0)
            return;
        EmitterState state = pool.state;
        if (state.isImageLoading())
            return;
        ParticleDraw draw = (ParticleDraw) state.drawData;
        if (draw == null) {
            draw = new ParticleDraw();
            state.drawData = draw;
        }
        draw.refresh(state);
        int batchState = batch.state(draw.material, drawCamera, state.emitter.light());
        if (batchState < 0 || batch.formatOf(batchState) != BatchFormats.PARTICLE)
            return;

        float at = drawAt;
        float offsetX = pool.previousOffsetX + (pool.offsetX - pool.previousOffsetX) * at;
        float offsetY = pool.previousOffsetY + (pool.offsetY - pool.previousOffsetY) * at;
        if (batch.isCulled(batchState, bounds.world(pool.minX + offsetX, pool.minY + offsetY, pool.maxX + offsetX,
                pool.maxY + offsetY)))
            return;

        WriteInstances(buffer, draw.regions, at, offsetX, offsetY);
        batch.beginDraw(batchState, pool.layer, pool.depth);
        batch.putInstances(buffer.instances, first * INSTANCE_WORDS, count);
        batch.endDraw();
        drawn += count;
        if (systems != null)
            systems.countDrawn(count);
    }

    // What changes at each frame in the instance of each particle: its center and its turn between its two last
    // states, and the region of its image
    static void WriteInstances(ParticleBuffer buffer, int[] regions, float at, float offsetX, float offsetY) {
        float[] data = buffer.data;
        int[] meta = buffer.meta;
        int[] instances = buffer.instances;
        int images = regions.length / 4;
        for (int index = buffer.first, end = buffer.end; index < end; ++index) {
            int from = index * FLOATS;
            int word = index * INSTANCE_WORDS;
            float previousX = data[from + PREVIOUS_X];
            float previousY = data[from + PREVIOUS_Y];
            float previousRotation = data[from + PREVIOUS_ROTATION];
            instances[word] = Float.floatToRawIntBits(previousX + (data[from + X] - previousX) * at + offsetX);
            instances[word + 1] = Float.floatToRawIntBits(previousY + (data[from + Y] - previousY) * at + offsetY);
            instances[word + 4] = Float.floatToRawIntBits(
                    previousRotation + (data[from + ROTATION] - previousRotation) * at);
            int image = meta[index * INTS + IMAGE];
            int region = image < images ? image * 4 : 0;
            instances[word + 5] = regions[region];
            instances[word + 6] = regions[region + 1];
            instances[word + 7] = regions[region + 2];
            instances[word + 8] = regions[region + 3];
        }
    }

    private void releaseDrawData(EmitterState emitter) {
        ParticleDraw draw = (ParticleDraw) emitter.drawData;
        if (draw == null)
            return;
        draw.material.release();
        emitter.drawData = null;
    }

    // ---- End ----

    /**
     * Removes every particle and closes every stream: the game makes its streams again afterwards. The effects
     * played so far stay ready.
     */
    public void clear() {
        refuseInCallback();
        for (int i = pools.size() - 1; i >= 0; --i)
            removePool(i);
        for (int i = 0; i < streams.size(); ++i) {
            streams.get(i).closed = true;
            streams.get(i).emitting = false;
        }
        streams.clear();
        for (int i = 0; i < effectList.size(); ++i) {
            for (EmitterState emitter : effectList.get(i).emitters)
                releaseDrawData(emitter);
        }
    }

    /** {@link #clear()}, and forgets the effects played: what these particles took to draw them is given back. */
    @Override
    public void unload() {
        clear();
        effects.clear();
        effectList.clear();
        freePools.clear();
        freeStreams.clear();
        if (listed) {
            systems.unregister(this);
            listed = false;
        }
    }

    // ---- Counts ----

    /** How many particles are alive. */
    public int aliveCount() {
        int alive = 0;
        for (int i = 0; i < pools.size(); ++i)
            alive += pools.get(i).alive();
        return alive;
    }

    /**
     * How many groups of particles are simulated: one per emitter, layer, depth and frame, each drawn at once. A
     * group left empty gives its place back after a moment.
     */
    public int poolCount() {
        return pools.size();
    }

    /** How many streams are open, those a burst plays for its emitters that last included. */
    public int streamCount() {
        return streams.size();
    }

    /** How many particles were written in the batch by the draws of the last frame, the culled groups left out. */
    public int drawnCount() {
        return drawn;
    }

    /** How many particles were not born since the creation of these particles, their emitter being full. */
    public long refusedCount() {
        return refused;
    }

    /** How long the last step of the simulation took on the processor, in nanoseconds. */
    public long simulationNanos() {
        return simulationNanos;
    }

    // The groups in their drawing order (ParticlesAccess)
    private void visitGroups(ParticlesAccess.IGroupVisitor visitor) {
        for (int i = 0; i < drawOrder.size(); ++i) {
            ParticlePool pool = drawOrder.get(i);
            EmitterState state = pool.state;
            visitor.group(state.effect.data.getDataName(), state.name, pool.layer, pool.depth,
                    pool.owner != null ? "local" : pool.frame != null ? "frame" : "world", pool.alive(),
                    pool.capacity, pool.peak, pool.refused);
        }
    }

    // For the tests and the drawing
    List<ParticlePool> pools() {
        return pools;
    }

    List<ParticlePool> drawOrder() {
        return drawOrder;
    }
}
