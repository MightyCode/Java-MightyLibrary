package io.github.mightycode.mightylib.tweaks;

import io.github.mightycode.mightylib.main.Engine;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

// What the debug window of the tweaks shows, without GL, in two zones: the hierarchy (the nodes of the tree, unfolded
// or not) and the inspector (the entries of the node chosen, then a section by node under it, folded or not). The
// node chosen is kept by its path: when it goes (a group closed), the nearest parent still there is shown, and the
// node is found again when a node of the same path comes back. A search keeps the paths to the entries found, unfolded,
// and the entries found; cleared, the folds of before are back. Each zone has its first row shown. The state (node
// chosen, folds, search, place of the separator) reads and writes as JSON. Main thread of the engine
final class TweakInspectorModel {
    static final float DEFAULT_SPLIT = 0.35f;
    static final float MIN_SPLIT = 0.15f;
    static final float MAX_SPLIT = 0.7f;

    // A row of the hierarchy: a node at its depth (0 for a section)
    static final class NodeRow {
        final TweakTree.Node node;
        final int depth;
        final boolean unfolded;

        NodeRow(TweakTree.Node node, int depth, boolean unfolded) {
            this.node = node;
            this.depth = depth;
            this.unfolded = unfolded;
        }

        boolean hasChildren() {
            return !node.children().isEmpty();
        }
    }

    // A row of the inspector: the header of the section of a node, or an entry; depth 0 for the node shown
    static final class EntryRow {
        final TweakTree.Node section;
        final ITweakEntry entry;
        final int depth;
        final boolean folded;

        EntryRow(TweakTree.Node section, ITweakEntry entry, int depth, boolean folded) {
            this.section = section;
            this.entry = entry;
            this.depth = depth;
            this.folded = folded;
        }

        boolean isSection() {
            return entry == null;
        }
    }

    private final TweakTree tree;
    // The path chosen, kept when its node goes
    private String chosen = TweakTree.SETTINGS;
    private TweakTree.Node shown;
    // The nodes unfolded in the hierarchy, the sections folded in the inspector, by path
    private final Set<String> unfolded = new LinkedHashSet<>(List.of(TweakTree.SETTINGS, TweakTree.OBJECTS));
    private final Set<String> folded = new LinkedHashSet<>();
    private float split = DEFAULT_SPLIT;

    private List<NodeRow> nodeRows = Collections.emptyList();
    private List<EntryRow> entryRows = Collections.emptyList();
    private int firstNode;
    private int firstEntry;
    // Raised when the rows change: the view builds its rows again
    private int layout;

    TweakInspectorModel(Engine engine) {
        this(new TweakTree(engine));
    }

    TweakInspectorModel(TweakTree tree) {
        this.tree = tree;
        tree.update();
        layOut();
    }

    TweakTree tree() {
        return tree;
    }

    // Reads the set of the entries again: the rows are laid out again when it changed; true then. Allocates nothing
    // otherwise. The counts of the values changed are taken again
    boolean refresh() {
        boolean built = tree.update();
        tree.countChanges();
        if (built)
            layOut();
        return built;
    }

    // ---- Choice ----

    String chosenPath() {
        return chosen;
    }

    // The node shown by the inspector: the one chosen, or its nearest parent still there
    TweakTree.Node shown() {
        return shown;
    }

    // Chooses the node of this path (its parents unfolded to show it); a path without node shows its nearest parent
    void choose(String path) {
        chosen = path;
        for (String parent = TweakTree.ParentPath(path); parent != null; parent = TweakTree.ParentPath(parent))
            unfolded.add(parent);
        firstEntry = 0;
        layOut();
    }

    // ---- Folds ----

    boolean isUnfolded(String path) {
        return unfolded.contains(path);
    }

    // Folds or unfolds a node of the hierarchy (during a search, every path shown stays unfolded)
    void toggleNode(String path) {
        if (!unfolded.remove(path))
            unfolded.add(path);
        layOut();
    }

    boolean isFolded(String path) {
        return folded.contains(path);
    }

    // Folds or unfolds a section of the inspector
    void toggleSection(String path) {
        if (!folded.remove(path))
            folded.add(path);
        layOut();
    }

    // ---- Search ----

    String search() {
        return tree.searchText();
    }

    void setSearch(String text) {
        String before = tree.searchText();
        tree.search(text);
        if (!before.equals(tree.searchText())) {
            firstNode = 0;
            firstEntry = 0;
            layOut();
        }
    }

    // ---- Separator ----

    // The width of the hierarchy, a part of the window
    float split() {
        return split;
    }

    void setSplit(float split) {
        this.split = Float.isFinite(split) ? Math.max(MIN_SPLIT, Math.min(MAX_SPLIT, split)) : DEFAULT_SPLIT;
    }

    // ---- Rows ----

    List<NodeRow> nodeRows() {
        return nodeRows;
    }

    List<EntryRow> entryRows() {
        return entryRows;
    }

    int firstNode() {
        return firstNode;
    }

