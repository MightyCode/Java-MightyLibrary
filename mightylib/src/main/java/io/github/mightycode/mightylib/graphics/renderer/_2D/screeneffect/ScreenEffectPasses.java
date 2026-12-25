package io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect;

import java.util.function.Predicate;

/*
 * The passes of a chain for one frame, without GL: the passes of each effect drawn now, in the order of the list,
 * and where each one reads and writes. The first pass reads the surface of the view and the last one writes into
 * it; between them the image goes from one surface of the chain to the other. A single pass can't read and write
 * the surface of the view: it writes into a surface of the chain, copied back (copies() is 1).
 */
final class ScreenEffectPasses {
    // The surface of the view, and the two surfaces of the chain
    static final int VIEW = 0;
    static final int FIRST = 1;
    static final int SECOND = 2;

    private ScreenEffect2D[] effects = new ScreenEffect2D[8];
    private int[] indices = new int[8];
    private int count;

    // The passes of the effects of the list that want to be drawn and are ready: their count
    int build(ScreenEffectList list, Predicate<ScreenEffect2D> ready) {
        clear();
        for (int i = 0; i < list.size(); ++i) {
            ScreenEffect2D effect = list.get(i);
            if (!effect.wanted() || !ready.test(effect))
                continue;

            int passes = effect.wantedPasses();
            for (int pass = 0; pass < passes; ++pass)
                add(effect, pass);
        }
        return count;
    }

    private void add(ScreenEffect2D effect, int pass) {
        if (count == effects.length) {
            ScreenEffect2D[] grownEffects = new ScreenEffect2D[count * 2];
            System.arraycopy(effects, 0, grownEffects, 0, count);
            effects = grownEffects;
            int[] grownIndices = new int[count * 2];
            System.arraycopy(indices, 0, grownIndices, 0, count);
            indices = grownIndices;
        }
        effects[count] = effect;
        indices[count] = pass;
        ++count;
    }

    // No effect kept until the next frame
    void clear() {
        for (int i = 0; i < count; ++i)
            effects[i] = null;
        count = 0;
    }

    int count() {
        return count;
    }

    ScreenEffect2D effect(int pass) {
        return effects[pass];
    }

    // The index of the pass in its effect
    int index(int pass) {
        return indices[pass];
    }

    // Where the pass reads: VIEW, FIRST or SECOND
    int source(int pass) {
        return pass == 0 ? VIEW : target(pass - 1);
    }

    // Where the pass writes
    int target(int pass) {
        if (pass == count - 1 && count > 1)
            return VIEW;
        return pass % 2 == 0 ? FIRST : SECOND;
    }

    // Copies of the first surface of the chain back into the surface of the view, after the passes
    int copies() {
        return count == 1 ? 1 : 0;
    }

    // Surfaces of the chain the passes need
    int surfaces() {
        return count == 0 ? 0 : count <= 2 ? 1 : 2;
    }
}
