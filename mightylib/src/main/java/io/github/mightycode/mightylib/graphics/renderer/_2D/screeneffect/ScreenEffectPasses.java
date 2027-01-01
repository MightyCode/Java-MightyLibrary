package io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect;

import java.util.Arrays;
import java.util.function.Predicate;

/*
 * The passes of a chain for one frame, without GL: the passes of each effect drawn now, in the order of the list,
 * and where each one reads and writes. The image of the chain is written once by each pass of an effect that routes
 * none, once by an effect that routes its passes (the last one, the others write into its work surfaces). The first
 * image read is the surface of the view and the last one written is the surface of the view again; between them the
 * image goes from one surface of the chain to the other. An image written once can't be read and written in the
 * surface of the view: it goes into a surface of the chain, copied back (copies() is 1).
 *
 * On an image of several pixels per virtual pixel, the passes that write into a work surface read the image given to
 * their effect and the glow of the view reduced to virtual pixels: the image once per effect, the glow once per frame.
 */
final class ScreenEffectPasses {
    // The surface of the view, and the two surfaces of the chain
    static final int VIEW = 0;
    static final int FIRST = 1;
    static final int SECOND = 2;

    private ScreenEffect2D[] effects = new ScreenEffect2D[8];
    private int[] indices = new int[8];
    // How many times the image of the chain was written before the effect of the pass reads it
    private int[] inputs = new int[8];
    private ScreenEffectRoute[] routes = Routes(new ScreenEffectRoute[8], 0);
    private int count;
    // How many times the image of the chain is written
    private int writes;
    // Pixels of the image of the view per virtual pixel
    private int pixelScale = 1;

    // The passes of the effects of the list that want to be drawn and are ready, for a view of this size in virtual
    // pixels, whose image has pixelScale pixels per virtual pixel: their count
    int build(ScreenEffectList list, Predicate<ScreenEffect2D> ready, int width, int height, int pixelScale) {
        clear();
        this.pixelScale = pixelScale;
        for (int i = 0; i < list.size(); ++i) {
            ScreenEffect2D effect = list.get(i);
            if (!effect.wanted() || !ready.test(effect))
                continue;

            effect.follow(width, height, pixelScale);
            int first = count;
            int passes = effect.wantedPasses();
            for (int pass = 0; pass < passes; ++pass)
                add(effect, pass);
            place(effect, first);
        }
        return count;
    }

    private void add(ScreenEffect2D effect, int pass) {
        if (count == effects.length) {
            effects = Arrays.copyOf(effects, count * 2);
            indices = Arrays.copyOf(indices, count * 2);
            inputs = Arrays.copyOf(inputs, count * 2);
            routes = Routes(Arrays.copyOf(routes, count * 2), count);
        }
        effects[count] = effect;
        indices[count] = pass;
        // Counted before its hook: cleared with the others when it throws
        ++count;
        effect.route(pass, routes[count - 1]);
    }

    private static ScreenEffectRoute[] Routes(ScreenEffectRoute[] routes, int from) {
        for (int i = from; i < routes.length; ++i)
            routes[i] = new ScreenEffectRoute();
        return routes;
    }

    // The passes of an effect, from first on, in the order of the image of the chain
    private void place(ScreenEffect2D effect, int first) {
        boolean routed = false;
        for (int i = first; i < count; ++i)
            routed |= routes[i].isRouted();
        if (!routed) {
            for (int i = first; i < count; ++i)
                inputs[i] = writes++;
            return;
        }

        for (int i = first; i < count; ++i) {
            routes[i].resolveSource(i == first ? null : routes[i - 1].target());
            inputs[i] = writes;
            String refusal = routes[i].refusal(effect, i == count - 1);
            if (refusal != null) {
                effect.reportRoute(i - first, refusal);
                drop(first);
                return;
            }
        }
        ++writes;
    }

    // No effect kept until the next frame
    void clear() {
        drop(0);
        writes = 0;
    }

    private void drop(int first) {
        for (int i = first; i < count; ++i) {
            effects[i] = null;
            routes[i].reset();
        }
        count = first;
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

    // What the pass reads and writes in the work surfaces of its effect, its mix, the images it reads besides
    ScreenEffectRoute route(int pass) {
        return routes[pass];
    }

    // The pass reads the image given to its effect reduced to virtual pixels
    boolean readsReducedInput(int pass) {
        return isReduced(pass) && routes[pass].readsGiven();
    }

    // The pass reads the glow of the view reduced to virtual pixels, when something glows
    boolean readsReducedGlow(int pass) {
        return isReduced(pass) && routes[pass].readsGlow();
    }

    private boolean isReduced(int pass) {
        return pixelScale > 1 && routes[pass].target() != null && !routes[pass].isFine();
    }

    // The image given to the effect is reduced before this pass: the first of the effect that reads it so
    boolean reducesInput(int pass) {
        if (!readsReducedInput(pass))
            return false;
        for (int i = pass - 1; i >= 0 && effects[i] == effects[pass]; --i) {
            if (readsReducedInput(i))
                return false;
        }
        return true;
    }

    // The glow is reduced before this pass: the first of the frame that reads it so
    boolean reducesGlow(int pass) {
        if (!readsReducedGlow(pass))
            return false;
        for (int i = 0; i < pass; ++i) {
            if (readsReducedGlow(i))
                return false;
        }
        return true;
    }

    // Where the image given to the effect of the pass is: VIEW, FIRST or SECOND (for an effect that routes no pass,
    // the image given to the pass)
    int input(int pass) {
        return inputs[pass] == 0 ? VIEW : written(inputs[pass] - 1);
    }

    // Where the pass writes when its route has no work surface
    int target(int pass) {
        return written(inputs[pass]);
    }

    // Where the image of the chain goes the nth time it is written
    private int written(int write) {
        if (write == writes - 1 && writes > 1)
            return VIEW;
        return write % 2 == 0 ? FIRST : SECOND;
    }

    // Copies of the first surface of the chain back into the surface of the view, after the passes
    int copies() {
        return writes == 1 ? 1 : 0;
    }

    // Surfaces of the chain the passes need
    int surfaces() {
        return writes == 0 ? 0 : writes <= 2 ? 1 : 2;
    }
}
