package io.github.mightycode.mightylib.tweaks.internal;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.tweaks.ITweakEntry;
import io.github.mightycode.mightylib.tweaks.TweakGroup;
import io.github.mightycode.mightylib.tweaks.Tweaks;
import io.github.mightycode.mightylib.utils.internal.AccessSlot;

import java.util.List;

/** The access of the engine to the package-private members of the tweaks (AccessSlot). */
public final class TweaksAccess {
    private TweaksAccess() {}

    public interface ITweaksAccess {
        // Debug mode, at the start of the engine: reads tweaks.txt of the player folder, applies its values to the
        // tweaks declared, keeps the others for their declaration, then follows the changes of the engine
        void openFile(Engine engine, PlayerData playerData);

        // At the shutdown: the values of the file never declared are reported; the file is no more followed
        void closeFile(Engine engine);

        // The content of the file of the changes ("" without value), null when the engine has none (release mode)
        String fileText(Engine engine);

        // The absolute path of the file of the changes, null when the engine has none
        String filePath(Engine engine);

        // The debug window of the tweaks opened, or brought to the front when open; the message of the command
        // (main thread of the engine, which has a window)
        String openWindow(Engine engine);

        // The tree of the entries of the engine, built again when its set changed, the values changed counted and the
        // search applied ("" for none): the tree of the commands of the engine, on its main thread
        ITweakTree tree(Engine engine, String search);

        // Undoes TweakGroup.replace, right after it (main thread): next, the group it made, is closed, replaced is
        // listed again with its values
        void takeBack(TweakGroup replaced, TweakGroup next);
    }

    // The tree of the tweaks of an engine (sections Settings and Objects, nodes deduced from the identifiers)
    public interface ITweakTree {
        // Settings then Objects
        List<? extends ITweakNode> roots();

        // The node of this path ("demo:crates", "world#2", "@settings"), null when none
        ITweakNode find(String path);

        // The entries under the node, its own then those of its children
        List<ITweakEntry> entriesUnder(ITweakNode node);

        // The version of the set of the entries: changes when the nodes or their entries changed, the same for two
        // trees of the same set
        int version();

        boolean isSearching();
    }

    // A node of the tree: a section, a namespace, a part of the identifiers or a group
    public interface ITweakNode {
        String path();

        String name();

        // The values changed under the node
        int changed();

        // The entries found by the search under the node (every entry without search)
        int found();

        // The group whose name is the path, null for another node
        TweakGroup group();

        List<? extends ITweakNode> children();

        List<ITweakEntry> entries();

        // True when the entry of this index in entries() is found by the search
        boolean isFound(int entry);
    }

    private static final AccessSlot<ITweaksAccess> TWEAKS = new AccessSlot<>(Tweaks.class);

    public static ITweaksAccess tweaks() { return TWEAKS.get(); }

    public static void setTweaks(ITweaksAccess access) { TWEAKS.set(access); }
}
