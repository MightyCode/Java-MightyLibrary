package io.github.mightycode.mightylib.sounds;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

// The nodes of the gain tree whose sources follow the pause of the time of the game, for both sound services: the
// sources playing under them are paused when the game pauses, and only those are played on when it resumes; the
// delay of a source already waiting under them when the game pauses does not run during the pause (a sound started
// during the pause plays)
final class GameTimeSounds {
    private final GainTree tree;
    private final Set<String> nodes = new HashSet<>();
    private final List<ISoundSource> pausedSources = new ArrayList<>();
    // Waiting for their delay when the game paused: the delay stops until the end of the pause
    private final Set<ISoundSource> heldSources = Collections.newSetFromMap(new IdentityHashMap<>());
    private boolean paused;

    GameTimeSounds(GainTree tree) {
        this.tree = tree;
    }

    // False for an unknown node
    boolean set(String name, boolean follows) {
        if (!tree.has(name))
            return false;
        if (follows)
            nodes.add(name);
        else
            nodes.remove(name);
        return true;
    }

    // The node or one of its ancestors follows the time of the game
    boolean follows(String name) {
        return !nodes.isEmpty() && tree.isUnder(name, nodes);
    }

    // The delay of this waiting source does not run: it was waiting under a node that follows the game when it paused
    boolean holds(ISoundSource source) {
        return !heldSources.isEmpty() && heldSources.contains(source);
    }

    // The pause of the time of the game at this tick: its changes pause or play on the sources under the nodes
    void update(boolean gamePaused, List<? extends ISoundSource> sources) {
        if (gamePaused == paused)
            return;
        paused = gamePaused;
        if (gamePaused) {
            for (ISoundSource source : sources) {
                if (!follows(source.getGainNodeName()))
                    continue;
                // By its state: a source still waiting or released has no OpenAL name to query
                String state = source.state();
                if ("playing".equals(state)) {
                    source.pause();
                    pausedSources.add(source);
                } else if ("waiting".equals(state)) {
                    heldSources.add(source);
                }
            }
        } else {
            // A source deleted meanwhile (released, scene changed) is not in the list any more: checked before its
            // state, its OpenAL name may be deleted
            for (ISoundSource source : pausedSources) {
                if (sources.contains(source) && "paused".equals(source.state()))
                    source.play();
            }
            pausedSources.clear();
            heldSources.clear();
        }
    }

    // The sources are deleted: nothing to play on
    void clear() {
        pausedSources.clear();
        heldSources.clear();
    }
}
