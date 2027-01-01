package io.github.mightycode.mightylib.main.utils;

import io.github.mightycode.mightylib.main.utils.internal.MainUtilsAccess;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

// The counters of one engine, without GL: the engine ends the frames, ticks and seconds through its access
class EngineStatsTest {
    private static final long MS = 1_000_000L;

    private final EngineStats stats = MainUtilsAccess.stats().create();

    @Test
    void aSecondGivesTheAveragesPerFrameAndPerDrawCall() {
        for (int i = 0; i < 4; ++i)
            stats.countDrawCall();
        stats.countProgramBind();
        stats.countBufferUpload(1000);
        stats.countBatchFlushes(2);
        stats.countBatchedDraws(10);
        stats.countBatchBytes(400);
        stats.countViewCull(8, 3, 1);
        stats.countTiles(5, 15);
        MainUtilsAccess.stats().countRenderNanos(stats, 6 * MS);
        // The SVG cache: the counters of each frame added, its bytes the last ones
        MainUtilsAccess.stats().countSVGGeometries(stats, 3, 1, 5000);
        MainUtilsAccess.stats().countSVGGeometries(stats, 1, 0, 7000);

        // The particles: those alive the last ones, what is drawn, refused and simulated added
        MainUtilsAccess.stats().countParticles(stats, 2, 50, 40, 3, 4 * MS);
        MainUtilsAccess.stats().countParticles(stats, 3, 60, 50, 1, 2 * MS);

        MainUtilsAccess.stats().endSecond(stats, 2, 3, 10 * MS, 6 * MS);

        assertEquals(2, stats.getFps());
        assertEquals(3, stats.getTps());
        assertEquals(5.0, stats.getFrameMs(), 1e-9);
        assertEquals(2.0, stats.getTickMs(), 1e-9);
        JSONObject json = stats.toJson();
        assertEquals(2.0, json.getDouble("drawCallsPerFrame"));
        assertEquals(0.5, json.getDouble("programBindsPerFrame"));
        assertEquals(1000, json.getLong("bufferUploadBytesPerSecond"));
        assertEquals(3.0, json.getDouble("renderCpuMs"));
        assertEquals(1.0, json.getDouble("batchFlushesPerFrame"));
        assertEquals(5.0, json.getDouble("batchDrawsPerCall"));
        assertEquals(200, json.getLong("batchBytesPerCall"));
        assertEquals(4.0, json.getDouble("viewCullTestedPerFrame"));
        assertEquals(1.5, json.getDouble("viewCulledPerFrame"));
        assertEquals(7.5, json.getDouble("tilesDrawnPerFrame"));
        assertEquals(2.0, json.getDouble("svgBuildsPerFrame"));
        assertEquals(0.5, json.getDouble("svgNearestDrawsPerFrame"));
        assertEquals(7000, json.getLong("svgCacheBytes"));
        JSONObject particles = json.getJSONObject("particles2D");
        assertEquals(3, particles.getInt("groups"));
        assertEquals(60, particles.getInt("alive"));
        assertEquals(45.0, particles.getDouble("drawnPerFrame"));
        assertEquals(4, particles.getLong("refusedPerSecond"));
        assertEquals(3.0, particles.getDouble("simulationMsPerFrame"));

        // The next second starts from zero
        MainUtilsAccess.stats().endSecond(stats, 1, 1, 0, 0);
        assertEquals(0.0, stats.toJson().getDouble("drawCallsPerFrame"));
        assertEquals(0, stats.toJson().getLong("bufferUploadBytesPerSecond"));
        assertEquals(0.0, stats.toJson().getDouble("svgBuildsPerFrame"));
        assertEquals(7000, stats.toJson().getLong("svgCacheBytes"));
        assertEquals(0.0, stats.toJson().getJSONObject("particles2D").getDouble("drawnPerFrame"));
        assertEquals(60, stats.toJson().getJSONObject("particles2D").getInt("alive"));
    }

    // The time of a tick, not of a frame; the state is the one of the last tick
    @Test
    void theTicksOfTheSound() {
        JSONObject sound = stats.toJson().getJSONObject("sound");
        assertEquals(-1.0, sound.getDouble("tickCpuMs"), "not measured yet");

        stats.countSoundTick(MS, 500, 480, 20);
        stats.countSoundTick(2 * MS, 501, 470, 31);
        assertEquals(-1.0, stats.getSoundTickCpuMs());
        MainUtilsAccess.stats().endSecond(stats, 7, 2, 0, 0);
        assertEquals(1.5, stats.getSoundTickCpuMs(), 1e-9);
        sound = stats.toJson().getJSONObject("sound");
        assertEquals(1.5, sound.getDouble("tickCpuMs"));
        assertEquals(501, sound.getInt("followed"));
        assertEquals(470, sound.getInt("virtual"));
        assertEquals(31, sound.getInt("voices"));

        MainUtilsAccess.stats().endSecond(stats, 7, 2, 0, 0);
        assertEquals(-1.0, stats.getSoundTickCpuMs(), "a service that does not count itself");
    }

