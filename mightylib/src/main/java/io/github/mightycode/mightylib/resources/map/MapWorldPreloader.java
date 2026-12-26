package io.github.mightycode.mightylib.resources.map;

import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.internal.ResourcesAccess;
import io.github.mightycode.mightylib.utils.Logger;
import org.apiguardian.api.API;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import static org.apiguardian.api.API.Status.EXPERIMENTAL;

/**
 * Keeps loaded the current map of a world and its neighbours: the game gives the current map (setCurrent, at each
 * room it enters), the preloader holds it now and loads its neighbours (Placement.isNeighbour, within the margin, up
 * to the depth) after everything wanted now, so that they are ready when the player reaches them. A map is released
 * only once it is more than depth + 1 steps away, so that going back and forth between two rooms loads nothing
 * again. Main thread; call update each tick (cheap) to follow a world that is loaded later or read again, and close
 * in the unload of the scene.
 * <p>
 * Held in Resources by its owner name: the world and the preloaded maps under the owner, the current map also under
 * the owner followed by {@value #CURRENT_SUFFIX} (what the command resources shows).
 */
@API(status = EXPERIMENTAL)
public final class MapWorldPreloader {
    // Appended to the owner name for the reference of the current map
    public static final String CURRENT_SUFFIX = "/current";

    private final Resources resources;
    private final String worldName;
    private final String owner;
    private final String currentOwner;

    private float margin;
    private int depth = 1;
    private String current;
    // The map referenced now (the current one, until the next is referenced)
    private String referenced;
    // The maps preloaded by the owner, in the order they were taken
    private final Set<String> preloaded = new LinkedHashSet<>();
    // The version of the world the maps were computed from, -1 before it is loaded
    private int worldVersion = -1;
    private boolean closed;
    // The last current map found out of the world (warned once)
    private String warnedFor;

    private final List<MapWorld.Placement> wanted = new ArrayList<>();
    private final List<MapWorld.Placement> kept = new ArrayList<>();

    /**
     * Holds the world now (it is small). An unknown world is an error of Resources: the preloader then holds the
     * current map only.
     * @param owner the name the maps are held by in Resources, distinct from the other owners
     */
    public MapWorldPreloader(Resources resources, String worldName, String owner) {
        this.resources = Objects.requireNonNull(resources, "resources");
        this.worldName = Objects.requireNonNull(worldName, "worldName");
        this.owner = Objects.requireNonNull(owner, "owner");
        this.currentOwner = owner + CURRENT_SUFFIX;
        resources.reference(MapWorld.class, worldName, owner);
    }

    // Pixels of the world between two maps that still makes them neighbours (0 by default: touching maps only)
    public MapWorldPreloader setMargin(float margin) {
        if (margin < 0)
            throw new IllegalArgumentException("Negative margin " + margin);

        this.margin = margin;
        refresh();
        return this;
    }

    // Steps from the current map to the preloaded ones: 0 for none, 1 by default for its neighbours
    public MapWorldPreloader setDepth(int depth) {
        if (depth < 0)
            throw new IllegalArgumentException("Negative depth " + depth);

        this.depth = depth;
        refresh();
        return this;
    }

    /**
     * The map the player is in (a TileMap name of the world): held now, its neighbours preloaded, the maps too far
     * released. A map out of the world is a warning: it is held alone.
     */
    public void setCurrent(String mapName) {
        Objects.requireNonNull(mapName, "mapName");
        if (closed) {
            Logger.Error(Logger.CATEGORY_RESOURCES, "The preloader of " + worldName + " is closed: " + mapName
                    + " is not held");
            return;
        }

        current = mapName;
        refresh();
    }

    // Follows the world once it is loaded or read again (hot reload); nothing to do otherwise
    public void update() {
        MapWorld world = loadedWorld();
        if (world != null && world.getVersion() != worldVersion)
            refresh();
    }

    // The current map, null before setCurrent
    public String current() {
        return current;
    }

    /**
     * True if the next room can be entered: its tile map is loaded and, when this preloader holds it, what it draws is
     * on the card (its tiles, its images, what its objects and their scripts name). A map it does not hold is ready
     * once loaded.
     */
    public boolean isReady(String mapName) {
        TileMap map = resources.getResource(TileMap.class, mapName);
        if (map == null || !map.isLoaded())
            return false;

        String holder = mapName.equals(referenced) ? currentOwner : preloaded.contains(mapName) ? owner : null;
        return holder == null || ResourcesAccess.resources().isReady(resources, map, holder);
    }

    // The maps this preloader holds, the current one included, in the order they were taken; unmodifiable
    public Set<String> heldMaps() {
        return Collections.unmodifiableSet(preloaded);
    }

    // Releases the world and every map: what nothing else wants is unloaded. The preloader is not used afterwards
    public void close() {
        if (closed)
            return;

        closed = true;
        resources.releaseAll(currentOwner);
        resources.releaseAll(owner);
        preloaded.clear();
        referenced = null;
        current = null;
    }

    private MapWorld loadedWorld() {
        MapWorld world = resources.getResource(MapWorld.class, worldName);
        return world != null && world.isLoaded() ? world : null;
    }

    // What is held follows the current map, the settings and the world: new holds first, then the releases
    private void refresh() {
        if (closed || current == null)
            return;

        String previous = referenced;
        if (!current.equals(previous)) {
            resources.reference(TileMap.class, current, currentOwner);
            referenced = current;
        }
        hold(current);

        MapWorld world = loadedWorld();
        if (world != null) {
            worldVersion = world.getVersion();
            Set<String> keep = new HashSet<>();
            keep.add(current);
            if (world.neighbours(current, margin, depth, wanted)) {
                for (MapWorld.Placement placement : wanted)
                    hold(placement.mapName());
                world.neighbours(current, margin, depth + 1, kept);
                for (MapWorld.Placement placement : kept)
                    keep.add(placement.mapName());
            } else if (!current.equals(warnedFor)) {
                warnedFor = current;
                Logger.Warn(Logger.CATEGORY_RESOURCES, "The map " + current + " is not in the world " + worldName
                        + ": its neighbours are not preloaded");
            }
            releaseAllBut(keep);
        }

        if (previous != null && !previous.equals(current))
            resources.release(TileMap.class, previous, currentOwner);
    }

    private void hold(String mapName) {
        if (preloaded.add(mapName))
            resources.preload(TileMap.class, mapName, owner);
    }

    private void releaseAllBut(Set<String> keep) {
        Iterator<String> iterator = preloaded.iterator();
        while (iterator.hasNext()) {
            String mapName = iterator.next();
            if (!keep.contains(mapName)) {
                iterator.remove();
                resources.release(TileMap.class, mapName, owner);
            }
        }
    }
}
