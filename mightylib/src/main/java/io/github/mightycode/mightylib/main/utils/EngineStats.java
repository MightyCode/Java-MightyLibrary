package io.github.mightycode.mightylib.main.utils;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.utils.internal.MainUtilsAccess;
import org.json.JSONObject;

/**
 * Rendering counters and timings of the last full second of an engine ({@link Engine#stats()}). The counters are
 * incremented on the main thread of the engine, each costs a single addition: a renderer that draws by itself counts
 * its draw calls and uploads with the count methods. The engine ends each tick, frame and second.
 */
public final class EngineStats {
    // The other packages of the engine reach the members reserved to it through MainUtilsAccess
    static {
        MainUtilsAccess.setStats(new Access());
    }

    private static final class Access implements MainUtilsAccess.IStatsAccess {
        @Override
        public EngineStats create() {
            return new EngineStats();
        }

        @Override
        public void endFrame(EngineStats stats, long frameStart, long workNanos) {
            stats.endFrame(frameStart, workNanos);
        }

        @Override
        public void endSwap(EngineStats stats, long swapNanos) {
            stats.endSwap(swapNanos);
        }

        @Override
        public void endTick(EngineStats stats, long workNanos) {
            stats.endTick(workNanos);
        }

        @Override
        public void endSecond(EngineStats stats, int frames, int ticks, long frameNanos, long tickNanos) {
            stats.endSecond(frames, ticks, frameNanos, tickNanos);
        }

        @Override
        public void countRenderNanos(EngineStats stats, long nanos) {
            stats.countRenderNanos(nanos);
        }

        @Override
        public void countFrameGpuNanos(EngineStats stats, long nanos) {
            stats.countFrameGpuNanos(nanos);
        }

        @Override
        public void countSVGGeometries(EngineStats stats, int builds, int nearestDraws, long cacheBytes) {
            stats.countSVGGeometries(builds, nearestDraws, cacheBytes);
        }

        @Override
        public void countSVGGradients(EngineStats stats, int rows, int capacity, long bytes) {
            stats.countSVGGradients(rows, capacity, bytes);
        }

        @Override
        public void countSVGInstances(EngineStats stats, int ranges, long bytes, int rebuilds, double rebuildMs) {
            stats.countSVGInstances(ranges, bytes, rebuilds, rebuildMs);
        }

        @Override
        public void countSVGRegions(EngineStats stats, int regions, int builds) {
            stats.countSVGRegions(regions, builds);
        }

        @Override
        public void countSVGAnimations(EngineStats stats, int players, int running, int evaluated) {
            stats.countSVGAnimations(players, running, evaluated);
        }

        @Override
        public void countParticles(EngineStats stats, int groups, int alive, int drawn, long refused,
                                   long simulationNanos) {
            stats.countParticles(groups, alive, drawn, refused, simulationNanos);
        }

        @Override
        public void countSVGTextures(EngineStats stats, int rasterized, long pixels, int fallbacks, int pages,
                                     long gpuBytes) {
            stats.countSVGTextures(rasterized, pixels, fallbacks, pages, gpuBytes);
        }

        @Override
        public void countSharedGeometry(EngineStats stats, int ranges, long usedBytes, long capacityBytes) {
            stats.countSharedGeometry(ranges, usedBytes, capacityBytes);
        }
    }

    private EngineStats() {}