    // The instance geometries of the SVG renderers: what is held now, the builds and their time per frame
    @Test
    void theInstanceGeometriesOfTheSVGRenderers() {
        MainUtilsAccess.stats().countSVGInstances(stats, 3, 4800, 2, 0.5);
        MainUtilsAccess.stats().countSVGInstances(stats, 2, 3200, 0, 0);
        MainUtilsAccess.stats().endSecond(stats, 2, 2, 0, 0);
        JSONObject instances = stats.toJson().getJSONObject("svgInstances");
        assertEquals(2, instances.getInt("ranges"));
        assertEquals(3200, instances.getLong("bytes"));
        assertEquals(1.0, instances.getDouble("rebuilds"));
        assertEquals(0.25, instances.getDouble("rebuildMs"));

        // The next second starts from zero; what is held stays
        MainUtilsAccess.stats().endSecond(stats, 1, 1, 0, 0);
        instances = stats.toJson().getJSONObject("svgInstances");
        assertEquals(0.0, instances.getDouble("rebuilds"));
        assertEquals(2, instances.getInt("ranges"));
    }

    // The regions of the SVG files zoomed deep: held now, their builds per frame
    @Test
    void theRegionsOfTheSVGFiles() {
        MainUtilsAccess.stats().countSVGRegions(stats, 4, 3);
        MainUtilsAccess.stats().countSVGRegions(stats, 5, 1);
        MainUtilsAccess.stats().endSecond(stats, 2, 2, 0, 0);
        JSONObject regions = stats.toJson().getJSONObject("svgRegions");
        assertEquals(5, regions.getInt("held"));
        assertEquals(2.0, regions.getDouble("buildsPerFrame"));
        MainUtilsAccess.stats().endSecond(stats, 1, 1, 0, 0);
        assertEquals(0.0, stats.toJson().getJSONObject("svgRegions").getDouble("buildsPerFrame"));
    }

    // The gradient table of the SVG files: the rows held now (those of the levels and those of their own of the
    // renderers that animate gradients), its capacity and its memory
    @Test
    void theGradientTableOfTheSVGFiles() {
        MainUtilsAccess.stats().countSVGGradients(stats, 5, 16, 17152);
        MainUtilsAccess.stats().countSVGGradients(stats, 7, 16, 17152);
        MainUtilsAccess.stats().endSecond(stats, 2, 2, 0, 0);
        JSONObject gradients = stats.toJson().getJSONObject("svgGradients");
        assertEquals(7, gradients.getInt("rows"));
        assertEquals(16, gradients.getInt("capacity"));
        assertEquals(17152, gradients.getLong("bytes"));
    }

    // The players of the SVG animations: alive and running now, the animations evaluated per frame
    @Test
    void thePlayersOfTheSVGAnimations() {
        MainUtilsAccess.stats().countSVGAnimations(stats, 4, 3, 30);
        MainUtilsAccess.stats().countSVGAnimations(stats, 5, 2, 10);
        MainUtilsAccess.stats().endSecond(stats, 2, 2, 0, 0);
        JSONObject animations = stats.toJson().getJSONObject("svgAnimations");
        assertEquals(5, animations.getInt("players"));
        assertEquals(2, animations.getInt("active"));
        assertEquals(20.0, animations.getDouble("evaluated"));
        MainUtilsAccess.stats().endSecond(stats, 1, 1, 0, 0);
        assertEquals(0.0, stats.toJson().getJSONObject("svgAnimations").getDouble("evaluated"));
    }

    @Test
    void theGpuTimeOfAFrameIsTheMeanOfTheFramesThatHaveOne() {
        assertEquals(-1.0, stats.getFrameGpuMs());
        // Three frames, the first before any result of the GPU
        MainUtilsAccess.stats().countFrameGpuNanos(stats, 2 * MS);
        MainUtilsAccess.stats().countFrameGpuNanos(stats, 4 * MS);
        MainUtilsAccess.stats().endSecond(stats, 3, 3, 0, 0);
        assertEquals(3.0, stats.getFrameGpuMs(), 1e-9);
        assertEquals(3.0, stats.toJson().getDouble("frameGpuMs"));

        MainUtilsAccess.stats().endSecond(stats, 1, 1, 0, 0);
        assertEquals(-1.0, stats.getFrameGpuMs(), "no result during the second");
    }

