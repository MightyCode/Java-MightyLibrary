package io.github.mightycode.mightylib.tweaks;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

// The tree of the tweaks deduced from the identifiers: sections, nodes, order of declaration, counts, search, builds.
// The globals are those of the process: each test declares its own namespace
@ExtendWith(BareEngineExtension.class)
class TweakTreeTest {
    private TweakTree tree;

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
        tree = new TweakTree(Engine.current());
    }

    private static List<String> paths(List<TweakTree.Node> nodes) {
        return nodes.stream().map(TweakTree.Node::path).collect(Collectors.toList());
    }

    private static List<String> ids(TweakTree.Node node) {
        return node.entries().stream().map(ITweakEntry::id).collect(Collectors.toList());
    }

    @Test
    void identifiersOfTheDemo() {
        FloatTweak gravity = Tweaks.floatValue("treedemo:crates.gravity", 60f);
        Tweaks.floatValue("treedemo:crates.physics.friction", 0.5f);
        Tweaks.boolValue("treedemo:debug", false);
        TweakGroup world = Tweaks.group("world");
        TweakGroup world2 = Tweaks.group("world");
        world.floatValue("gravity", 1f);
        world2.floatValue("gravity", 1f);
        world2.boolValue("debug.draw", false);
        TweakGroup player = Tweaks.group("entities.player");
        TweakGroup player2 = Tweaks.group("entities.player");
        player2.watchFloat("speed", () -> 1);
        player2.button("respawn", () -> { });
        assertTrue(tree.update());

        assertEquals(List.of(TweakTree.SETTINGS, TweakTree.OBJECTS), paths(tree.roots()));
        TweakTree.Node namespace = tree.find("treedemo:");
        assertNotNull(namespace);
        assertSame(tree.settings(), namespace.parent());
        assertEquals("treedemo", namespace.name());
        assertEquals(List.of("treedemo:debug"), ids(namespace));
        assertEquals(List.of("treedemo:crates"), paths(namespace.children()));
        TweakTree.Node crates = tree.find("treedemo:crates");
        assertEquals("crates", crates.name());
        assertEquals(List.of("treedemo:crates.gravity"), ids(crates));
        assertSame(gravity, crates.entries().get(0));
        assertEquals(List.of("treedemo:crates.physics"), paths(crates.children()));
        assertEquals(List.of("treedemo:crates.physics.friction"), ids(tree.find("treedemo:crates.physics")));
        assertEquals(2, crates.depth(), "Settings > treedemo > crates");

        assertEquals(List.of("entities", "world", "world#2"), paths(tree.objects().children()), "by name");
        assertSame(world2, tree.find("world#2").group());
        assertEquals(List.of("world#2.gravity"), ids(tree.find("world#2")));
        assertEquals(List.of("world#2.debug.draw"), ids(tree.find("world#2.debug")));
        TweakTree.Node entities = tree.find("entities");
        assertNull(entities.group(), "a part of the dotted names");
        assertEquals(List.of("entities.player", "entities.player#2"), paths(entities.children()));
        assertSame(player, tree.find("entities.player").group());
        assertEquals("player#2", tree.find("entities.player#2").name());
        assertEquals(List.of("entities.player#2.speed", "entities.player#2.respawn"),
                ids(tree.find("entities.player#2")), "monitors and buttons in their order");
    }

    @Test
    void valueAndNodeOfTheSamePath() {
        TweakGroup group = Tweaks.group("a");
        group.intValue("b", 1);
        group.intValue("b.c", 2);
        tree.update();
        assertEquals(List.of("a.b"), ids(tree.find("a")), "the value stays a leaf");
        assertEquals(List.of("a.b.c"), ids(tree.find("a.b")), "the node exists beside it");
    }

    @Test
    void namespacesAndChildrenInTheirOrderOfDeclaration() {
        Tweaks.intValue("treeorder:zeta.count", 1);
        Tweaks.intValue("treeorder:alpha.count", 1);
        Tweaks.intValue("treeorder:zeta.size", 1);
        Tweaks.intValue("treeorderb:first", 1);
        tree.update();
        List<String> namespaces = paths(tree.settings().children());
        assertTrue(namespaces.indexOf("treeorder:") < namespaces.indexOf("treeorderb:"));
        assertEquals(List.of("treeorder:zeta", "treeorder:alpha"), paths(tree.find("treeorder:").children()),
                "not sorted: the order of declaration");
        assertEquals(List.of("treeorder:zeta.count", "treeorder:zeta.size"), ids(tree.find("treeorder:zeta")));
    }

    // The scripts of a scene create theirs in another order when it is loaded again
    @Test
    void theGroupsAreByNameWhateverTheOrderOfTheirCreation() {
        List<TweakGroup> kept = new ArrayList<>();
        for (String name : new String[]{"turret", "lever", "player"})
            kept.add(Tweaks.group(name));
        for (int i = 0; i < 10; ++i)
            kept.add(Tweaks.group("lever"));
        kept.forEach(group -> group.intValue("count", 1));
        tree.update();
        List<String> names = paths(tree.objects().children());
        assertEquals(List.of("lever", "lever#2", "lever#3"), names.subList(0, 3));
        assertEquals(List.of("lever#10", "lever#11", "player", "turret"), names.subList(9, 13), "numbers, not texts");
    }

    @Test
    void parentPaths() {
        assertEquals("demo:crates", TweakTree.ParentPath("demo:crates.physics"));
        assertEquals("demo:", TweakTree.ParentPath("demo:crates"));
        assertEquals(TweakTree.SETTINGS, TweakTree.ParentPath("demo:"));
        assertEquals("entities", TweakTree.ParentPath("entities.player#2"));
        assertEquals(TweakTree.OBJECTS, TweakTree.ParentPath("world#2"));
        assertNull(TweakTree.ParentPath(TweakTree.OBJECTS));
        assertNull(TweakTree.ParentPath(TweakTree.SETTINGS));
    }

    @Test
    void valuesChangedCountedUnderEachNode() {
        FloatTweak gravity = Tweaks.floatValue("treecount:crates.gravity", 60f);
        IntTweak count = Tweaks.intValue("treecount:crates.physics.count", 3);
        TweakGroup world = Tweaks.group("world");
        BoolTweak draw = world.boolValue("debug.draw", false);
        world.watchInt("bodies", () -> 4);
        tree.update();
        int before = tree.countChanges();

        gravity.set(10f);
        count.set(4);
        draw.set(true);
        assertFalse(tree.update(), "a value changed keeps the tree");
        assertEquals(before + 3, tree.countChanges());
        assertEquals(2, tree.find("treecount:").changed());
        assertEquals(2, tree.find("treecount:crates").changed());
        assertEquals(1, tree.find("treecount:crates.physics").changed());
        assertEquals(1, tree.find("world").changed());
        assertEquals(1, tree.find("world.debug").changed());
        assertEquals(1, tree.objects().changed());

        gravity.reset();
        tree.countChanges();
        assertEquals(1, tree.find("treecount:crates").changed());
    }

    @Test
    void searchKeepsThePathsToTheEntriesFound() {
        Tweaks.floatValue("treesearch:crates.gravity", 60f);
        Tweaks.floatValue("treesearch:crates.physics.zqfriction", 0.5f).describe("Slows the CRATES on the QQground");
        TweakGroup world = Tweaks.group("world");
        world.floatValue("gravity", 1f);
        world.button("respawn", () -> { });
        tree.update();
        int all = tree.search("");
        assertEquals(tree.entriesUnder(tree.settings()).size() + tree.entriesUnder(tree.objects()).size(), all);

        assertEquals(1, tree.search("ZQFRICTION"), "identifier, case ignored");
        TweakTree.Node physics = tree.find("treesearch:crates.physics");
        assertTrue(physics.isFound(0));
        assertEquals(1, tree.find("treesearch:crates").found(), "the ancestors lead to it");
        assertFalse(tree.find("treesearch:crates").isFound(0), "gravity not found");
        assertEquals(1, tree.settings().found());
        assertEquals(0, tree.objects().found());

        assertEquals(1, tree.search("on the qqground"), "description");
        assertTrue(physics.isFound(0));

        tree.search("gravity");
        assertEquals(1, tree.find("world").found());
        assertTrue(tree.isSearching());
        assertEquals("gravity", tree.searchText());

        Tweaks.group("world").floatValue("gravity", 1f);
        assertTrue(tree.update());
        assertEquals(2, tree.find("world#2").found() + tree.find("world").found(), "kept by a new build");

        assertEquals(all + 1, tree.search(" "), "blank: every entry");
        assertFalse(tree.isSearching());
    }

    @Test
    void builtAgainOnlyWhenTheSetChanges() {
        TweakGroup group = Tweaks.group("world");
        group.floatValue("gravity", 1f);
        assertTrue(tree.update());
        int builds = tree.builds();
        assertFalse(tree.update());
        assertEquals(builds, tree.builds());

        group.watchInt("bodies", () -> 1);
        assertTrue(tree.update(), "a monitor declared");
        group.close();
        assertTrue(tree.update(), "a group closed");
        assertNull(tree.find("world"));
        Tweaks.intValue("treebuild:count", 1);
        assertTrue(tree.update(), "a global declared");
        assertNotEquals(builds, tree.builds());

        Allocations.assertNoAllocationPerOperation(operations -> {
            for (int i = 0; i < operations; ++i) {
                tree.update();
                tree.countChanges();
            }
        }, 2_000);
    }

    @Test
    void thousandsOfValuesBuiltInABoundedTime() {
        TweakGroup level = Tweaks.group("level");
        List<FloatTweak> values = new ArrayList<>();
        for (int i = 0; i < 5_000; ++i)
            values.add(level.floatValue("room" + (i / 50) + ".item" + (i % 50) + ".speed", i));
        long start = System.nanoTime();
        tree.update();
        tree.countChanges();
        long millis = (System.nanoTime() - start) / 1_000_000;
        assertTrue(millis < 1_000, "5000 values built in " + millis + " ms");
        assertEquals(100, tree.find("level").children().size());
        assertEquals(50, tree.find("level.room7").children().size());
        assertSame(values.get(7 * 50 + 3), tree.find("level.room7.item3").entries().get(0));
        assertEquals(5_000, tree.entriesUnder(tree.find("level")).size());
    }
}
