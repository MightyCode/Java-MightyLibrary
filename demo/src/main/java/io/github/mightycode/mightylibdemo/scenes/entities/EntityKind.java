package io.github.mightycode.mightylibdemo.scenes.entities;

import io.github.mightycode.mightylib.utils.math.color.Color4f;

/** What an entity of the level looks like: the color of the box the scene draws for it (the demo has no art for them). */
public enum EntityKind {
    PLAYER(0.25f, 0.65f, 1f, 1f),
    BOX(0.65f, 0.42f, 0.2f, 1f),
    LEVER_OFF(0.55f, 0.55f, 0.6f, 1f),
    LEVER_ON(1f, 0.9f, 0.3f, 1f),
    DOOR_CLOSED(0.7f, 0.25f, 0.2f, 1f),
    DOOR_OPEN(0.7f, 0.25f, 0.2f, 0.18f),
    PLATE_UP(0.4f, 0.4f, 0.45f, 1f),
    PLATE_DOWN(0.3f, 0.85f, 0.4f, 1f),
    WALKER(0.95f, 0.3f, 0.35f, 1f),
    GEM(0.3f, 0.95f, 0.95f, 1f),
    EXIT(0.7f, 0.4f, 0.95f, 0.35f);

    // Read only (color() says so): one color per kind, given to the draws without a copy
    @SuppressWarnings("ImmutableEnumChecker")
    private final Color4f color;

    EntityKind(float red, float green, float blue, float alpha) {
        color = new Color4f(red, green, blue, alpha);
    }

    /** The color of the box; not to be modified. */
    public Color4f color() {
        return color;
    }
}
