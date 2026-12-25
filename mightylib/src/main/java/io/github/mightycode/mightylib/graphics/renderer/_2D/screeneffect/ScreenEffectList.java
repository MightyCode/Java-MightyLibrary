package io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/*
 * The effects of a chain (its owner, null in the tests) in the order they are applied, without GL: an effect is in
 * one list, under a name unique in it.
 */
final class ScreenEffectList {
    private final ScreenEffects2D owner;
    private final List<ScreenEffect2D> effects = new ArrayList<>();
    private final List<ScreenEffect2D> readOnly = Collections.unmodifiableList(effects);

    ScreenEffectList(ScreenEffects2D owner) {
        this.owner = owner;
    }

    ScreenEffects2D owner() {
        return owner;
    }

    // At this place of the order (size(): last). An effect already in a list, or a name already taken, is refused
    void add(int index, ScreenEffect2D effect) {
        if (effect == null)
            throw new IllegalArgumentException("An effect added to a chain is not null");
        if (index < 0 || index > effects.size())
            throw new IndexOutOfBoundsException("Place " + index + " in a chain of " + effects.size() + " effects");
        if (effect.list() == this)
            throw new IllegalArgumentException("The effect " + effect.name() + " is already in this chain");
        if (effect.list() != null)
            throw new IllegalArgumentException("The effect " + effect.name()
                    + " is in another chain: remove it there first");
        if (get(effect.name()) != null)
            throw new IllegalArgumentException("An effect named " + effect.name() + " is already in this chain");

        effects.add(index, effect);
        effect.setList(this);
    }

    boolean remove(ScreenEffect2D effect) {
        if (effect == null || effect.list() != this)
            return false;

        effects.remove(effect);
        effect.setList(null);
        return true;
    }

    void clear() {
        for (ScreenEffect2D effect : effects)
            effect.setList(null);
        effects.clear();
    }

    // The effect of this name, null when none
    ScreenEffect2D get(String name) {
        for (int i = 0; i < effects.size(); ++i) {
            if (effects.get(i).name().equals(name))
                return effects.get(i);
        }
        return null;
    }

    ScreenEffect2D get(int index) {
        return effects.get(index);
    }

    int size() {
        return effects.size();
    }

    List<ScreenEffect2D> effects() {
        return readOnly;
    }
}
