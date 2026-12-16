package io.github.mightycode.mightylib.utils.math;

/**
 * A node of a KeyTree: its key, its value, its parent and its children.
 */
public final class KeyTreeNode<K, V> {
    private final K key;
    private V value;

    private final KeyTreeNode<K, V> parent;

    public KeyTreeNode(KeyTreeNode<K, V> parent, K key, V value){
        this.parent = parent;
        this.key = key;
        this.value = value;
    }

    public K getKey(){
        return key;
    }

    public V getValue(){
        return value;
    }

    public void setValue(V value){
        this.value = value;
    }

    public KeyTreeNode<K, V> parent(){
        return parent;
    }

    public String describe(){
        return key + " : " + value + (parent != null ? " child of " + parent.getKey() : "");
    }
}