    // Counters of the current second
    private long drawCalls;
    private long programBinds;
    private long uniformUploads;
    private long textureBinds;
    private long glStateChanges;
    private long glStateChangesSkipped;
    private long bufferUploadBytes;
    // CPU time of the windows display (Engine.displayWindows), without the buffer swap
    private long renderNanos;
    // GPU time of the windows display: the frames whose time was known, their sum
    private long framesGpu;
    private long frameGpuNanos;
    // 2D batches: draw calls they sent, draws they gathered, barriers that cut them
    private long batchFlushes;
    private long batchedDraws;
    private long batchBarriers;
    // 2D view culling: draws tested, culled, without box; bytes the batches sent; tiles of the maps culled, drawn
    private long viewCullTested;
    private long viewCulled;
    private long viewCullNoBounds;
    private long batchBytes;
    private long tilesCulled;
    private long tilesDrawn;
    // 2D lighting: drawings of the light images, their lights, those drawn, CPU time
    private long lightImages;
    private long lightsTotal;
    private long lightsDrawn;
    private long lightImageNanos;
    private long lightPlaceNanos;
    private long lightImagesGpu;
    private long lightImageGpuNanos;
    // Full screen effects: applications of a chain, their passes (copies included), CPU and GPU time
    private long screenEffects;
    private long screenEffectPasses;
    private long screenEffectSurfaces;
    private long screenEffectNanos;
    private long screenEffectsGpu;
    private long screenEffectGpuNanos;
    // SVG files: geometries built, draws of a level nearest to the one asked (it was building); bytes of the cache
    private long svgBuilds;
    private long svgNearestDraws;
    private long svgCacheBytes;
    // The SVG gradient table: rows held, capacity, bytes of its textures (now, not by second)
    private int svgGradientRows;
    private int svgGradientCapacity;
    private long svgGradientBytes;
    // The instance geometries of the SVG renderers (a trim, a dash offset, a clip moved): ranges and bytes held now,
    // builds and their time during the second
    private int svgInstanceRanges;
    private long svgInstanceBytes;
    private long svgInstanceRebuilds;
    private double svgInstanceRebuildMs;
    // The regions of the SVG files zoomed deep (levels cropped to a view): held, builds published
    private int svgRegions;
    private long svgRegionBuilds;
    // SVG images in textures: made, their pixels, draws in vector while waiting (by frame); pages, bytes (now)
    private long svgRasterized;
    private long svgRasterPixels;
    private long svgFallbacks;
    private int svgTexturePages;
    private long svgTextureBytes;
    private double svgRasterizedPerFrame;
    private double svgRasterPixelsPerFrame;
    private double svgFallbacksPerFrame;
    // The shared geometry of the 2D batch: ranges held, bytes used, bytes of its buffers on the GPU
    private int sharedGeometryRanges;
    private long sharedGeometryUsedBytes;
    private long sharedGeometryCapacityBytes;
    // Scripts: calls of Java to a script, of a script to a function of Java, time spent in the scripts
    private long scriptCalls;
    private long hostCalls;
    private long scriptNanos;

    // Sound: ticks of the service, their CPU time; what the last one ended with
    private long soundTicks;
    private long soundNanos;
    private int soundsFollowed;
    private int soundsVirtual;
    private int soundVoices;

    // Values of the last full second
    private int fps;
    private int tps;
    private double frameMs;
    private double tickMs;
    private double drawCallsPerFrame;
    private double programBindsPerFrame;
    private double uniformUploadsPerFrame;
    private double textureBindsPerFrame;
    private double glStateChangesPerFrame;
    private double glStateChangesSkippedPerFrame;
    private double bufferUploadBytesPerSecond;
    private double renderCpuMs;
    private double frameGpuMs = -1;
    private double batchFlushesPerFrame;
    private double batchedDrawsPerFrame;
    private double batchBarriersPerFrame;
    private double viewCullTestedPerFrame;
    private double viewCulledPerFrame;
    private double viewCullNoBoundsPerFrame;
    private double batchBytesPerFrame;
    private double batchDrawsPerCall;
    private double batchBytesPerCall;
    private double tilesCulledPerFrame;
    private double tilesDrawnPerFrame;
    private double lightImagesPerFrame;
    private double lightsPerFrame;
    private double lightsDrawnPerFrame;
    private double lightImageCpuMs;
    private double lightPlaceCpuMs;
    private double lightImageGpuMs = -1;
    private double screenEffectPassesPerFrame;
    private double screenEffectSurfacesHeld;
    private double screenEffectCpuMs;
    private double screenEffectGpuMs = -1;
    private double svgBuildsPerFrame;
    private double svgNearestDrawsPerFrame;
    private long svgCacheBytesRead;
    private double svgInstanceRebuildsPerFrame;
    private double svgRegionBuildsPerFrame;
    private double svgInstanceRebuildMsPerFrame;
    private int particleGroups;
    private int particlesAlive;
    private long particlesDrawn;
    private long particlesRefused;
    private long particleNanos;
    private double particlesDrawnPerFrame;
    private long particlesRefusedPerSecond;
    private double particleSimulationMsPerFrame;
    private int svgAnimationPlayers;
    private int svgAnimationsRunning;
    private long svgAnimationsEvaluated;
    private double svgAnimationsEvaluatedPerFrame;
    private double scriptCallsPerTick;
    private double hostCallsPerTick;
    private double scriptMsPerTick;
    private double soundTickCpuMs = -1;

