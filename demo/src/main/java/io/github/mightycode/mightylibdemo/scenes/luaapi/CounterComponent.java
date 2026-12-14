package io.github.mightycode.mightylibdemo.scenes.luaapi;

import io.github.mightycode.mightylib.entities.EntityComponent;

/** A number kept by an entity, seen by the scripts as self.counter (LuaApi2D: the entities in the zone). */
public final class CounterComponent extends EntityComponent {
    private long value;

    public long value() {
        return value;
    }

    public CounterComponent set(long value) {
        this.value = value;
        return this;
    }
}
