package io.github.mightycode.mightylib.tweaks;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.tweaks.internal.TweaksAccess;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

// The tree of the entries an engine shows to its debug tools, deduced from the identifiers: two sections, Settings
// (the global values, a root by namespace: "demo:" > "demo:crates" > "demo:crates.physics") and Objects (the groups
// alive: "entities" > "entities.player#2"). The path of a node is a prefix of the identifiers of its entries; a node
// has its children and entries in their order of declaration, the groups by name (that of their creation changes from a
// loading of a scene to the next). Built again only when the set of the entries changes (versions of the globals and of
// the engine); the counts of the values changed and the search are computed on demand without building. Main thread of
// the engine
final class TweakTree implements TweaksAccess.ITweakTree {
    static final String SETTINGS = "@settings";
    static final String OBJECTS = "@objects";

    // "world", "world#2", "world#10"
    private static final Comparator<TweakGroup> BY_NAME = Comparator
            .comparing((TweakGroup group) -> baseName(group.name())).thenComparingInt(group -> number(group.name()))
            .thenComparing(TweakGroup::name);

    private final Engine engine;
    private final Node settings = new Node(SETTINGS, "Settings", null);
    private final Node objects = new Node(OBJECTS, "Objects", null);
    private final List<Node> roots = List.of(settings, objects);
    private final Map<String, Node> byPath = new HashMap<>();
    // Every node, children before their parent: the counts in one pass
    private final List<Node> postOrder = new ArrayList<>();
    private final List<Node> postOrderView = Collections.unmodifiableList(postOrder);
    private int globalsVersion = -1;
    private int engineVersion = -1;
    // Raised at each build: the views compare it to know the tree changed
    private int builds;
    private String search = "";

    TweakTree(Engine engine) {
        this.engine = engine;
    }

    private static String baseName(String name) {
        int sharp = name.lastIndexOf('#');
        return sharp < 0 ? name : name.substring(0, sharp);
    }

    // What follows the last '#', 1 for the first group of its name
    private static int number(String name) {
        int sharp = name.lastIndexOf('#');
        return sharp < 0 || !name.substring(sharp + 1).matches("\\d{1,9}") ? 1
                : Integer.parseInt(name.substring(sharp + 1));
    }

    // Builds the tree again when the set of the entries changed since the last build; true when built. Allocates
    // nothing otherwise
    boolean update() {
        int globals = TweakRegistry.Version();
        int groups = EngineTweaks.of(engine).version();
        if (globals == globalsVersion && groups == engineVersion)
            return false;
        globalsVersion = globals;
        engineVersion = groups;
        build();
        return true;
    }

    private void build() {
        settings.clear();
        objects.clear();
        byPath.clear();
        byPath.put(SETTINGS, settings);
        byPath.put(OBJECTS, objects);

        for (Tweak<?> tweak : TweakRegistry.Globals()) {
            String id = tweak.id();
            int colon = id.indexOf(':');
            Node namespace = child(settings, id.substring(0, colon + 1), id.substring(0, colon));
            nodeOf(namespace, id, colon + 1).entries.add(tweak);
        }
        List<TweakGroup> groups = EngineTweaks.of(engine).groups();
        groups.sort(BY_NAME);
        for (TweakGroup group : groups) {
            Node node = nodeOf(objects, group.name() + ".", 0);
            if (node.group == null)
                node.group = group;
            int local = group.name().length() + 1;
            for (ITweakEntry entry : group.entries())
                nodeOf(node, entry.id(), local).entries.add(entry);
        }

        postOrder.clear();
        addPostOrder(settings);
        addPostOrder(objects);
        ++builds;
        applySearch();
        countChanges();
    }

    // The node of the entry whose identifier is id: the parts between from and the last dot are nodes under parent
    private Node nodeOf(Node parent, String id, int from) {
        Node node = parent;
        int start = from;
        for (int dot = id.indexOf('.', start); dot >= 0; dot = id.indexOf('.', start)) {
            node = child(node, id.substring(0, dot), id.substring(start, dot));
            start = dot + 1;
        }
        return node;
    }

    private Node child(Node parent, String path, String name) {
        Node node = byPath.get(path);
        if (node == null) {
            node = new Node(path, name, parent);
            parent.children.add(node);
            byPath.put(path, node);
        }
        return node;
    }

    private void addPostOrder(Node node) {
        for (Node child : node.children)
            addPostOrder(child);
        postOrder.add(node);
    }

    // ---- Reading ----

    Node settings() {
        return settings;
    }

    Node objects() {
        return objects;
    }

    // The two sections, Settings then Objects
    @Override
    public List<Node> roots() {
        return roots;
    }

    // The node of this path ("demo:crates", "world#2", SETTINGS), null when none
    @Override
    public Node find(String path) {
        return byPath.get(path);
    }

    // The number of builds of this tree: changes when the nodes or their entries changed
    int builds() {
        return builds;
    }