    // Worst frames since the last resetMax, to check that a loading screen stays fluid
    private long lastFrameStart = -1;
    private double maxFrameMs;
    private double maxFrameIntervalMs;

    // Called by the main loop after each frame: frameStart is System.nanoTime at its start
    void endFrame(long frameStart, long workNanos) {
        maxFrameMs = Math.max(maxFrameMs, workNanos / 1e6);
        if (lastFrameStart >= 0)
            maxFrameIntervalMs = Math.max(maxFrameIntervalMs, (frameStart - lastFrameStart) / 1e6);

        lastFrameStart = frameStart;
    }

    private double maxTickMs;
    private double maxSwapMs;

    // Buffer swap: waits for the GPU (vsync, uploads still processed by the driver)
    void endSwap(long swapNanos) {
        maxSwapMs = Math.max(maxSwapMs, swapNanos / 1e6);
    }

    // Called by the main loop after each tick
    void endTick(long workNanos) {
        maxTickMs = Math.max(maxTickMs, workNanos / 1e6);
    }

    /** Forgets the worst frame, tick and swap measured so far: the next ones are measured from now. */
    public void resetMax() {
        // The next interval would include what happened before the reset
        lastFrameStart = -1;
        maxFrameMs = 0;
        maxFrameIntervalMs = 0;
        maxTickMs = 0;
        maxSwapMs = 0;
    }

    /** One draw call sent to OpenGL (glDraw*). */
    public void countDrawCall() { ++drawCalls; }

    /** One shader program bound (glUseProgram). */
    public void countProgramBind() { ++programBinds; }

    /** One uniform value sent to a program (glUniform*). */
    public void countUniformUpload() { ++uniformUploads; }

    /** One texture bound to a texture unit. */
    public void countTextureBind() { ++textureBinds; }

    /** One OpenGL state change sent to the context (blend, depth, culling...). */
    public void countGLStateChange() { ++glStateChanges; }

    /** One OpenGL state change not sent, because the context already had it. */
    public void countGLStateSkipped() { ++glStateChangesSkipped; }

    /** Bytes sent to buffers of the GPU (glBufferData, glBufferSubData, mapped ranges). */
    public void countBufferUpload(long bytes) { bufferUploadBytes += bytes; }

    // Called by the main loop around Engine.displayWindows
    void countRenderNanos(long nanos) { renderNanos += nanos; }

    // Called by Engine.displayWindows, once a GPU time is known
    void countFrameGpuNanos(long nanos) {
        ++framesGpu;
        frameGpuNanos += nanos;
    }

    /** A flush of a 2D batch: the draw calls it sent. */
    public void countBatchFlushes(int drawCalls) { batchFlushes += drawCalls; }

    /** A flush of a 2D batch: the draws its draw calls gathered. */
    public void countBatchedDraws(int draws) { batchedDraws += draws; }

    /** A barrier that sent the waiting draws of a 2D batch before their time. */
    public void countBatchBarrier() { ++batchBarriers; }

    /** Bytes of vertices, indices and instances a flush of a 2D batch sent. */
    public void countBatchBytes(long bytes) { batchBytes += bytes; }

    /**
     * The view culling of a 2D batch for one frame of its view: the draws tested against the view, those left out,
     * and those without a box (always drawn).
     */
    public void countViewCull(int tested, int culled, int noBounds) {
        viewCullTested += tested;
        viewCulled += culled;
        viewCullNoBounds += noBounds;
    }

    /**
     * A drawing of the light image of a 2D lighting: its lights, those drawn (the others off or out of the view), its
     * CPU time in nanoseconds and the part of it spent placing the lights, and the last GPU time known of its image in
     * nanoseconds (a few frames late; negative when not known yet: not counted).
     */
    public void countLightImage(int lights, int drawn, long nanos, long placeNanos, long gpuNanos) {
        ++lightImages;
        lightsTotal += lights;
        lightsDrawn += drawn;
        lightImageNanos += nanos;
        lightPlaceNanos += placeNanos;
        if (gpuNanos >= 0) {
            ++lightImagesGpu;
            lightImageGpuNanos += gpuNanos;
        }
    }

