package io.github.mightycode.mightylibdemo.scenes.luaapi;

import io.github.mightycode.mightylib.entities.Entity;

/** The actor of LuaApi2D: its script runs it, its speed is a method of the demo on this class (self:speed()). */
public final class LuaApiActor extends Entity {
    // Units per second
    private float speed = 6f;

    public LuaApiActor() {
        super("actor");
    }

    public float speed() {
        return speed;
    }

    public LuaApiActor setSpeed(float speed) {
        this.speed = speed;
        return this;
    }
}
