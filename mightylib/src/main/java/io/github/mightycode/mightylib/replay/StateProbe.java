package io.github.mightycode.mightylib.replay;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityGroup;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.internal.EntityWorlds;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.ArcadeZone;
import io.github.mightycode.mightylib.physics.arcade.internal.ArcadeWorlds;
import io.github.mightycode.mightylib.random.RandomStreams;
import io.github.mightycode.mightylib.random.SeededRandom;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.Logger;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

// The state of a scene at the end of a tick, one hash per part of it: what tells a replay from its recording
final class StateProbe {
    private final Engine engine;
    private final Scene scene;
    private final Map<Identifier, IReplayCheck> checks;

    // The worlds alive before the scene: those of the previous one, until the garbage collector forgets them
    private final Set<Object> others = Collections.newSetFromMap(new WeakHashMap<>());
    // The rank of each world of the scene, in the order they were met: their name depends on the worlds alive
    private final Map<Object, Integer> ranks = new WeakHashMap<>();
    private int entityWorlds;
    private int arcadeWorlds;

    private final Map<Identifier, String> streamNames = new HashMap<>();
    private List<String> names = new ArrayList<>();
    private int[] hashes = new int[16];

    // checks: those the scene adds later too
    StateProbe(Engine engine, Scene scene, Map<Identifier, IReplayCheck> checks) {
        this.engine = engine;
        this.scene = scene;
        this.checks = checks;
        others.addAll(EntityWorlds.of(engine).worlds());
        others.addAll(ArcadeWorlds.of(engine).worlds());
    }

    // In the tick: names and hashes, the arrays of this tick only
    void read(TapeTick tick) {
        List<String> previous = names;
        names = new ArrayList<>(previous.size());

        add("clock", new StateHash().add(engine.time().currentTime()).add(engine.time().game().scale())
                .add(engine.time().game().isPaused()));
        if (engine.saves().hasCurrent())
            add("playTime", new StateHash().add(engine.saves().current().summary().playTime()));
        for (Map.Entry<Identifier, SeededRandom> stream : engine.random().streams().entrySet()) {
            // What is only seen or heard: the drawing draws there too, and a replay may draw more or fewer frames
            if (!stream.getKey().equals(RandomStreams.EFFECTS) && !stream.getKey().equals(RandomStreams.SOUNDS))
                add(streamNames.computeIfAbsent(stream.getKey(), name -> "random:" + name),
                        new StateHash().add(stream.getValue().state()));
        }
        if (scene.isLaunched())
            add("camera2D", Hash(scene.camera2D()));
        for (EntityWorld world : EntityWorlds.of(engine).worlds()) {
            if (others.contains(world))
                continue;
            int rank = ranks.computeIfAbsent(world, key -> ++entityWorlds);
            add(Name("entities", rank), Hash(world));
            // Without map too: a name in one of the two only is not compared
            add(Name("tiles", rank), HashTiles(world));
        }
        for (ArcadeWorld2D world : ArcadeWorlds.of(engine).worlds()) {
            if (others.contains(world))
                continue;
            int rank = ranks.computeIfAbsent(world, key -> ++arcadeWorlds);
            add(Name("physics", rank), Hash(world));
            // Apart from the bodies: a recording made before the zones were read is still compared by them
            add(Name("zones", rank), HashZones(world));
        }
        readChecks();

        // The same list again: nothing to write
        if (names.equals(previous))
            names = previous;
        tick.names = names;
        tick.hashes = hashes;
        tick.checked = true;
    }

    private void readChecks() {
        for (Iterator<Map.Entry<Identifier, IReplayCheck>> left = checks.entrySet().iterator(); left.hasNext(); ) {
            Map.Entry<Identifier, IReplayCheck> check = left.next();
            StateHash hash = new StateHash();
            try {
                check.getValue().check(hash);
            } catch (RuntimeException e) {
                // A tool of the developer never stops the game
                Logger.LogException("The replay check " + check.getKey() + " failed: removed", e);
                left.remove();
                continue;
            }
            add(check.getKey().toString(), hash);
        }
    }

    private void add(String name, StateHash hash) {
        if (names.size() == hashes.length)
            hashes = Arrays.copyOf(hashes, 2 * hashes.length);
        hashes[names.size()] = hash.value();
        names.add(name);
    }

    private static String Name(String kind, int rank) { return rank == 1 ? kind : kind + "#" + rank; }

    // Neither its zoom reference nor what the drawing places between two ticks
    private static StateHash Hash(Camera2D camera) {
        return new StateHash().add(camera.getCamPosRef().x).add(camera.getCamPosRef().y).add(camera.getZoomLevelX())
                .add(camera.getZoomLevelY()).add(camera.getRotation());
    }

    private static StateHash Hash(EntityWorld world) {
        StateHash hash = new StateHash();
        for (Entity entity : world.entities()) {
            hash.add(entity.id() == null ? 0 : entity.id().hashCode()).add(entity.name()).add(entity.x())
                    .add(entity.y()).add(entity.width()).add(entity.height()).add(entity.layer())
                    .add(entity.isActive());
        }
        return hash;
    }

    // The tiles the game changed, not those of the files
    private static StateHash HashTiles(EntityWorld world) {
        StateHash hash = new StateHash();
        List<EntityGroup> groups = world.groups();
        for (int i = 0; i < groups.size(); ++i)
            hash.add(groups.get(i).name()).add(groups.get(i).tiles().changes().hashCode());
        return hash;
    }

    private static StateHash Hash(ArcadeWorld2D world) {
        StateHash hash = new StateHash();
        for (ArcadeBody body : world.bodies()) {
            hash.add(body.role()).add(body.pixelX()).add(body.pixelY()).add(body.remainderX()).add(body.remainderY())
                    .add(body.width()).add(body.height()).add(body.velocityX()).add(body.velocityY());
        }
        return hash;
    }

    // What each zone notices, and the bodies in it by their place: they have no name of their own
    private static StateHash HashZones(ArcadeWorld2D world) {
        StateHash hash = new StateHash();
        List<ArcadeZone> zones = world.zones();
        for (int i = 0; i < zones.size(); ++i) {
            ArcadeZone zone = zones.get(i);
            List<ArcadeBody> inside = zone.bodies();
            hash.add(zone.x()).add(zone.y()).add(zone.width()).add(zone.height()).add(zone.mask())
                    .add(zone.isEnabled()).add(inside.size());
            for (int j = 0; j < inside.size(); ++j)
                hash.add(inside.get(j).pixelX()).add(inside.get(j).pixelY());
        }
        return hash;
    }
}