    /**
     * An application of a chain of full screen effects: its passes, the surfaces it holds, its CPU time in nanoseconds, and the last GPU
     * time known in nanoseconds (a few frames late; negative when not known yet: not counted).
     */
    public void countScreenEffects(int passes, int surfaces, long nanos, long gpuNanos) {
        ++screenEffects;
        screenEffectPasses += passes;
        screenEffectSurfaces += surfaces;
        screenEffectNanos += nanos;
        if (gpuNanos >= 0) {
            ++screenEffectsGpu;
            screenEffectGpuNanos += gpuNanos;
        }
    }

    /** The tiles of a map left out of its draw (outside the view), and those written. */
    public void countTiles(int culled, int drawn) {
        tilesCulled += culled;
        tilesDrawn += drawn;
    }

    // The rows of the SVG gradient table, its capacity and its memory
    void countSVGGradients(int rows, int capacity, long bytes) {
        svgGradientRows = rows;
        svgGradientCapacity = capacity;
        svgGradientBytes = bytes;
    }

    // The instance geometries of the SVG renderers: ranges and bytes held, builds of the previous frame and their time
    void countSVGInstances(int ranges, long bytes, int rebuilds, double rebuildMs) {
        svgInstanceRanges = ranges;
        svgInstanceBytes = bytes;
        svgInstanceRebuilds += rebuilds;
        svgInstanceRebuildMs += rebuildMs;
    }

    // The regions of the SVG files: held now (built, building or failed), builds published during the previous frame
    void countSVGRegions(int regions, int builds) {
        svgRegions = regions;
        svgRegionBuilds += builds;
    }

    // The players of SVG animations: alive, running, animations evaluated during the previous frame
    void countSVGAnimations(int players, int running, int evaluated) {
        svgAnimationPlayers = players;
        svgAnimationsRunning = running;
        svgAnimationsEvaluated += evaluated;
    }

    // The shared geometry of the 2D batch (SharedGeometryBuffers), read at the start of each frame
    void countSharedGeometry(int ranges, long usedBytes, long capacityBytes) {
        sharedGeometryRanges = ranges;
        sharedGeometryUsedBytes = usedBytes;
        sharedGeometryCapacityBytes = capacityBytes;
    }

    // Called by the main loop at the start of each frame: the groups and the particles alive then, what was counted
    // since the previous one
    void countParticles(int groups, int alive, int drawn, long refused, long simulationNanos) {
        particleGroups = groups;
        particlesAlive = alive;
        particlesDrawn += drawn;
        particlesRefused += refused;
        particleNanos += simulationNanos;
    }

    // Called by the main loop at the start of each frame with the counters of the previous frame of the SVG textures
    void countSVGTextures(int rasterized, long pixels, int fallbacks, int pages, long gpuBytes) {
        svgRasterized += rasterized;
        svgRasterPixels += pixels;
        svgFallbacks += fallbacks;
        svgTexturePages = pages;
        svgTextureBytes = gpuBytes;
    }

    // Called by the main loop at the start of each frame with the counters of the previous frame of the SVG cache
    void countSVGGeometries(int builds, int nearestDraws, long cacheBytes) {
        svgBuilds += builds;
        svgNearestDraws += nearestDraws;
        svgCacheBytes = cacheBytes;
    }

    /** One call of a script by Java: a function of a script, a file run, a piece of code evaluated. */
    public void countScriptCall() { ++scriptCalls; }

    /** One call of a function of Java registered for the scripts, by a script. */
    public void countHostCall() { ++hostCalls; }

    /**
     * Nanoseconds spent in a call of a script started outside of any script: the functions of Java it calls and the
     * scripts they call are part of it, counted once.
     */
    public void countScriptNanos(long nanos) { scriptNanos += nanos; }

    /**
     * One tick of the sound service: its CPU time in nanoseconds (the decoding of the streams is on another thread), the
     * sounds it follows, those without voice, and the voices used. Counted by the service of the library; one written
     * by a game counts its own.
     */
    public void countSoundTick(long nanos, int followed, int virtual, int usedVoices) {
        ++soundTicks;
        soundNanos += nanos;
        soundsFollowed = followed;
        soundsVirtual = virtual;
        soundVoices = usedVoices;
    }

