package io.github.mightycode.mightylib.entities;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// The entities of a world by a key (name, identifier), each list in the order of addition to the world. A key keeps
// its list once made, emptied or not: no allocation when an entity leaves and another comes back under that key.
final class OrderedIndex<K> {
    private final Map<K, ArrayList<Entity>> lists = new HashMap<>();

    void add(K key, Entity entity) {
        ArrayList<Entity> list = lists.computeIfAbsent(key, ignored -> new ArrayList<>(1));
        int index = list.size();
        // Entities come in their order, except a renamed one
        while (index > 0 && list.get(index - 1).order() > entity.order())
            --index;
        list.add(index, entity);
    }

    void remove(K key, Entity entity) {
        ArrayList<Entity> list = lists.get(key);
        if (list != null)
            list.remove(entity);
    }

    Entity first(K key) {
        ArrayList<Entity> list = lists.get(key);
        return list == null || list.isEmpty() ? null : list.get(0);
    }

    // Adds the entities of the key to out, in their order; returns their number
    int all(K key, List<? super Entity> out) {
        ArrayList<Entity> list = lists.get(key);
        if (list == null)
            return 0;
        for (int i = 0; i < list.size(); ++i)
            out.add(list.get(i));
        return list.size();
    }

    void clear() {
        for (ArrayList<Entity> list : lists.values())
            list.clear();
    }
}
