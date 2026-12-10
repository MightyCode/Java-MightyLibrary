package io.github.mightycode.mightylib.tweaks;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.utils.enginecommand.internal.DebugHttpServer;
import org.json.JSONObject;

import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

// The values of the global tweaks changed in one engine: a slot by tweak number, null for the default. The slots are
// changed in place on the thread of the engine; the array is copied when a slot is added or dropped (rare: the first
// change, a reset), so that a slot made on another thread is published whole. And the groups of instance tweaks
// created on its main thread, weakly, under unique names, and the version of the set of its entries
final class EngineTweaks {
    private static final TweakValue[] NONE = new TweakValue[0];
    // Events of the HTTP debug server: a value changed (id, value, changed), the tree to read again (version)
    static final String TOPIC_CHANGED = "tweaks.changed";
    static final String TOPIC_TREE = "tweaks.tree";

    private final List<WeakReference<TweakGroup>> groups = new ArrayList<>();
    // The references of the groups forgotten without close: the set changed
    private final ReferenceQueue<TweakGroup> collected = new ReferenceQueue<>();
    // Raised at each group listed or dropped and each entry declared in a listed group: the debug tools build their
    // tree again only when it moves (with the version of the globals, TweakRegistry.Version)
    private final AtomicInteger version = new AtomicInteger();
    // The engine of this state, set by the first call of of (the events of its HTTP debug server)
    private volatile Engine engine;

    private volatile TweakValue[] slots = NONE;
    // The file of the changes (debug mode, from the start to the shutdown of the engine), null without
    private volatile TweakFile file;
    // The debug window of the tweaks, null when closed (main thread of the engine)
    private TweakWindowView window;
    // The tree read by the commands of the engine, made at the first (main thread of the engine)
    private TweakTree commandTree;

    // The state of the engine, made at the first call (attachment of the engine: no allocation once made)
    static EngineTweaks of(Engine engine) {
        EngineTweaks state = MainAccess.engine().attachment(engine, EngineTweaks.class, EngineTweaks::new);
        if (state.engine == null)
            state.engine = engine;
        return state;
    }

    TweakValue slot(int index) {
        TweakValue[] current = slots;
        return index < current.length ? current[index] : null;
    }

    // The slot of the tweak, made as a copy of the default when the engine has none
    TweakValue writableSlot(int index, TweakValue defaultValue) {
        TweakValue slot = slot(index);
        if (slot != null)
            return slot;

        synchronized (this) {
            TweakValue[] current = slots;
            if (index < current.length && current[index] != null)
                return current[index];

            TweakValue[] grown = Arrays.copyOf(current, Math.max(current.length, index + 1));
            grown[index] = defaultValue.copy();
            slots = grown;
            return grown[index];
        }
    }

    // Publishes a slot made whole (null drops it), from any thread
    synchronized void putSlot(int index, TweakValue value) {
        TweakValue[] current = slots;
        TweakValue[] copy = Arrays.copyOf(current, Math.max(current.length, index + 1));
        copy[index] = value;
        slots = copy;
    }

    synchronized void dropSlot(int index) {
        TweakValue[] current = slots;
        if (index >= current.length || current[index] == null)
            return;
        TweakValue[] copy = current.clone();
        copy[index] = null;
        slots = copy;
    }

    // Lists the group; gives its name, unique among the groups alive (the name asked, then #2, #3...)
    synchronized String register(TweakGroup group, String name) {
        List<TweakGroup> alive = groups();
        String unique = name;
        for (int suffix = 2; isTaken(alive, unique); ++suffix)
            unique = name + "#" + suffix;

        groups.add(new WeakReference<>(group, collected));
        treeMoved();
        return unique;
    }

    private static boolean isTaken(List<TweakGroup> alive, String name) {
        for (TweakGroup group : alive) {
            if (group.name().equals(name))
                return true;
        }
        return false;
    }

    synchronized void unregister(TweakGroup group) {
        groups.removeIf(reference -> {
            TweakGroup listed = reference.get();
            return listed == null || listed == group;
        });
        treeMoved();
    }

    // An entry declared in a listed group
    void touch() {
        treeMoved();
    }

    // The set of the groups or of their entries changed: the pages of the HTTP debug server read the tree again
    private void treeMoved() {
        int moved = version.incrementAndGet();
        DebugHttpServer web = listening(TOPIC_TREE);
        if (web != null)
            web.publish(TOPIC_TREE, new JSONObject().put("version", moved));
    }

    // The HTTP debug server of the engine when a page listens to the topic, else null. Allocates nothing
    private DebugHttpServer listening(String topic) {
        Engine owner = engine;
        if (owner == null)
            return null;
        DebugHttpServer web = MainAccess.engine().webServer(owner);
        return web != null && web.wants(topic) ? web : null;
    }

    // The version of the set of the groups and of their entries; a group forgotten since moves it. Allocates nothing
    // when nothing changed
    int version() {
        if (collected.poll() != null) {
            while (collected.poll() != null) {
                // Drained: the version moves once for them all
            }
            version.incrementAndGet();
        }
        return version.get();
    }

    // The groups still reachable, in their order of creation (the others forgotten)
    synchronized List<TweakGroup> groups() {
        List<TweakGroup> alive = new ArrayList<>();
        groups.removeIf(reference -> {
            TweakGroup group = reference.get();
            if (group == null)
                return true;
            alive.add(group);
            return false;
        });
        return alive;
    }


    // The group whose name is the longest prefix of the identifier of an entry ("entities.player#2.speed"), null when
    // none: a dotted name wins over a shorter one ("a.b" over "a" for "a.b.c")
    synchronized TweakGroup groupOf(String id) {
        TweakGroup found = null;
        for (TweakGroup group : groups()) {
            String name = group.name();
            if (id.length() > name.length() + 1 && id.startsWith(name) && id.charAt(name.length()) == '.'
                    && (found == null || name.length() > found.name().length()))
                found = group;
        }
        return found;
    }

    // After each change of a value of this engine, on its thread: the file of the changes follows them, and the pages
    // of the HTTP debug server
    void changed(Tweak<?> tweak) {
        TweakFile current = file;
        if (current != null)
            current.changed(tweak);
        DebugHttpServer web = listening(TOPIC_CHANGED);
        if (web != null) {
            Engine owner = engine;
            web.publish(TOPIC_CHANGED, new JSONObject().put("id", tweak.id()).put("value", tweak.textFor(owner))
                    .put("changed", tweak.isChangedFor(owner)));
        }
    }

    TweakFile file() {
        return file;
    }

    void setFile(TweakFile file) {
        this.file = file;
    }

    // The tree of the commands, built again when the set changed, the values changed counted
    TweakTree commandTree(Engine engine) {
        if (commandTree == null)
            commandTree = new TweakTree(engine);
        commandTree.update();
        commandTree.countChanges();
        return commandTree;
    }

    TweakWindowView window() {
        return window;
    }

    void setWindow(TweakWindowView window) {
        this.window = window;
    }
}