    // Called once per second by the main loop
    void endSecond(int frames, int ticks, long frameNanos, long tickNanos) {
        fps = frames;
        tps = ticks;
        frameMs = frames == 0 ? 0 : frameNanos / 1e6 / frames;
        tickMs = ticks == 0 ? 0 : tickNanos / 1e6 / ticks;

        double frameCount = Math.max(1, frames);
        drawCallsPerFrame = drawCalls / frameCount;
        programBindsPerFrame = programBinds / frameCount;
        uniformUploadsPerFrame = uniformUploads / frameCount;
        textureBindsPerFrame = textureBinds / frameCount;
        glStateChangesPerFrame = glStateChanges / frameCount;
        glStateChangesSkippedPerFrame = glStateChangesSkipped / frameCount;
        bufferUploadBytesPerSecond = bufferUploadBytes;
        renderCpuMs = renderNanos / 1e6 / frameCount;
        renderNanos = 0;
        frameGpuMs = framesGpu == 0 ? -1 : frameGpuNanos / 1e6 / framesGpu;
        framesGpu = frameGpuNanos = 0;
        batchFlushesPerFrame = batchFlushes / frameCount;
        batchedDrawsPerFrame = batchedDraws / frameCount;
        batchBarriersPerFrame = batchBarriers / frameCount;
        batchDrawsPerCall = batchFlushes == 0 ? 0 : (double) batchedDraws / batchFlushes;
        batchBytesPerCall = batchFlushes == 0 ? 0 : (double) batchBytes / batchFlushes;
        viewCullTestedPerFrame = viewCullTested / frameCount;
        viewCulledPerFrame = viewCulled / frameCount;
        viewCullNoBoundsPerFrame = viewCullNoBounds / frameCount;
        batchBytesPerFrame = batchBytes / frameCount;
        tilesCulledPerFrame = tilesCulled / frameCount;
        tilesDrawnPerFrame = tilesDrawn / frameCount;
        lightImagesPerFrame = lightImages / frameCount;
        lightsPerFrame = lightsTotal / frameCount;
        lightsDrawnPerFrame = lightsDrawn / frameCount;
        lightImageCpuMs = lightImageNanos / 1e6 / frameCount;
        lightPlaceCpuMs = lightPlaceNanos / 1e6 / frameCount;
        // Per frame like the CPU time, from the images whose GPU time was known
        lightImageGpuMs = lightImagesGpu == 0 ? -1 : lightImageGpuNanos / 1e6 / lightImagesGpu * lightImagesPerFrame;
        lightImages = lightsTotal = lightsDrawn = lightImageNanos = lightPlaceNanos = lightImagesGpu = 0;
        lightImageGpuNanos = 0;
        screenEffectPassesPerFrame = screenEffectPasses / frameCount;
        screenEffectSurfacesHeld = screenEffectSurfaces / frameCount;
        screenEffectCpuMs = screenEffectNanos / 1e6 / frameCount;
        screenEffectGpuMs = screenEffectsGpu == 0 ? -1
                : screenEffectGpuNanos / 1e6 / screenEffectsGpu * (screenEffects / frameCount);
        screenEffects = screenEffectPasses = screenEffectSurfaces = screenEffectNanos = screenEffectsGpu = screenEffectGpuNanos = 0;
        svgBuildsPerFrame = svgBuilds / frameCount;
        svgNearestDrawsPerFrame = svgNearestDraws / frameCount;
        svgCacheBytesRead = svgCacheBytes;
        svgBuilds = svgNearestDraws = 0;
        svgInstanceRebuildsPerFrame = svgInstanceRebuilds / frameCount;
        svgInstanceRebuildMsPerFrame = svgInstanceRebuildMs / frameCount;
        svgInstanceRebuilds = 0;
        svgInstanceRebuildMs = 0;
        svgRegionBuildsPerFrame = svgRegionBuilds / frameCount;
        svgRegionBuilds = 0;
        svgAnimationsEvaluatedPerFrame = svgAnimationsEvaluated / frameCount;
        svgAnimationsEvaluated = 0;
        particlesDrawnPerFrame = particlesDrawn / frameCount;
        particlesRefusedPerSecond = particlesRefused;
        particleSimulationMsPerFrame = particleNanos / 1e6 / frameCount;
        particlesDrawn = particlesRefused = particleNanos = 0;
        svgRasterizedPerFrame = svgRasterized / frameCount;
        svgRasterPixelsPerFrame = svgRasterPixels / frameCount;
        svgFallbacksPerFrame = svgFallbacks / frameCount;
        svgRasterized = svgRasterPixels = svgFallbacks = 0;
        double tickCount = Math.max(1, ticks);
        scriptCallsPerTick = scriptCalls / tickCount;
        hostCallsPerTick = hostCalls / tickCount;
        scriptMsPerTick = scriptNanos / 1e6 / tickCount;
        scriptCalls = hostCalls = scriptNanos = 0;
        soundTickCpuMs = soundTicks == 0 ? -1 : soundNanos / 1e6 / soundTicks;
        soundTicks = soundNanos = 0;
        batchFlushes = batchedDraws = batchBarriers = 0;
        viewCullTested = viewCulled = viewCullNoBounds = batchBytes = tilesCulled = tilesDrawn = 0;

        drawCalls = programBinds = uniformUploads = textureBinds = bufferUploadBytes = glStateChanges = glStateChangesSkipped = 0;
    }

