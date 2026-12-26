package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.resources.sound.SoundLoader;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.KeyTree;
import io.github.mightycode.mightylib.utils.math.KeyTreeNode;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

// The gains of the sound services: each node multiplies the gain of its sources and of its children. It has two values,
// multiplied: the gain of the game, which fades, and the volume of the player
final class GainTree {
    // The node of the effects, when the project has one
    private static final String EFFECTS = "sfx";

    private final KeyTree<String, Float> tree = new KeyTree<>();
    // Of the player, by node: those that are not 1 only
    private final Map<String, Float> volumes = new HashMap<>();
    // Of a sound that names none; null without node
    private final String defaultNode;
    // Another one at each change: the gain of a node kept by its reader is still right
    private int version;

    // The nodes on their way to their value; one per node, few at once
    private final List<Fade> fades = new ArrayList<>();

    // The value of its node is where it goes: this one is heard meanwhile
    private static final class Fade {
        final KeyTreeNode<String, Float> node;
        final float from;
        final float seconds;
        float left;

        Fade(KeyTreeNode<String, Float> node, float from, float seconds) {
            this.node = node;
            this.from = from;
            this.seconds = seconds;
            left = seconds;
        }

        float value() {
            return node.getValue() + (from - node.getValue()) * (left / seconds);
        }
    }

    // Null content: no node, every sound keeps a gain of 1
    GainTree(JSONObject content) {
        if (content != null)
            SoundLoader.loadGainTree(content, tree);
        if (tree.getNode(EFFECTS) != null)
            defaultNode = EFFECTS;
        else
            defaultNode = tree.nodes().isEmpty() ? null : tree.nodes().get(0).getKey();
    }

    // sfx if the project has it, else the root
    String defaultNode() {
        return defaultNode;
    }

    List<KeyTreeNode<String, Float>> nodes() {
        return tree.nodes();
    }

    // Product of the two values of the node and of its ancestors (1 for an unknown node)
    float gain(String name) {
        float gain = 1.0f;
        KeyTreeNode<String, Float> node = tree.getNode(name);

        while (node != null) {
            if (node.getValue() != null)
                gain *= heard(node);
            gain *= volume(node.getKey());

            node = node.parent();
        }

        return gain;
    }

    // The node or one of its ancestors is at 0 and stays there: one that leaves 0 in a fade is heard at the next tick,
    // unless the player muted it
    boolean isSilent(String name) {
        for (KeyTreeNode<String, Float> node = tree.getNode(name); node != null; node = node.parent()) {
            if (volume(node.getKey()) == 0 || (node.getValue() != null && node.getValue() == 0 && heard(node) == 0))
                return true;
        }
        return false;
    }

    // The player's, 1 unless set
    float volume(String name) {
        return volumes.isEmpty() ? 1 : volumes.getOrDefault(name, 1f);
    }

    // Clamped to [0, 1]; false if the node is unknown
    boolean setVolume(String name, float volume) {
        if (Float.isNaN(volume))
            throw new IllegalArgumentException("The volume of the node " + name + " is not a number");
        if (!has(name))
            return false;
        float clamped = Math.min(1, Math.max(0, volume));
        if (clamped == volume(name))
            return true;
        if (clamped == 1)
            volumes.remove(name);
        else
            volumes.put(name, clamped);
        ++version;
        return true;
    }

    // The value of the game, on its way when it fades
    private float heard(KeyTreeNode<String, Float> node) {
        Fade fade = fades.isEmpty() ? null : fadeOf(node);
        return fade == null ? node.getValue() : fade.value();
    }

    private Fade fadeOf(KeyTreeNode<String, Float> node) {
        for (int i = 0; i < fades.size(); ++i) {
            if (fades.get(i).node == node)
                return fades.get(i);
        }
        return null;
    }

    boolean has(String name) {
        return name != null && tree.getNode(name) != null;
    }

    // The node or one of its ancestors is among these names
    boolean isUnder(String name, Set<String> names) {
        KeyTreeNode<String, Float> node = name != null ? tree.getNode(name) : null;
        while (node != null) {
            if (names.contains(node.getKey()))
                return true;
            node = node.parent();
        }
        return false;
    }

    // Clamped to [0, 1], reached in this time from the value of the game now, in place of the fade under way; false if the
    // node is unknown or nothing changes
    boolean change(String name, float value, float seconds) {
        // Kept, it would be sent to the voices at each tick
        if (Float.isNaN(value))
            throw new IllegalArgumentException("The gain of the node " + name + " is not a number");
        if (!(seconds >= 0) || Float.isInfinite(seconds))
            throw new IllegalArgumentException("A gain changes in a time from 0 seconds, not " + seconds);
        KeyTreeNode<String, Float> node = tree.getNode(name);
        if (node == null)
            return false;

        float clamped = value > 1 ? 1 : value < 0 ? 0 : value;
        Fade former = fadeOf(node);
        // A node without value is heard as 1
        float from = node.getValue() == null ? 1 : heard(node);
        if (former == null && node.getValue() != null && clamped == from)
            return false;

        fades.remove(former);
        node.setValue(clamped);
        if (seconds > 0 && clamped != from)
            fades.add(new Fade(node, from, seconds));
        ++version;
        return true;
    }

    // One tick of the fades, except those of the nodes held; nothing allocated
    void advance(float seconds, Predicate<String> held) {
        for (int i = fades.size() - 1; i >= 0; --i) {
            Fade fade = fades.get(i);
            if (held.test(fade.node.getKey()))
                continue;
            fade.left -= seconds;
            if (fade.left <= 0)
                fades.remove(i);
            ++version;
        }
    }

    int version() {
        return version;
    }

    void print() {
        Logger.Info(Logger.CATEGORY_SOUND, tree.describe("List of gains"));
    }
}