    // The version of the set of the entries built: the same for two trees of the same set, whatever their builds
    // (both versions only go up: their sum moves with either)
    @Override
    public int version() {
        return globalsVersion + engineVersion;
    }

    // Every node of the tree, children before their parent
    List<Node> nodes() {
        return postOrderView;
    }

    // The entries under the node, its own then those of its children, in order
    @Override
    public List<ITweakEntry> entriesUnder(TweaksAccess.ITweakNode node) {
        List<ITweakEntry> all = new ArrayList<>();
        collect((Node) node, all);
        return all;
    }

    private static void collect(Node node, List<ITweakEntry> all) {
        all.addAll(node.entries);
        for (Node child : node.children)
            collect(child, all);
    }

    // The path of the parent of a node: "demo:crates.physics" > "demo:crates" > "demo:" > SETTINGS,
    // "entities.player#2" > "entities" > OBJECTS; null for a section
    static String ParentPath(String path) {
        if (path.equals(SETTINGS) || path.equals(OBJECTS))
            return null;
        int colon = path.indexOf(':');
        if (colon == path.length() - 1)
            return SETTINGS;
        int dot = path.lastIndexOf('.');
        if (dot > colon)
            return path.substring(0, dot);
        return colon >= 0 ? path.substring(0, colon + 1) : OBJECTS;
    }

    // ---- Changes ----

    // Counts the values changed under each node (the values change without a build); the total. Allocates nothing
    int countChanges() {
        for (int i = 0; i < postOrder.size(); ++i) {
            Node node = postOrder.get(i);
            int changed = 0;
            for (int e = 0; e < node.entries.size(); ++e) {
                ITweakEntry entry = node.entries.get(e);
                if (entry instanceof Tweak && ((Tweak<?>) entry).isChanged())
                    ++changed;
            }
            for (int c = 0; c < node.children.size(); ++c)
                changed += node.children.get(c).changed;
            node.changed = changed;
        }
        return settings.changed + objects.changed;
    }

    // ---- Search ----

    // Keeps the entries whose identifier or description contains the text, case ignored ("" keeps every entry); the
    // number of entries found
    int search(String text) {
        search = text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
        return applySearch();
    }

    String searchText() {
        return search;
    }

    @Override
    public boolean isSearching() {
        return !search.isEmpty();
    }

    private int applySearch() {
        for (Node node : postOrder) {
            int found = 0;
            node.matched = new boolean[node.entries.size()];
            for (int e = 0; e < node.entries.size(); ++e) {
                boolean match = matches(node.entries.get(e));
                node.matched[e] = match;
                if (match)
                    ++found;
            }
            for (Node child : node.children)
                found += child.found;
            node.found = found;
        }
        return settings.found + objects.found;
    }

    private boolean matches(ITweakEntry entry) {
        return search.isEmpty() || entry.id().toLowerCase(Locale.ROOT).contains(search)
                || entry.description().toLowerCase(Locale.ROOT).contains(search);
    }

    // A node of the tree: a section, a namespace, a part of the identifiers or a group
    static final class Node implements TweaksAccess.ITweakNode {
        private final String path;
        private final String name;
        private final Node parent;
        private final List<Node> children = new ArrayList<>();
        private final List<ITweakEntry> entries = new ArrayList<>();
        // Read by the views at each refresh: made once
        private final List<Node> childrenView = Collections.unmodifiableList(children);
        private final List<ITweakEntry> entriesView = Collections.unmodifiableList(entries);
        // The group whose name is the path, null for another node
        private TweakGroup group;
        private int changed;
        private int found;
        private boolean[] matched = new boolean[0];

        Node(String path, String name, Node parent) {
            this.path = path;
            this.name = name;
            this.parent = parent;
        }

        private void clear() {
            children.clear();
            entries.clear();
            group = null;
            changed = 0;
            found = 0;
            matched = new boolean[0];
        }

        @Override
        public String path() {
            return path;
        }

        @Override
        public String name() {
            return name;
        }

        Node parent() {
            return parent;
        }

        boolean isSection() {
            return parent == null;
        }

        // 0 for a section
        int depth() {
            int depth = 0;
            for (Node node = parent; node != null; node = node.parent)
                ++depth;
            return depth;
        }

        @Override
        public List<Node> children() {
            return childrenView;
        }

        @Override
        public List<ITweakEntry> entries() {
            return entriesView;
        }

        @Override
        public TweakGroup group() {
            return group;
        }

        // The values changed under the node (its own and its children's), at the last count
        @Override
        public int changed() {
            return changed;
        }

        // The entries found by the search under the node (every entry without search)
        @Override
        public int found() {
            return found;
        }

        // True when the entry of this index (in entries()) is found by the search
        @Override
        public boolean isFound(int entry) {
            return matched[entry];
        }

        @Override
        public String toString() {
            return path;
        }
    }
}
