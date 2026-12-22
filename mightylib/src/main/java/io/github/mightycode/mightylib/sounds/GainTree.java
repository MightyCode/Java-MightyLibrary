package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.resources.sound.SoundLoader;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.KeyTree;
import io.github.mightycode.mightylib.utils.math.KeyTreeNode;
import org.json.JSONObject;

import java.util.List;
import java.util.Set;

// The gains of the sound services: each node multiplies the gain of its sources and of its children
final class GainTree {
    // The node of the effects, when the project has one
    private static final String EFFECTS = "sfx";

    private final KeyTree<String, Float> tree = new KeyTree<>();
    // Of a sound that names none; null without node
    private final String defaultNode;
    // Another one at each change: the gain of a node kept by its reader is still right
    private int version;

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

    // Product of the values of the node and its ancestors (1 for an unknown node)
    float gain(String name) {
        float gain = 1.0f;
        KeyTreeNode<String, Float> node = tree.getNode(name);

        while (node != null) {
            if (node.getValue() != null)
                gain *= node.getValue();

            node = node.parent();
        }

        return gain;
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

    // Clamped to [0, 1]; false if the node is unknown or keeps its value
    boolean change(String name, float value) {
        // Kept, it would be sent to the voices at each tick
        if (Float.isNaN(value))
            throw new IllegalArgumentException("The gain of the node " + name + " is not a number");
        KeyTreeNode<String, Float> node = tree.getNode(name);

        float clamped = value > 1 ? 1 : value < 0 ? 0 : value;
        if (node == null || (node.getValue() != null && clamped == node.getValue()))
            return false;

        node.setValue(clamped);
        ++version;
        return true;
    }

    int version() {
        return version;
    }

    void print() {
        Logger.Info(Logger.CATEGORY_SOUND, tree.describe("List of gains"));
    }
}