    int firstEntry() {
        return firstEntry;
    }

    int layout() {
        return layout;
    }

    // Moves the first row shown of the hierarchy, kept so that its last rows fill the zone; true when moved
    boolean scrollNodes(int delta, int visibleRows) {
        int moved = ClampFirst(firstNode + delta, nodeRows.size(), visibleRows);
        if (moved == firstNode)
            return false;
        firstNode = moved;
        ++layout;
        return true;
    }

    // Same for the inspector
    boolean scrollEntries(int delta, int visibleRows) {
        int moved = ClampFirst(firstEntry + delta, entryRows.size(), visibleRows);
        if (moved == firstEntry)
            return false;
        firstEntry = moved;
        ++layout;
        return true;
    }

    // The first rows kept in their list (a zone of visibleRows rows)
    void clampScroll(int visibleNodes, int visibleEntries) {
        int nodes = ClampFirst(firstNode, nodeRows.size(), visibleNodes);
        int entries = ClampFirst(firstEntry, entryRows.size(), visibleEntries);
        if (nodes != firstNode || entries != firstEntry) {
            firstNode = nodes;
            firstEntry = entries;
            ++layout;
        }
    }

    static int ClampFirst(int first, int rows, int visibleRows) {
        return Math.max(0, Math.min(first, rows - Math.max(1, visibleRows)));
    }

    private void layOut() {
        shown = nearest(chosen);

        List<NodeRow> nodes = new ArrayList<>();
        for (TweakTree.Node root : tree.roots())
            addNode(nodes, root, 0);
        nodeRows = Collections.unmodifiableList(nodes);

        List<EntryRow> entries = new ArrayList<>();
        addEntries(entries, shown, 0, false);
        entryRows = Collections.unmodifiableList(entries);

        firstNode = ClampFirst(firstNode, nodeRows.size(), 1);
        firstEntry = ClampFirst(firstEntry, entryRows.size(), 1);
        ++layout;
    }

    // The node of the path, else its nearest parent still there
    private TweakTree.Node nearest(String path) {
        for (String current = path; current != null; current = TweakTree.ParentPath(current)) {
            TweakTree.Node node = tree.find(current);
            if (node != null)
                return node;
        }
        return tree.settings();
    }

    private void addNode(List<NodeRow> rows, TweakTree.Node node, int depth) {
        boolean searching = tree.isSearching();
        if (searching && node.found() == 0 && !node.isSection())
            return;
        boolean open = searching || unfolded.contains(node.path());
        rows.add(new NodeRow(node, depth, open));
        if (!open)
            return;
        for (TweakTree.Node child : node.children())
            addNode(rows, child, depth + 1);
    }

    // The entries of the node found, then a section by child (folded: its header only, but during a search), down the
    // tree
    private void addEntries(List<EntryRow> rows, TweakTree.Node node, int depth, boolean header) {
        boolean searching = tree.isSearching();
        if (header) {
            // A search shows every entry found
            boolean closed = !searching && folded.contains(node.path());
            rows.add(new EntryRow(node, null, depth, closed));
            if (closed)
                return;
        }
        List<ITweakEntry> own = node.entries();
        for (int i = 0; i < own.size(); ++i) {
            if (node.isFound(i))
                rows.add(new EntryRow(node, own.get(i), depth, false));
        }
        for (TweakTree.Node child : node.children()) {
            if (!searching || child.found() > 0)
                addEntries(rows, child, depth + 1, true);
        }
    }

    // ---- State ----

    // The node chosen, the folds, the search and the separator
    JSONObject toJson() {
        return new JSONObject()
                .put("chosen", chosen)
                .put("unfolded", new JSONArray(unfolded))
                .put("folded", new JSONArray(folded))
                .put("search", tree.searchText())
                .put("split", (double) split);
    }

    /**
     * Takes back a state written by {@link #toJson()}; the fields missing keep their value.
     * @throws JSONException for a text that is not such a state (nothing changed)
     */
    void read(String text) {
        JSONObject json = new JSONObject(text);
        String chosenPath = json.optString("chosen", chosen);
        List<String> unfoldedPaths = strings(json, "unfolded", unfolded);
        List<String> foldedPaths = strings(json, "folded", folded);
        String searchText = json.optString("search", tree.searchText());
        double splitValue = json.optDouble("split", split);

        unfolded.clear();
        unfolded.addAll(unfoldedPaths);
        folded.clear();
        folded.addAll(foldedPaths);
        setSplit((float) splitValue);
        tree.search(searchText);
        firstNode = 0;
        firstEntry = 0;
        choose(chosenPath);
    }

    private static List<String> strings(JSONObject json, String key, Set<String> fallback) {
        if (!json.has(key))
            return new ArrayList<>(fallback);
        JSONArray array = json.getJSONArray(key);
        List<String> values = new ArrayList<>();
        for (int i = 0; i < array.length(); ++i)
            values.add(array.getString(i));
        return values;
    }
}
