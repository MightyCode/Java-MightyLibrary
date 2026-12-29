package io.github.mightycode.mightylibdemo.scenes.greenhouse;

import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.gui.TextureDrawable;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;

/**
 * What the beds share to be drawn: the parts of an image (tools/generate_greenhouse_images.py), a row by palette. An
 * element by bed holds nothing of the card. The batch "greenhouse" loads the image.
 */
final class BedDrawings {
    private static final String TEXTURE = "greenhouseBeds";
    private static final int TILE = 16;
    // The columns of the image; the plants are those a seed gives by its place (Seed.of)
    static final int PLANTS = 5;
    private static final int EARTH = 0, SPROUT = 1, LEAVES = 2, RIPE = LEAVES + PLANTS, WITHERED = RIPE + PLANTS,
            UNKNOWN = WITHERED + 1, FRAME = UNKNOWN + 1, COLUMNS = FRAME + 1;
    // The part of its growth when a sprout has leaves, which tell the seeds apart
    private static final float SPROUTS = 0.35f;

    private final Camera2D camera;
    private final TextureDrawable[] tiles = new TextureDrawable[COLUMNS];
    private int drawn;

    BedDrawings(Camera2D camera) {
        this.camera = camera;
        for (int i = 0; i < COLUMNS; ++i)
            tiles[i] = new TextureDrawable(TEXTURE);
        setPalette(EPalette.NORMAL);
    }

    void setPalette(EPalette palette) {
        for (int i = 0; i < COLUMNS; ++i)
            tiles[i].setRegion(i * TILE, palette.ordinal() * TILE, TILE, TILE);
    }

    void setMarker(Color4f color) { tiles[FRAME].setTint(EGUIState.NORMAL, color); }

    void draw(GreenhouseLevel level, int bed, float x, float y, float side) {
        ++drawn;
        draw(EARTH, x, y, side);
        EBedState state = level.state(bed);
        if (state != EBedState.EMPTY)
            draw(plant(level, bed, state), x, y, side);
    }

    private static int plant(GreenhouseLevel level, int bed, EBedState state) {
        if (state == EBedState.WITHERED)
            return WITHERED;
        if (state == EBedState.UNKNOWN)
            return UNKNOWN;
        int seed = level.planted(bed).drawing();
        if (state == EBedState.RIPE)
            return RIPE + seed;
        return level.progress(bed) < SPROUTS ? SPROUT : LEAVES + seed;
    }

    void drawFrame(float x, float y, float side) { draw(FRAME, x, y, side); }

    private void draw(int tile, float x, float y, float side) {
        tiles[tile].draw(camera, x, y, side, side, EGUIState.NORMAL);
    }

    /** The beds drawn since the last call: those out of view cost nothing. */
    int takeDrawn() {
        int taken = drawn;
        drawn = 0;
        return taken;
    }

    void unload() {
        for (TextureDrawable tile : tiles)
            tile.unload();
    }
}