    /** Frames displayed during the last full second. */
    public int getFps() { return fps; }

    /** Ticks run during the last full second. */
    public int getTps() { return tps; }

    /** Mean CPU time of a frame of the last full second, in milliseconds, without the buffer swap. */
    public double getFrameMs() { return frameMs; }

    /** Mean CPU time of a tick of the last full second, in milliseconds. */
    public double getTickMs() { return tickMs; }

    /**
     * Mean GPU time of a frame of the last full second, in milliseconds: the drawing of all the windows, as the GPU
     * measured it a few frames before; -1 without a result. The SVG files drawn into images before the views and the
     * buffer swap are not in it. A GPU with little to do lowers its clock: its milliseconds grow.
     */
    public double getFrameGpuMs() { return frameGpuMs; }

    /** Mean calls of a script by Java per tick of the last full second. */
    public double getScriptCallsPerTick() { return scriptCallsPerTick; }

    /** Mean calls of a function of Java by a script per tick of the last full second. */
    public double getHostCallsPerTick() { return hostCallsPerTick; }

    /** Mean time spent in the scripts per tick of the last full second, in milliseconds. */
    public double getScriptMsPerTick() { return scriptMsPerTick; }

    /**
     * Mean CPU time of a tick of the sound service during the last full second, in milliseconds; negative when it was
     * not measured ({@link #countSoundTick}).
     */
    public double getSoundTickCpuMs() { return soundTickCpuMs; }

