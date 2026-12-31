package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.graphics.renderer.IFlashable;
import io.github.mightycode.mightylib.graphics.renderer._2D.SpriteFlash;
import io.github.mightycode.mightylib.utils.math.color.Color4f;

import java.util.List;

/**
 * Flashes its entity (hit, invincible): a {@link SpriteFlash} at the time of the updates of the entity, given to the
 * renderer of each {@link SpriteComponent}, {@link AnimationComponent} and {@link TilesComponent} of the entity that is
 * {@link IFlashable}, the others drawn unchanged. One per entity, added before or after what it flashes; an entity out
 * of the active area keeps its flash as it is. While nothing flashes, a flash the game gives to a renderer itself is
 * left alone. Removed from its entity, it clears its flash and flashes nothing any more; a renderer the game takes back
 * from a component removed during a flash keeps it until {@link IFlashable#clearFlash}.
 */
public final class FlashComponent extends EntityComponent {
    private SpriteFlash flash = new SpriteFlash();
    // The renderers were given a flash not cleared yet
    private boolean applied;

    public FlashComponent() {}

    /** The flash over time: its curve, its color; updated and drawn by the component. */
    public SpriteFlash flash() {
        return flash;
    }

    /** Flashes once during these seconds: {@link SpriteFlash#play}. */
    public void play(Color4f color, float seconds) {
        flash.play(color, seconds);
        apply();
    }

    /** Blinks until {@link #stop}: {@link SpriteFlash#blink(Color4f, float)}. */
    public void blink(Color4f color, float period) {
        flash.blink(color, period);
        apply();
    }

    /** Blinks during these seconds: {@link SpriteFlash#blink(Color4f, float, float)}. */
    public void blink(Color4f color, float period, float seconds) {
        flash.blink(color, period, seconds);
        apply();
    }

    /** Ends the flash at once, the drawings unchanged again. */
    public void stop() {
        flash.stop();
        apply();
    }

    /** Whether a flash is going on, the normal half of its blinks included. */
    public boolean isActive() {
        return flash.isActive();
    }

    @Override
    protected void update(float seconds) {
        flash.update(seconds);
        apply();
    }

    @Override
    protected void onRemoved() {
        stop();
    }

    // The flash going on, no longer that of the component (which stops its own at its removal): for the one that replaces
    // it, its script reloaded
    SpriteFlash takeFlash() {
        SpriteFlash taken = flash;
        flash = new SpriteFlash();
        apply();
        return taken;
    }

    void resume(SpriteFlash taken) {
        flash = taken;
        apply();
    }

    private void apply() {
        // From Entity.remove on (onRemoved may come later): no update would end the flash
        if (isDetached())
            flash.stop();
        boolean flashes = flash.amount() > 0f;
        if ((!flashes && !applied) || entity() == null)
            return;

        applied = flashes;
        List<EntityComponent> components = entity().components();
        // By index: no iterator allocated at each tick
        for (int i = 0; i < components.size(); ++i) {
            EntityComponent component = components.get(i);
            Object renderer = RendererOf(component);
            if (renderer instanceof IFlashable)
                flash.applyTo((IFlashable) renderer);
        }
    }

    private static Object RendererOf(EntityComponent component) {
        if (component instanceof SpriteComponent)
            return ((SpriteComponent) component).renderer();
        if (component instanceof AnimationComponent)
            return ((AnimationComponent) component).renderer();
        return component instanceof TilesComponent ? ((TilesComponent) component).renderer() : null;
    }
}
