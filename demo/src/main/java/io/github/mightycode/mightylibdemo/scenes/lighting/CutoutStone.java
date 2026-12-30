package io.github.mightycode.mightylibdemo.scenes.lighting;

import io.github.mightycode.mightylib.entities.ArcadeBodyComponent;
import io.github.mightycode.mightylib.entities.Cutout2DComponent;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;

import java.util.Objects;

/**
 * The stone of the zone cutout of Lighting2D, without GL: an object with a body that carries the zone of the room. Held
 * by the actor, its body is out of the physics and the zone follows the actor; put down, its body is back where the
 * stone was held, and stays there (no gravity: it is moved by the mouse).
 */
public final class CutoutStone {
    public static final int SIZE = 6;
    // Held in the middle of the actor
    private static final int HELD_X = (CutoutRoom.ACTOR_WIDTH - SIZE) / 2;
    private static final int HELD_Y = (CutoutRoom.ACTOR_HEIGHT - SIZE) / 2;

    private final Entity holder;
    private final Entity entity;
    private final ArcadeBodyComponent body;
    private final Cutout2DComponent cutout;

    /**
     * Held at first.
     * @param holder the entity of the actor of the room
     * @param radius the radius of the zone, in pixels
     */
    public CutoutStone(CutoutRoom room, Entity holder, float radius) {
        this.holder = Objects.requireNonNull(holder, "holder");
        // Nothing blocks a kinematic body; without category, it blocks no actor
        ArcadeBody made = room.world().createKinematic(holder.x() + HELD_X, holder.y() + HELD_Y, SIZE, SIZE);
        made.setCategories(0).setName("stone");
        entity = new Entity("stone").setBox(made.x(), made.y(), SIZE, SIZE);
        body = entity.add(new ArcadeBodyComponent(made));
        cutout = entity.add(new Cutout2DComponent(radius));
        pickUp();
    }

    public Entity entity() {
        return entity;
    }

    /** The zone that opens the hollow wall, the hollow floor and the bridge. */
    public Cutout2DComponent cutout() {
        return cutout;
    }

    public boolean isHeld() {
        return entity.carrier() != null;
    }

    /** In the hands of the actor: its body leaves the physics. */
    public void pickUp() {
        body.setSolid(false);
        entity.attachTo(holder, HELD_X, HELD_Y);
    }

    /** Left where it is held: its body is back in the physics. */
    public void putDown() {
        entity.detach();
        body.setSolid(true);
    }

    /** Put down, its top left corner moved there with its zone, now. */
    public void moveTo(float x, float y) {
        body.body().setPosition(x, y);
        body.follow();
        cutout.place();
    }
}