    /**
     * The values of the last full second (per second, per frame, per draw call), the worst ones since resetMax, and the
     * memory of the JVM: the data of the command stats.
     */
    public JSONObject toJson() {
        Runtime runtime = Runtime.getRuntime();

        JSONObject json = new JSONObject();
        json.put("fps", fps);
        json.put("tps", tps);
        json.put("frameMs", round(frameMs));
        json.put("tickMs", round(tickMs));
        json.put("maxFrameMsSinceReset", round(maxFrameMs));
        json.put("maxFrameIntervalMsSinceReset", round(maxFrameIntervalMs));
        json.put("maxTickMsSinceReset", round(maxTickMs));
        json.put("maxSwapMsSinceReset", round(maxSwapMs));
        json.put("renderCpuMs", round(renderCpuMs));
        json.put("frameGpuMs", round(frameGpuMs));
        json.put("drawCallsPerFrame", round(drawCallsPerFrame));
        json.put("batchFlushesPerFrame", round(batchFlushesPerFrame));
        json.put("batchedDrawsPerFrame", round(batchedDrawsPerFrame));
        json.put("batchBarriersPerFrame", round(batchBarriersPerFrame));
        json.put("batchBytesPerFrame", (long) batchBytesPerFrame);
        json.put("batchDrawsPerCall", round(batchDrawsPerCall));
        json.put("batchBytesPerCall", (long) batchBytesPerCall);
        json.put("viewCullTestedPerFrame", round(viewCullTestedPerFrame));
        json.put("viewCulledPerFrame", round(viewCulledPerFrame));
        json.put("viewCullNoBoundsPerFrame", round(viewCullNoBoundsPerFrame));
        json.put("tilesCulledPerFrame", round(tilesCulledPerFrame));
        json.put("tilesDrawnPerFrame", round(tilesDrawnPerFrame));
        json.put("lights2D", new JSONObject().put("imagesPerFrame", round(lightImagesPerFrame))
                .put("lightsPerFrame", round(lightsPerFrame)).put("drawnPerFrame", round(lightsDrawnPerFrame))
                .put("imageCpuMs", round(lightImageCpuMs)).put("placeCpuMs", round(lightPlaceCpuMs))
                .put("imageGpuMs", round(lightImageGpuMs)));
        json.put("screenEffects2D", new JSONObject().put("passesPerFrame", round(screenEffectPassesPerFrame))
                .put("surfaces", round(screenEffectSurfacesHeld))
                .put("cpuMs", round(screenEffectCpuMs)).put("gpuMs", round(screenEffectGpuMs)));
        json.put("particles2D", new JSONObject().put("groups", particleGroups).put("alive", particlesAlive)
                .put("drawnPerFrame", round(particlesDrawnPerFrame)).put("refusedPerSecond", particlesRefusedPerSecond)
                .put("simulationMsPerFrame", round(particleSimulationMsPerFrame)));
        json.put("svgBuildsPerFrame", round(svgBuildsPerFrame));
        json.put("svgNearestDrawsPerFrame", round(svgNearestDrawsPerFrame));
        json.put("svgCacheBytes", svgCacheBytesRead);
        json.put("svgGradients", new JSONObject().put("rows", svgGradientRows).put("capacity", svgGradientCapacity)
                .put("bytes", svgGradientBytes));
        json.put("svgInstances", new JSONObject().put("ranges", svgInstanceRanges).put("bytes", svgInstanceBytes)
                .put("rebuilds", round(svgInstanceRebuildsPerFrame))
                .put("rebuildMs", round(svgInstanceRebuildMsPerFrame)));
        json.put("svgRegions", new JSONObject().put("held", svgRegions)
                .put("buildsPerFrame", round(svgRegionBuildsPerFrame)));
        json.put("svgAnimations", new JSONObject().put("players", svgAnimationPlayers)
                .put("active", svgAnimationsRunning).put("evaluated", round(svgAnimationsEvaluatedPerFrame)));
        json.put("svgTextures", new JSONObject().put("rasterizedPerFrame", round(svgRasterizedPerFrame))
                .put("pixelsPerFrame", round(svgRasterPixelsPerFrame))
                .put("vectorFallbacksPerFrame", round(svgFallbacksPerFrame)).put("pages", svgTexturePages)
                .put("bytes", svgTextureBytes));
        json.put("sharedGeometry", new JSONObject().put("ranges", sharedGeometryRanges)
                .put("usedBytes", sharedGeometryUsedBytes).put("capacityBytes", sharedGeometryCapacityBytes));
        json.put("scriptCallsPerTick", round(scriptCallsPerTick));
        json.put("hostCallsPerTick", round(hostCallsPerTick));
        json.put("scriptMsPerTick", round(scriptMsPerTick));
        json.put("sound", new JSONObject().put("tickCpuMs", round(soundTickCpuMs)).put("followed", soundsFollowed)
                .put("virtual", soundsVirtual).put("voices", soundVoices));
        json.put("programBindsPerFrame", round(programBindsPerFrame));
        json.put("uniformUploadsPerFrame", round(uniformUploadsPerFrame));
        json.put("textureBindsPerFrame", round(textureBindsPerFrame));
        json.put("glStateChangesPerFrame", round(glStateChangesPerFrame));
        json.put("glStateChangesSkippedPerFrame", round(glStateChangesSkippedPerFrame));
        json.put("bufferUploadBytesPerSecond", (long) bufferUploadBytesPerSecond);
        json.put("usedMemoryMB", (runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024));
        json.put("maxMemoryMB", runtime.maxMemory() / (1024 * 1024));

        return json;
    }

    private static double round(double value) {
        return Math.round(value * 1000) / 1000.0;
    }
}
