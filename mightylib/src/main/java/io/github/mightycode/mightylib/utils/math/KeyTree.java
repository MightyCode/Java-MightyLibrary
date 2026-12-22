package io.github.mightycode.mightylib.utils.math;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A tree whose nodes are found by their key, each with its value and its parent.
 */
public final class KeyTree<K, V>  {
    public final K NoRoot;
    private final ArrayList<K> keys;
    private final ArrayList<KeyTreeNode<K, V>> values;
    // The nodes as given: read at each sound a script plays
    private final List<KeyTreeNode<K, V>> view;

    public KeyTree(){
        NoRoot = null;
        keys = new ArrayList<>();
        values = new ArrayList<>();
        view = Collections.unmodifiableList(values);
    }

    public KeyTreeNode<K, V> addNewNode(K predecessor, K currentKey, V value){
        if (keys.contains(currentKey))
            return null;

        KeyTreeNode<K, V> parent = null;
        for (KeyTreeNode<K, V> node : values){
            if (node.getKey().equals(predecessor)){
                parent = node;
                break;
            }
        }

        KeyTreeNode<K, V> result = null;

        if (predecessor == NoRoot){
            result = new KeyTreeNode<>(null, currentKey, value);
            values.add(result);
            keys.add(currentKey);
        } else if (parent != null){
            result = new KeyTreeNode<>(parent, currentKey, value);
            values.add(result);
            keys.add(currentKey);
        }

        return result;
    }

    public KeyTreeNode<K, V> getNode(K key){
        // Indexed: searched at each sound played once, no iterator allocated
        for (int i = 0; i < values.size(); ++i){
            KeyTreeNode<K, V> node = values.get(i);
            if (node.getKey().equals(key))
                return node;
        }

        return null;
    }

    // The nodes in the order they were added (a parent before its children)
    public List<KeyTreeNode<K, V>> nodes(){
        return view;
    }

    // Its size, then one line per node
    public String describe(String nameOfObjet){
        StringBuilder text = new StringBuilder("Size of ").append(nameOfObjet).append(" : ").append(keys.size());
        for (KeyTreeNode<K, V> node : values)
            text.append("\n-> ").append(node.describe());
        return text.toString();
    }
}
