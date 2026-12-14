package io.github.mightycode.mightylib.sounds;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

// The nodes of the gain tree whose sources follow the pause of the time of the game, for both sound services: the
// sources playing under them are paused when the game pauses, and only those are played on when it resumes
final class GameTimeSounds {
    private final GainTree tree;
    private final Set<String> nodes = new HashSet<>();
    private final List<ISoundSource> pausedSources = new ArrayList<>();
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

    // The pause of the time of the game at this tick: its changes pause or play on the sources under the nodes
    void update(boolean gamePaused, List<? extends ISoundSource> sources) {
        if (gamePaused == paused)
            return;
        paused = gamePaused;
        if (gamePaused) {
            for (ISoundSource source : sources) {
                if (source.isPlaying() && follows(source.getGainNodeName())) {
                    source.pause();
                    pausedSources.add(source);
                }
            }
        } else {
            // A source deleted meanwhile (released, scene changed) is not in the list any more
            for (ISoundSource source : pausedSources) {
                if (source.inPause() && sources.contains(source))
                    source.play();
            }
            pausedSources.clear();
        }
    }

    // The sources are deleted: nothing to play on
    void clear() {
        pausedSources.clear();
    }
}
