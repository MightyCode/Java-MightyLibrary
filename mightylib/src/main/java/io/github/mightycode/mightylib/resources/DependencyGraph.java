package io.github.mightycode.mightylib.resources;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Links between the data: a wanted data references its dependencies (so they are loaded without being listed) and
 * waits for them to be ready before its own load. Main thread only.
 * <p>
 * A loose dependency is referenced too but never waited for by its data, so that a cycle is allowed (a script that
 * creates entities of a script that creates entities of the first, or that requires it). What waits for a data waits
 * for the loose closure of that data too, except the members that lead back to it (by any link): those may wait for it
 * in turn.
 * <p>
 * The references of the graph (dependencies and loose ones: links) alone keep nothing: a data is wanted through them
 * only while a chain of links comes from a data wanted otherwise ({@link #isRooted}). What nothing wants any more is
 * unloaded from the top, each data releasing the next ones, a cycle as a whole ({@link #unloadedTogether}): a data is
 * never emptied while one that holds it stays, or is being computed with it.
 */
class DependencyGraph {
    private final Resources resources;
    // Data waiting for their dependencies (the urgent ones are counted for finishedCurrentLoading)
    private final Set<DataType> waiting = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    // Data no longer wanted whose unload waits (unloadedTogether): looked at again at the next reference or end of step
    private final Set<DataType> putOff = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    DependencyGraph(Resources resources) {
        this.resources = resources;
    }

    int waitingCount() {
        return waiting.size();
    }

    // Waiting data wanted now: those only preloaded do not hold a loading screen
    int waitingUrgentCount() {
        int count = 0;
        for (DataType data : waiting) {
            if (resources.isUrgent(data))
                ++count;
        }

        return count;
    }

    // Loaded (or replaced by its fallback) and not reading a new version: computed once, with the latest one
    private boolean isReady(DataType dependency) {
        return (dependency.isLoaded() && dependency.reloadCopy == null) || (dependency.failed && resources.hasFallback(dependency));
    }

    boolean allReady(DataType data) {
        for (DataType dependency : data.getDependencies()) {
            if (!isReady(dependency) || !looseClosureSettled(dependency, data, false))
                return false;
        }

        return true;
    }

    // The walks of the loose links: each data met once (DataType.walk), no allocation once the stack grew
    private int walk;
    private final ArrayList<DataType> stack = new ArrayList<>();
    // The searches of a way back and of a root (DataType.reach), apart: they run during a walk, never in each other
    private int reachWalk;
    private final ArrayList<DataType> reachStack = new ArrayList<>();

    /**
     * True when every data reached from this one through loose dependencies is loaded, failed (the one that uses it
     * says so then), no longer wanted, or leads back to the data that asks (it may wait for that data: waiting for it
     * would never end). With register, the data is told when each one that is not settles.
     */
    private boolean looseClosureSettled(DataType from, DataType data, boolean register) {
        if (from.getLooseDependencies().isEmpty())
            return true;
        boolean settled = true;
        ++walk;
        from.walk = walk;
        stack.clear();
        stack.add(from);
        while (!stack.isEmpty()) {
            DataType current = stack.remove(stack.size() - 1);
            for (DataType member : current.getLooseDependencies()) {
                if (member.walk == walk)
                    continue;
                member.walk = walk;
                if (!member.isLoaded() && !member.failed && resources.isWanted(member) && !leadsBack(member, data)) {
                    settled = false;
                    if (!register) {
                        stack.clear();
                        return false;
                    }
                    if (!member.looseWaiters.contains(data))
                        member.looseWaiters.add(data);
                }
                stack.add(member);
            }
        }
        return settled;
    }

    /**
     * True when nothing reached from these data by dependencies, loose or not, is still to be loaded: each one is
     * loaded, failed or no longer wanted.
     */
    boolean allSettled(List<DataType> roots) {
        ++walk;
        stack.clear();
        for (int i = 0; i < roots.size(); ++i)
            visit(roots.get(i));
        while (!stack.isEmpty()) {
            DataType current = stack.remove(stack.size() - 1);
            if (!current.isLoaded() && !current.failed && resources.isWanted(current)) {
                stack.clear();
                return false;
            }
            current.getDependencies().forEach(this::visit);
            current.getLooseDependencies().forEach(this::visit);
        }
        return true;
    }

    // Once a walk
    private void visit(DataType data) {
        if (data.walk != walk) {
            data.walk = walk;
            stack.add(data);
        }
    }

    // True when the data is the member, or is reached from it by dependencies and loose dependencies: the member may
    // wait for it (a module that creates the script that requires it)
    private boolean leadsBack(DataType member, DataType data) {
        DataType real = data.reloadOf != null ? data.reloadOf : data;
        ++reachWalk;
        member.reach = reachWalk;
        reachStack.clear();
        reachStack.add(member);
        while (!reachStack.isEmpty()) {
            DataType current = reachStack.remove(reachStack.size() - 1);
            if (current == real || current == data) {
                reachStack.clear();
                return true;
            }
            push(current.getDependencies());
            push(current.getLooseDependencies());
        }
        return false;
    }

    private void push(List<DataType> links) {
        for (int i = 0; i < links.size(); ++i) {
            DataType link = links.get(i);
            if (link.reach != reachWalk) {
                link.reach = reachWalk;
                reachStack.add(link);
            }
        }
    }

    // Referenced otherwise than by the links of the graph
    private static boolean hasOwnReference(DataType data) {
        return data.references.size() > data.holders.size();
    }

    /**
     * True when the data is referenced otherwise than by the links of the graph, or when a chain of links comes to it
     * from such a data: the links of a cycle nothing else wants keep nothing.
     */
    boolean isRooted(DataType data) {
        if (hasOwnReference(data))
            return true;
        if (data.holders.isEmpty())
            return false;
        ++reachWalk;
        data.reach = reachWalk;
        reachStack.clear();
        reachStack.add(data);
        while (!reachStack.isEmpty()) {
            DataType current = reachStack.remove(reachStack.size() - 1);
            for (DataType holder : current.holders) {
                // A reload copy holds for its data, while it is its current copy
                DataType real = holder;
                if (holder.reloadOf != null) {
                    if (holder.reloadOf.reloadCopy != holder)
                        continue;
                    real = holder.reloadOf;
                }
                if (real.reach == reachWalk || real.deleteWanted)
                    continue;
                real.reach = reachWalk;
                if (hasOwnReference(real)) {
                    reachStack.clear();
                    return true;
                }
                reachStack.add(real);
            }
        }
        return false;
    }

    /**
     * What is unloaded with this data, that nothing wants any more: itself, with the other members of its cycles of
     * links. Empty when it must wait: something outside of these cycles still holds it (unwanted too, its own unload
     * releases this one), or a step of one of them runs (a worker may be computing it with this data; the step is
     * cancelled). It is then looked at again by {@link #wakePutOff}, or when it is released.
     */
    List<DataType> unloadedTogether(DataType data) {
        // The copy reading the new version of a data goes with it
        if (data.reloadOf != null && data.reloadOf.reloadCopy == data) {
            putOff.add(data);
            return List.of();
        }
        if (data.deleteWanted || data.holders.isEmpty())
            return List.of(data);

        List<DataType> above = above(data);
        boolean running = false;
        for (DataType member : above) {
            if (member.jobRunning) {
                member.setCancelled(true);
                running = true;
            }
        }
        if (running || !reachesAll(data, above.size())) {
            putOff.add(data);
            return List.of();
        }
        return above;
    }

    // The data and all that hold it, near or far, marked by the current reachWalk; a data to delete goes whatever
    // holds it
    private List<DataType> above(DataType data) {
        ++reachWalk;
        data.reach = reachWalk;
        List<DataType> above = new ArrayList<>();
        above.add(data);
        for (int i = 0; i < above.size(); ++i) {
            DataType current = above.get(i);
            if (current.reloadOf != null) {
                if (current.reloadOf.reloadCopy == current)
                    addAbove(current.reloadOf, above);
            } else if (!current.deleteWanted) {
                for (DataType holder : current.holders)
                    addAbove(holder, above);
            }
        }
        return above;
    }

    private void addAbove(DataType holder, List<DataType> above) {
        if (holder.reach != reachWalk) {
            holder.reach = reachWalk;
            above.add(holder);
        }
    }

    // True when the data leads by its links to each of the data just marked by above, as many as count: they are the
    // cycles it is in, and nothing else
    private boolean reachesAll(DataType data, int count) {
        int marked = reachWalk;
        ++reachWalk;
        data.reach = reachWalk;
        int reached = 1;
        reachStack.clear();
        reachStack.add(data);
        while (!reachStack.isEmpty()) {
            DataType current = reachStack.remove(reachStack.size() - 1);
            reached += pushMarked(current.acquiredDependencies, marked) + pushMarked(current.acquiredLoose, marked);
            DataType copy = current.reloadCopy;
            if (copy != null && copy.reach == marked) {
                copy.reach = reachWalk;
                reachStack.add(copy);
                ++reached;
            }
        }
        return reached == count;
    }

    private int pushMarked(List<DataType> links, int marked) {
        int pushed = 0;
        for (DataType link : links) {
            if (link.reach == marked) {
                link.reach = reachWalk;
                reachStack.add(link);
                ++pushed;
            }
        }
        return pushed;
    }

    // Something is referenced, or a step ended: what waited to be unloaded may be wanted again, or go now
    void wakePutOff() {
        if (putOff.isEmpty())
            return;
        List<DataType> woken = new ArrayList<>(putOff);
        putOff.clear();
        for (DataType data : woken)
            resources.enqueueUpdate(data);
    }

    /**
     * The files of the dependencies of a data that fails, near or far, before it releases them: those of a dependency
     * that failed too are the ones it kept (its own dependencies are released already).
     */
    List<String> failureSources(DataType data) {
        Set<String> paths = new LinkedHashSet<>();
        ++walk;
        data.walk = walk;
        stack.clear();
        data.getDependencies().forEach(this::visit);
        while (!stack.isEmpty()) {
            DataType dependency = stack.remove(stack.size() - 1);
            paths.addAll(dependency.sourcePaths());
            paths.addAll(dependency.failureSources);
            dependency.getDependencies().forEach(this::visit);
        }
        return List.copyOf(paths);
    }

    /**
     * Path of a dependency cycle going through the data ("A -> B -> A"), or null. Such data would wait for each other
     * forever. A reload copy is checked as the data it replaces (its dependencies are the same).
     */
    static String findCycle(DataType data) {
        DataType root = data.reloadOf != null ? data.reloadOf : data;
        List<DataType> path = new ArrayList<>();
        path.add(root);

        if (!reaches(root, root, path, new HashSet<>()))
            return null;

        StringBuilder text = new StringBuilder();
        for (DataType step : path) {
            if (text.length() > 0)
                text.append(" -> ");
            text.append(step.getClass().getSimpleName()).append(' ').append(step.getDataName());
        }
        return text.toString();
    }

    // Depth-first search of target among the dependencies of current; path ends with target when found
    private static boolean reaches(DataType current, DataType target, List<DataType> path, Set<DataType> visited) {
        for (DataType dependency : current.getDependencies()) {
            if (dependency == target) {
                path.add(dependency);
                return true;
            }

            if (!visited.add(dependency))
                continue;

            path.add(dependency);
            if (reaches(dependency, target, path, visited))
                return true;
            path.remove(path.size() - 1);
        }

        return false;
    }

    // A wanted data references its dependencies (known once preloaded), so they are loaded without being listed
    void acquire(DataType data) {
        for (DataType dependency : data.getDependencies()) {
            if (!data.acquiredDependencies.contains(dependency)) {
                data.acquiredDependencies.add(dependency);
                addDependent(dependency, data);
                // Known as held before its update asks whether it is wanted
                dependency.holders.add(data);
                resources.addReferenceAndUpdate(dependency, data.dependencyReference());
                if (data.urgent || (data.reloadOf != null && data.reloadOf.urgent))
                    resources.makeUrgent(dependency);
            }
        }

        DataType self = data.reloadOf != null ? data.reloadOf : data;
        for (DataType dependency : data.getLooseDependencies()) {
            if (dependency == self || data.acquiredLoose.contains(dependency))
                continue;
            data.acquiredLoose.add(dependency);
            dependency.holders.add(data);
            resources.addReferenceAndUpdate(dependency, data.looseReference());
            if (data.urgent || (data.reloadOf != null && data.reloadOf.urgent))
                resources.makeUrgent(dependency);
        }
    }

    void release(DataType data) {
        if (!data.acquiredDependencies.isEmpty()) {
            List<DataType> released = new ArrayList<>(data.acquiredDependencies);
            data.acquiredDependencies.clear();
            for (DataType dependency : released) {
                dependency.dependents.remove(data);
                dependency.holders.remove(data);
                resources.removeReferenceAndUpdate(dependency, data.dependencyReference());
            }
        }

        if (!data.acquiredLoose.isEmpty()) {
            List<DataType> released = new ArrayList<>(data.acquiredLoose);
            data.acquiredLoose.clear();
            for (DataType dependency : released) {
                dependency.holders.remove(data);
                resources.removeReferenceAndUpdate(dependency, data.looseReference());
            }
        }
    }

    // The copy is committed: the links of each one become those of the other (the same reference names), the copy then
    // releases the previous ones
    void swapLinks(DataType data, DataType copy) {
        for (DataType dependency : data.acquiredDependencies)
            dependency.dependents.remove(data);
        swapLinks(data, data.acquiredDependencies, copy, copy.acquiredDependencies);
        for (DataType dependency : data.acquiredDependencies)
            addDependent(dependency, data);
        swapLinks(data, data.acquiredLoose, copy, copy.acquiredLoose);
    }

    private static void swapLinks(DataType data, List<DataType> ofData, DataType copy, List<DataType> ofCopy) {
        List<DataType> previous = new ArrayList<>(ofData);
        ofData.clear();
        ofData.addAll(ofCopy);
        ofCopy.clear();
        ofCopy.addAll(previous);
        for (DataType dependency : ofData)
            dependency.holders.set(dependency.holders.indexOf(copy), data);
        for (DataType dependency : ofCopy)
            dependency.holders.set(dependency.holders.indexOf(data), copy);
    }

    // A copy is not told: it waits for its dependencies to finish their own reload (isReady)
    private static void addDependent(DataType dependency, DataType dependent) {
        if (dependent.reloadOf == null && !dependency.dependents.contains(dependent))
            dependency.dependents.add(dependent);
    }

    void waitFor(DataType data) {
        for (DataType dependency : data.getDependencies()) {
            if (!isReady(dependency) && !dependency.waiters.contains(data))
                dependency.waiters.add(data);
            looseClosureSettled(dependency, data, true);
        }

        if (!data.waitingDependencies) {
            data.waitingDependencies = true;
            waiting.add(data);
            // What waits for this one in a loose closure looks again: it may be what this one now waits for
            wakeLooseWaiters(data);
        }
    }

    void stopWaiting(DataType data) {
        if (data.waitingDependencies) {
            data.waitingDependencies = false;
            waiting.remove(data);
        }
    }

    void wakeWaiters(DataType loaded) {
        for (DataType waiter : loaded.waiters) {
            if (waiter.waitingDependencies)
                resources.enqueueUpdate(waiter);
        }

        loaded.waiters.clear();
        wakeLooseWaiters(loaded);
    }

    // The data is loaded or failed: what waited for it as a member of a loose closure looks again
    void wakeLooseWaiters(DataType settled) {
        for (DataType waiter : settled.looseWaiters) {
            if (waiter.waitingDependencies)
                resources.enqueueUpdate(waiter);
        }

        settled.looseWaiters.clear();
    }
}
