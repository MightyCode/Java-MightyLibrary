package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.texture.Texture;
import io.github.mightycode.mightylib.resources.texture.TextureDataAtlas;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoCamera;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.main.DemoZones;
import io.github.mightycode.mightylibdemo.scenes.sprites.AnimationsZone;
import io.github.mightycode.mightylibdemo.scenes.sprites.AsepriteZone;
import io.github.mightycode.mightylibdemo.scenes.sprites.DebugZone;
import io.github.mightycode.mightylibdemo.scenes.sprites.FlashZone;
import io.github.mightycode.mightylibdemo.scenes.sprites.GaugesZone;
import io.github.mightycode.mightylibdemo.scenes.sprites.ScrollingZone;
import io.github.mightycode.mightylibdemo.scenes.sprites.TextsZone;
import io.github.mightycode.mightylibdemo.scenes.sprites.TilesZone;

/**
 * The first things a 2D game draws, zones of one world (DemoZones), a class each in scenes/sprites: a tile map and a
 * texture atlas packed at the init (the one P of Resources2D preloads), animated sprites, a knight of an export of
 * Aseprite on its round, sprites that flash, images repeated that scroll, gauges, texts (padding, wrapping, sizes) and
 * the debug renderers. Everything goes through the 2D batch. ESCAPE goes back to the menu.
 * Check: python tools/scenario.py "scene Sprites2D" wait-loaded "zone tiles" "input key T" "?gl summary"
 */
public class Sprites2D extends Scene {
    // The rectangles of the zones in the world: {left, top, width, height}
    private static final float[] TILES = {40, 90, 640, 560};
    private static final float[] ANIMATIONS = {720, 90, 1180, 360};
    private static final float[] TEXTS = {40, 1000, 1260, 700};
    private static final float[] DEBUG = {720, 500, 760, 440};
    private static final float[] ASEPRITE = {1340, 1000, 560, 700};
    private static final float[] FLASH = {40, 1750, 1860, 440};
    private static final float[] SCROLLING = {40, 2240, 1860, 440};
    private static final float[] GAUGES = {40, 2730, 1860, 440};
    private static final String ATLAS = "atlas1";

    private TextureDataAtlas atlas;

    private TilesZone tiles;
    private AnimationsZone animations;
    private AsepriteZone aseprite;
    private FlashZone flash;
    private ScrollingZone scrolling;
    private GaugesZone gauges;
    private TextsZone texts;
    private DebugZone debug;

    private DemoHelp demoHelp;
    private DemoZones zones;

    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{"anim", "knight", "map-assets", "pixelfonts", "scrolling"};
    }

    // The atlas is packed on the workers with the resources of the scene, freed by release
    @Override
    public void init(String[] args) {
        atlas = new TextureDataAtlas(ATLAS);
        atlas.addTexture("tileset");
        atlas.addTexture("painting");
        atlas.setPreloaded();

        resources().addPreLoadedResource(atlas);
    }

    @Override
    public void launch(String[] args) {
        zones = DemoZones.of(this, DemoCamera.free(this));
        demoHelp = DemoHelp.of(this);
        demoHelp.keys("ESCAPE goes back to the menu",
                        demoHelp.key(TilesZone.CHANGE_TILE) + " changes the first tile of the tile map (tiles)",
                        demoHelp.key(AsepriteZone.ATTACK) + " makes the knight attack (aseprite)",
                        demoHelp.key(AsepriteZone.DEBUG_DRAW) + " switches the drawing of its points (crosses) and "
                                + "boxes (aseprite)",
                        demoHelp.key(FlashZone.FLASH) + " starts the flashes again (flash)",
                        demoHelp.key(ScrollingZone.PAUSE) + " pauses the scrolling (scrolling)",
                        demoHelp.key(GaugesZone.FREEZE) + " stops the value of the gauges (gauges)")
                .commands("gl summary",
                        "batch",
                        "anim sets",
                        "anim entity knight",
                        "anim draw on|off");
        setClearColor(225, 225, 232, 1f);

        tiles = new TilesZone(TILES);
        animations = new AnimationsZone(ANIMATIONS);
        aseprite = new AsepriteZone(ASEPRITE);
        flash = new FlashZone(FLASH);
        scrolling = new ScrollingZone(SCROLLING);
        gauges = new GaugesZone(GAUGES);
        texts = new TextsZone(TEXTS);
        debug = new DebugZone(DEBUG);
        place("tiles", TILES);
        place("animations", ANIMATIONS);
        place("aseprite", ASEPRITE);
        place("flash", FLASH);
        place("scrolling", SCROLLING);
        place("gauges", GAUGES);
        place("texts", TEXTS);
        place("debug", DEBUG);

        Texture atlasTexture = glResources().addElementOrReturnIfPresent(Texture.class, new Texture(atlas),
                atlas.getDataName());
        tiles.launch(resources().getResource(TileMap.class, "map"), atlasTexture, atlas.getWidth(),
                atlas.getHeight());
        animations.launch(resources().getResource(AnimationSetData.class, "slime"));
        aseprite.launch(resources().getResource(AnimationSetData.class, "knight"));
        flash.launch(resources().getResource(AnimationSetData.class, "knight"));
        scrolling.launch(engine().time());
        gauges.launch(engine().time());
        texts.launch();
        debug.launch(camera2D());
    }

    private void place(String name, float[] rect) {
        zones.place(name, rect[0], rect[1], rect[2], rect[3]);
    }

    // For its test
    TilesZone tilesZone() {
        return tiles;
    }

    @Override
    public void update() {
        super.update();

        if (context().getInputManager().inputPressed(ActionId.ESCAPE)) {
            DemoScenes.OpenMenu(sceneManager());
            return;
        }

        tiles.update(context().getKeyboardManager());
        animations.update();
        aseprite.update(context().getKeyboardManager(), debugDraw());
        flash.update(context().getKeyboardManager());
        scrolling.update(context().getKeyboardManager());
        gauges.update(context().getKeyboardManager());
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();

        tiles.display();
        animations.display();
        aseprite.display();
        flash.display();
        scrolling.display();
        gauges.display();
        texts.display();
        debug.display();
        zones.display();

        super.display();
        demoHelp.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();

        if (tiles == null)
            return;

        // The tile changed by the zone tiles is set back: the tile map is shared
        tiles.unload();
        animations.unload();
        aseprite.unload();
        flash.unload();
        scrolling.unload();
        gauges.unload();
        texts.unload();
        debug.unload();
    }

    // Read by the tests
    AsepriteZone aseprite() {
        return aseprite;
    }

    FlashZone flash() {
        return flash;
    }

    ScrollingZone scrolling() {
        return scrolling;
    }

    GaugesZone gauges() {
        return gauges;
    }

    @Override
    public void release() {
        resources().deleteResource(TextureDataAtlas.class, ATLAS);
    }
}
