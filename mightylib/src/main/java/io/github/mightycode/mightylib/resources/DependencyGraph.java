package io.github.mightycode.mightylib.resources;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Links between the data: a wanted data references its dependencies (so they are loaded without being listed) and
 * waits for them to be ready before its own load. Main thread only.
 * <p>
 * A loose dependency is referenced too but never waited for by its data, so that a cycle is allowed (a script that
 * creates entities of a script that creates entities of the first). Such a reference alone keeps nothing: a data is
 * wanted through them only while a chain of them comes from a data wanted otherwise ({@link #isRooted}); a cycle
 * nothing else wants is unloaded. What waits for a data waits for the loose closure of that data too.
 */
class DependencyGraph {
    private final Resources resources;
    // Data waiting for their dependencies (the urgent ones are counted for finishedCurrentLoading)
    private final Set<DataType> waiting = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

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
            if (!isReady(dependency) || !looseClosureSettled(dependency, null))
                return false;
        }

        return true;
    }

    // The walks of the loose links: each data met once (DataType.walk), no allocation once the stack grew
    private int walk;
    private final ArrayList<DataType> stack = new ArrayList<>();

    /**
     * True when every data reached from this one through loose dependencies is loaded or failed (the one that uses it
     * says so then): nothing still being read. With a waiter, it is told when each one that is not settles.
     */
    private boolean looseClosureSettled(DataType from, DataType waiter) {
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
                if (!member.isLoaded() && !member.failed) {
                    settled = false;
                    if (waiter == null) {
                        stack.clear();
                        return false;
                    }
                    if (!member.looseWaiters.contains(waiter))
                        member.looseWaiters.add(waiter);
                }
                stack.add(member);
            }
        }
        return settled;
    }

    // Referenced otherwise than by loose dependencies
    private static boolean hasOwnReference(DataType data) {
        return data.references.size() > data.looseReferences;
    }

    /**
     * True when the data is referenced otherwise than by loose dependencies, or when a chain of loose references
     * comes to it from such a data: the loose references of a cycle nothing else wants keep nothing.
     */
    boolean isRooted(DataType data) {
        if (hasOwnReference(data))
            return true;
        if (data.looseHolders.isEmpty())
            return false;
        ++walk;
        data.walk = walk;
        stack.clear();
        stack.add(data);
        while (!stack.isEmpty()) {
            DataType current = stack.remove(stack.size() - 1);
            for (DataType holder : current.looseHolders) {
                // A reload copy holds for its data, while it is its current copy
                DataType real = holder;
                if (holder.reloadOf != null) {
                    if (holder.reloadOf.reloadCopy != holder)
                        continue;
                    real = holder.reloadOf;
                }
                if (real.walk == walk || real.deleteWanted)
                    continue;
                real.walk = walk;
                if (hasOwnReference(real)) {
                    stack.clear();
                    return true;
                }
                stack.add(real);
            }
        }
        return false;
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
            // Known as held before its update asks whether it is wanted
            dependency.looseHolders.add(data);
            ++dependency.looseReferences;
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
                resources.removeReferenceAndUpdate(dependency, data.dependencyReference());
            }
        }

        if (!data.acquiredLoose.isEmpty()) {
            List<DataType> released = new ArrayList<>(data.acquiredLoose);
            data.acquiredLoose.clear();
            for (DataType dependency : released) {
                dependency.looseHolders.remove(data);
                --dependency.looseReferences;
                // Its update asks whether it is still wanted: the rest of a cycle follows, one release at a time
                resources.removeReferenceAndUpdate(dependency, data.looseReference());
            }
        }
    }

    // The copy is committed: the loose references of each one become those of the other (the same reference names),
    // the copy then releases the previous ones
    void swapLoose(DataType data, DataType copy) {
        List<DataType> previous = new ArrayList<>(data.acquiredLoose);
        data.acquiredLoose.clear();
        data.acquiredLoose.addAll(copy.acquiredLoose);
        copy.acquiredLoose.clear();
        copy.acquiredLoose.addAll(previous);
        for (DataType dependency : data.acquiredLoose)
            dependency.looseHolders.set(dependency.looseHolders.indexOf(copy), data);
        for (DataType dependency : copy.acquiredLoose)
            dependency.looseHolders.set(dependency.looseHolders.indexOf(data), copy);
    }

    // A copy is not told: it waits for its dependencies to finish their own reload (isReady)
    static void addDependent(DataType dependency, DataType dependent) {
        if (dependent.reloadOf == null && !dependency.dependents.contains(dependent))
            dependency.dependents.add(dependent);
    }

    void waitFor(DataType data) {
        if (!data.waitingDependencies) {
            data.waitingDependencies = true;
            waiting.add(data);
        }

        for (DataType dependency : data.getDependencies()) {
            if (!isReady(dependency) && !dependency.waiters.contains(data))
                dependency.waiters.add(data);
            looseClosureSettled(dependency, data);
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
