package io.github.mightycode.mightylib.resources;

import io.github.mightycode.mightylib.graphics.GLElement;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.resources.internal.IGLElementSink;
import io.github.mightycode.mightylib.resources.source.IResourceSource;
import io.github.mightycode.mightylib.resources.source.ResourceSources;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The GL elements a load of a batch or an owner holds: those of its data (the roots) and of everything drawn with
 * them, reached by their dependencies, strict or loose (DataType.drawsDependency). It is taken with one urgency and
 * given back as a whole. A data tells its dependencies once it is read: the hold is completed then, and made again when
 * a data it reached is reloaded or fails (changed). Without GL (no IGLElementSink) it holds no element, and still says
 * whether everything is loaded. Main thread only.
 */
final class GLElementHold {
    private static final class Reached {
        // Null if the data has none, or without GL
        final GLElement element;
        // Its dependencies are known and were followed
        boolean followed;
        // The last walk that met this data (GLElementHold.walk)
        int walk;

        Reached(GLElement element) {
            this.element = element;
        }
    }

    private final Resources resources;
    private final List<DataType> roots;
    private final boolean urgent;
    private final Map<DataType, Reached> reached;
    private int walk;

    /** Takes the elements now: sent at once (urgent), or after the urgent ones. */
    GLElementHold(Resources resources, List<DataType> roots, boolean urgent) {
        this.resources = resources;
        this.roots = roots;
        this.urgent = urgent;
        // Two by data: itself and most often one it draws
        reached = new IdentityHashMap<>(Math.max(4, roots.size() * 2));
        follow(new ArrayDeque<>(roots));
    }

    /**
     * What a game draws, whatever its scenes (AllResourcesMethod): every data with a file of its own (not the
     * engine's, whose batch holds what every game draws), with what they draw. A data the others only read (an image
     * placed in atlases) is left out. Urgent. Taken once everything is loaded: the dependencies are known.
     */
    static GLElementHold ofTheGame(Resources resources) {
        Set<DataType> drawnByAnother = Collections.newSetFromMap(new IdentityHashMap<>());
        Set<DataType> readByAnother = Collections.newSetFromMap(new IdentityHashMap<>());
        List<DataType> ofTheGame = new ArrayList<>();
        resources.forEachRegistered((type, data) -> {
            for (List<DataType> dependencies : List.of(data.getDependencies(), data.getLooseDependencies())) {
                for (DataType dependency : dependencies)
                    (data.drawsDependency(dependency) ? drawnByAnother : readByAnother).add(dependency);
            }
            if (!resources.isFallback(data) && isOfTheGame(resources.sources(), data))
                ofTheGame.add(data);
        });
        ofTheGame.removeIf(data -> readByAnother.contains(data) && !drawnByAnother.contains(data));

        return new GLElementHold(resources, ofTheGame, true);
    }

    // One of its files at least is served by another source than the engine's; not a data made by the code
    private static boolean isOfTheGame(ResourceSources sources, DataType data) {
        for (String path : data.sourcePaths()) {
            Optional<IResourceSource> source;
            try {
                source = sources.resolve(path);
            } catch (IllegalArgumentException e) {
                // Not a logical path (generated data)
                continue;
            }
            if (source.isPresent() && !sources.owner(source.get()).equals(Identifier.ENGINE_NAMESPACE))
                return true;
        }

        return false;
    }

    // Takes what is met from these data and not taken yet, each data followed once by walk (cycles)
    private void follow(ArrayDeque<DataType> toVisit) {
        IGLElementSink sink = resources.glElementSink();
        while (!toVisit.isEmpty()) {
            DataType data = toVisit.poll();
            Reached one = reached.get(data);
            if (one == null) {
                one = new Reached(sink == null ? null : sink.acquire(data, urgent));
                reached.put(data, one);
                data.glElementHolds.add(this);
            } else if (one.walk == walk) {
                continue;
            }

            one.walk = walk;
            one.followed = data.isPreLoaded();
            if (one.followed)
                addDrawn(data, toVisit);
        }
    }

    private static void addDrawn(DataType data, ArrayDeque<DataType> drawn) {
        for (DataType dependency : data.getDependencies()) {
            if (data.drawsDependency(dependency))
                drawn.add(dependency);
        }
        for (DataType dependency : data.getLooseDependencies()) {
            if (data.drawsDependency(dependency))
                drawn.add(dependency);
        }
    }

    // The dependencies of a data are known, are others (reload) or are no longer (failure): the holds follow them
    static void changed(DataType data) {
        if (data.glElementHolds.isEmpty())
            return;

        // Copied: a hold that no longer reaches the data leaves its list
        for (GLElementHold hold : new ArrayList<>(data.glElementHolds))
            hold.dataChanged(data);
    }

    private void dataChanged(DataType data) {
        Reached one = reached.get(data);
        if (one == null)
            return;

        if (!one.followed) {
            if (data.isPreLoaded()) {
                one.followed = true;
                ArrayDeque<DataType> drawn = new ArrayDeque<>();
                addDrawn(data, drawn);
                follow(drawn);
            }
            return;
        }

        // Taken before the others are given back: what is still drawn never leaves the card
        ++walk;
        ArrayDeque<DataType> kept = new ArrayDeque<>(roots);
        kept.removeIf(root -> root.deleteWanted);
        follow(kept);
        Iterator<Map.Entry<DataType, Reached>> iterator = reached.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<DataType, Reached> entry = iterator.next();
            if (entry.getValue().walk != walk) {
                DataType left = entry.getKey();
                GLElement element = entry.getValue().element;
                iterator.remove();
                giveBack(left, element);
            }
        }
    }

    // Once: gives back everything it holds
    void release() {
        for (Map.Entry<DataType, Reached> entry : reached.entrySet())
            giveBack(entry.getKey(), entry.getValue().element);
        reached.clear();
    }

    private void giveBack(DataType data, GLElement element) {
        data.glElementHolds.remove(this);
        IGLElementSink sink = resources.glElementSink();
        if (sink != null && element != null)
            sink.release(element, urgent);
    }

    /**
     * True when nothing of it is still loading: each data is loaded, failed or no longer wanted, and each element is
     * sent or can't be (the fallback is shown).
     */
    boolean isReady() {
        for (Map.Entry<DataType, Reached> entry : reached.entrySet()) {
            DataType data = entry.getKey();
            if (!data.isLoaded() && !data.failed && resources.isWanted(data))
                return false;

            GLElement element = entry.getValue().element;
            if (element != null && data.isLoaded() && element.isPending())
                return false;
        }

        return true;
    }
}
