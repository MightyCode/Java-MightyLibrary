package io.github.mightycode.mightylibdemo.scenes.combat;

import io.github.mightycode.mightylib.entities.ArcadeBodyComponent;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.SpriteComponent;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.EArcadeRole;

/** The door of Combat2D: a solid that follows the topic gate the lever publishes when struck (open: out of the physics). */
public final class CombatDoor extends Entity {
    public static final String TOPIC = "gate";

    private final ArcadeBodyComponent body;
    private boolean open;

    CombatDoor(ArcadeWorld2D physics, float x, float y, float width, float height) {
        super("door");
        setBox(x, y, width, height);
        body = add(new ArcadeBodyComponent(physics, EArcadeRole.KINEMATIC));
    }

    @Override
    protected void onAwake() {
        world().signals().subscribe(TOPIC, this);
    }

    @Override
    protected void onSignal(String signal, Object value, Entity sender) {
        if (!TOPIC.equals(signal))
            return;
        open = Boolean.TRUE.equals(value);
        body.setSolid(!open);
        SpriteComponent sprite = component(SpriteComponent.class);
        if (sprite != null)
            sprite.setVisible(!open);
    }

    public boolean isOpen() {
        return open;
    }
}
