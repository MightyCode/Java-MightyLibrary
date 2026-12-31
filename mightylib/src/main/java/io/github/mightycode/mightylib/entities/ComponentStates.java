package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.entities.internal.EntitiesAccess;
import io.github.mightycode.mightylib.graphics.renderer._2D.SpriteFlash;
import io.github.mightycode.mightylib.graphics.utils.Shaking2D;

import java.util.List;

/** The package-private members the declarations of the engine read and give when a reload makes a component again. */
final class ComponentStates implements EntitiesAccess.IComponentStates {
    @Override
    public boolean isAwoken(EntityComponent component) {
        return component.isAwoken();
    }

    @Override
    public void resumeZone(ArcadeZoneComponent zone, List<Entity> told) {
        zone.resume(told);
    }

    @Override
    public void copyZoneBox(ArcadeZoneComponent zone, ArcadeZoneComponent previous) {
        zone.copyBox(previous);
    }

    @Override
    public void copyTiles(TilesComponent tiles, TilesComponent previous, boolean offset, boolean size) {
        tiles.copyState(previous, offset, size);
    }

    @Override
    public SpriteFlash takeFlash(FlashComponent flash) {
        return flash.takeFlash();
    }

    @Override
    public void resumeFlash(FlashComponent flash, SpriteFlash state) {
        flash.resume(state);
    }

    @Override
    public Shaking2D shaking(ShakeComponent shake) {
        return shake.shaking();
    }
}
