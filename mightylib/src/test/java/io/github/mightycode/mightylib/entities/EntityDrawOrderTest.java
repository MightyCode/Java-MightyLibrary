package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.Allocations;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The drawing order: layer, depth, order of addition; the layers drawn between two slices
class EntityDrawOrderTest {
    static final class Drawn extends Entity {
        final List<String> journal;

        Drawn(String name, int layer, float depth, List<String> journal) {
            super(name);
            this.journal = journal;
            setLayer(layer);
            setDepth(depth);
        }

        @Override
        protected void draw() {
            if (journal != null)
                journal.add(name());
        }
    }

    @Test
    void byLayerThenDepthThenOrderOfAddition() {
        List<String> journal = new ArrayList<>();
        EntityWorld world = new EntityWorld();
        world.add(new Drawn("front", 2, 0, journal));
        world.add(new Drawn("deep", 1, 5, journal));
        world.add(new Drawn("first", 1, 0, journal));
        world.add(new Drawn("second", 1, 0, journal));
        world.add(new Drawn("back", -1, 9, journal));
        world.draw();
        assertEquals(List.of("back", "first", "second", "deep", "front"), journal);

        // A depth changed: sorted again before the next draw
        journal.clear();
        ((Drawn) world.find("deep")).setDepth(-1);
        ((Drawn) world.find("front")).setLayer(0);
        world.draw();
        assertEquals(List.of("back", "front", "deep", "first", "second"), journal);
    }

    @Test
    void layersInARange() {
        List<String> journal = new ArrayList<>();
        EntityWorld world = new EntityWorld();
        for (int layer = 0; layer < 5; ++layer)
            world.add(new Drawn("l" + layer, layer, 0, journal));
        world.drawLayers(1, 3);
        assertEquals(List.of("l1", "l2"), journal);
        journal.clear();
        world.drawLayers(3, Integer.MAX_VALUE);
        assertEquals(List.of("l3", "l4"), journal);
        journal.clear();
        world.drawLayers(Integer.MIN_VALUE, 1);
        assertEquals(List.of("l0"), journal);
    }

    @Test
    void aRemovedEntityIsNoLongerDrawn() {
        List<String> journal = new ArrayList<>();
        EntityWorld world = new EntityWorld();
        Drawn a = new Drawn("a", 0, 0, journal);
        world.add(a);
        world.add(new Drawn("b", 0, 0, journal));
        world.remove(a);
        world.draw();
        assertEquals(List.of("b"), journal);
    }

    @Test
    void aDepthByYSortedWithoutAllocation() {
        EntityWorld world = new EntityWorld();
        List<Drawn> all = new ArrayList<>();
        for (int i = 0; i < 300; ++i) {
            Drawn drawn = new Drawn("d", i % 3, i, null);
            world.add(drawn);
            all.add(drawn);
        }
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i) {
                Drawn moved = all.get(i % all.size());
                moved.setDepth(moved.depth() + (i % 2 == 0 ? 1.5f : -1.5f));
                world.draw();
            }
        }, 1000);
        float depth = Float.NEGATIVE_INFINITY;
        int layer = Integer.MIN_VALUE;
        for (Entity entity : world.drawOrder()) {
            if (entity.layer() != layer) {
                layer = entity.layer();
                depth = Float.NEGATIVE_INFINITY;
            }
            assertTrue(entity.depth() >= depth);
            depth = entity.depth();
        }
    }
}