    @Test
    void theScriptsAreCountedPerTick() {
        for (int i = 0; i < 6; ++i)
            stats.countScriptCall();
        for (int i = 0; i < 3; ++i)
            stats.countHostCall();
        stats.countScriptNanos(2 * MS);
        stats.countScriptNanos(4 * MS);
        MainUtilsAccess.stats().endSecond(stats, 1, 4, 0, 0);

        assertEquals(1.5, stats.getScriptCallsPerTick(), 1e-9);
        assertEquals(0.75, stats.getHostCallsPerTick(), 1e-9);
        assertEquals(1.5, stats.getScriptMsPerTick(), 1e-9);
        JSONObject json = stats.toJson();
        assertEquals(1.5, json.getDouble("scriptCallsPerTick"));
        assertEquals(0.75, json.getDouble("hostCallsPerTick"));
        assertEquals(1.5, json.getDouble("scriptMsPerTick"));

        // The next second starts from zero, a second without tick divides by one
        stats.countScriptCall();
        MainUtilsAccess.stats().endSecond(stats, 1, 0, 0, 0);
        assertEquals(1.0, stats.getScriptCallsPerTick(), 1e-9);
        assertEquals(0.0, stats.getScriptMsPerTick(), 1e-9);
    }

    @Test
    void theWorstTimingsAreKeptUntilResetMax() {
        MainUtilsAccess.stats().endFrame(stats, 0, 4 * MS);
        MainUtilsAccess.stats().endFrame(stats, 30 * MS, 2 * MS);
        MainUtilsAccess.stats().endFrame(stats, 40 * MS, 3 * MS);
        MainUtilsAccess.stats().endTick(stats, 7 * MS);
        MainUtilsAccess.stats().endTick(stats, MS);
        MainUtilsAccess.stats().endSwap(stats, 9 * MS);

        JSONObject json = stats.toJson();
        assertEquals(4.0, json.getDouble("maxFrameMsSinceReset"));
        assertEquals(30.0, json.getDouble("maxFrameIntervalMsSinceReset"));
        assertEquals(7.0, json.getDouble("maxTickMsSinceReset"));
        assertEquals(9.0, json.getDouble("maxSwapMsSinceReset"));

        stats.resetMax();
        json = stats.toJson();
        assertEquals(0.0, json.getDouble("maxFrameMsSinceReset"));
        assertEquals(0.0, json.getDouble("maxTickMsSinceReset"));
        // The interval restarts from the next frame: none across the reset
        MainUtilsAccess.stats().endFrame(stats, 100 * MS, MS);
        assertEquals(0.0, stats.toJson().getDouble("maxFrameIntervalMsSinceReset"));
        MainUtilsAccess.stats().endFrame(stats, 110 * MS, MS);
        assertEquals(10.0, stats.toJson().getDouble("maxFrameIntervalMsSinceReset"));
    }

    @Test
    void twoEnginesCountApart() {
        EngineStats other = MainUtilsAccess.stats().create();
        stats.countDrawCall();

        MainUtilsAccess.stats().endSecond(stats, 1, 1, 0, 0);
        MainUtilsAccess.stats().endSecond(other, 1, 1, 0, 0);

        assertEquals(1.0, stats.toJson().getDouble("drawCallsPerFrame"));
        assertEquals(0.0, other.toJson().getDouble("drawCallsPerFrame"));
    }

    // The data of the command stats
    @Test
    void theJsonHasTheKeysOfTheCommand() {
        Set<String> keys = stats.toJson().keySet();
        for (String key : new String[]{"fps", "tps", "frameMs", "tickMs", "renderCpuMs", "drawCallsPerFrame",
                "batchFlushesPerFrame", "batchedDrawsPerFrame", "batchBarriersPerFrame", "batchBytesPerFrame",
                "viewCullTestedPerFrame", "tilesCulledPerFrame", "tilesDrawnPerFrame", "glStateChangesPerFrame",
                "glStateChangesSkippedPerFrame", "bufferUploadBytesPerSecond", "usedMemoryMB", "maxMemoryMB",
                "maxFrameMsSinceReset", "maxFrameIntervalMsSinceReset", "maxTickMsSinceReset", "maxSwapMsSinceReset",
                "svgBuildsPerFrame", "svgNearestDrawsPerFrame", "svgCacheBytes", "svgInstances", "svgRegions",
                "svgAnimations", "scriptCallsPerTick", "hostCallsPerTick", "scriptMsPerTick"})
            assertTrue(keys.contains(key), key);
    }
}
