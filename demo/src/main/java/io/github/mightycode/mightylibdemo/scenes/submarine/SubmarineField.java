package io.github.mightycode.mightylibdemo.scenes.submarine;

import io.github.mightycode.mightylib.graphics.game.LayersTileMapRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.cutout.Cutout2D;
import io.github.mightycode.mightylib.physics.cutout.ECutoutSide;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.IOccluderGrid2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.PointLight2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RepeatedImageRenderer;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.map.TileLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapInstance;
import io.github.mightycode.mightylib.resources.map.TileSet;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.color.ColorList;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * What Submarine2D shows of its level: three backgrounds that go by at their own pace, the rock with its holes, what
 * moves, and the lights, the headlight of the submarine with the shadows of the rock. It reads the level and changes
 * nothing of it. Everything that is not turned is placed on the pixels of the surface: those of the window when the
 * scrolling is smooth, the virtual ones otherwise. {@link #prepare} at each frame, before the surface of the scene is
 * started, then {@link #display}. Main thread.
 */
public final class SubmarineField {
    private static final int WIDTH = 480, HEIGHT = 270;
    private static final int PPU = SubmarineLevel.PPU;
    // Of the view: at a distance of a multiple of 8 virtual pixels, the three are on a whole one
    private static final String[] BACKGROUNDS = {"submarineFar", "submarineMiddle", "submarineNear"};
    private static final float[] PACES = {1 / 8f, 1 / 4f, 1 / 2f};
    private static final ESubmarineElement[] BACKGROUND_ELEMENTS = {ESubmarineElement.FAR, ESubmarineElement.MIDDLE,
            ESubmarineElement.NEAR};

    private static final Color4f OPEN_WATER = new Color4f(0.85f, 0.9f, 1f, 1f);
    private static final Color4f CAVE = new Color4f(0.22f, 0.26f, 0.4f, 1f);
    // The distances over which it becomes dark, then clear again
    private static final float DARK_FROM = SubmarineLevel.CAVE, DARK_OVER = 14, CLEAR_FROM = 146, CLEAR_OVER = 12;

    private static final Color4f HEADLIGHT = new Color4f(1f, 0.95f, 0.8f, 1f);
    private static final Color4f LAMP_LIGHT = new Color4f(1f, 0.75f, 0.4f, 1f);
    private static final Color4f JELLYFISH_LIGHT = new Color4f(0.45f, 0.8f, 1f, 1f);
    private static final float GLOW = 2.5f;
    private static final int BLAST_FRAMES = 4, JELLYFISH_FRAMES = 2;

    private final Resources resources;
    private final GameTime time;
    private final Camera2D camera;
    private final Lighting2D lighting;
    private final Cutout2D cutout;

    private final RepeatedImageRenderer[] backgrounds = new RepeatedImageRenderer[BACKGROUNDS.length];
    private final List<RectangleRenderer> sprites = new ArrayList<>();
    private final RectangleRenderer ship = sprite("submarineShip", 32, 16);
    private final RectangleRenderer torpedo = sprite("submarineTorpedo", 12, 6);
    private final RectangleRenderer mine = sprite("submarineMine", 16, 16);
    private final RectangleRenderer jellyfish = sprite("submarineJelly", 16, 24);
    private final RectangleRenderer large = sprite("submarineBoss", 80, 64);
    private final RectangleRenderer blast = sprite("submarineBlast", 32, 32);
    private final RectangleRenderer bubble = sprite("submarineBubble", 8, 8);
    private final RectangleRenderer lamp = sprite("submarineLamp", 16, 16);

    // Made again for each dive
    private LayersTileMapRenderer rock;
    private TileMap map;
    private IOccluderGrid2D shadows;
    private int dive;

    private final PointLight2D headlight = new PointLight2D(20, 13);
    private final List<PointLight2D> lampLights = new ArrayList<>();
    // One for each enemy, null for a mine
    private final List<PointLight2D> enemyLights = new ArrayList<>();

    private Set<ESubmarineElement> shown = EnumSet.allOf(ESubmarineElement.class);

    // Of the frame: between the last two ticks, the left top corner of the view, and the same on its pixels
    private float part;
    private final Vector2f corner = new Vector2f();
    private final Vector2f place = new Vector2f();
    private final Vector2f snappedCorner = new Vector2f();
    private final Vector4f region = new Vector4f();
    private final Color4f ambient = new Color4f(1f, 1f, 1f, 1f);

    /**
     * The textures and the tiles of the batch "submarine" are loaded.
     *
     * @param camera the one that follows the dive, at {@link SubmarineLevel#PPU} pixels per unit
     * @param screen the one of the backgrounds, in virtual pixels
     */
    public SubmarineField(Resources resources, GameTime time, Camera2D camera, Camera2D screen, Lighting2D lighting,
                          Cutout2D cutout) {
        this.resources = resources;
        this.time = time;
        this.camera = camera;
        this.lighting = lighting;
        this.cutout = cutout;
        for (int i = 0; i < backgrounds.length; ++i) {
            backgrounds[i] = new RepeatedImageRenderer(EngineResources.TEXTURE_2D);
            backgrounds[i].setReferenceCamera(screen);
            backgrounds[i].setMainTextureChannel(BACKGROUNDS[i]);
            backgrounds[i].setSize(WIDTH, HEIGHT).setLightReception(ELightReception2D.AMBIENT);
        }
        jellyfish.setGlow(GLOW);
        torpedo.setGlow(GLOW);
        bubble.setGlow(GLOW);
        blast.setGlow(GLOW);
        lamp.setGlow(GLOW);
        // What shines is not darkened by the cave
        for (RectangleRenderer shining : new RectangleRenderer[]{jellyfish, torpedo, bubble, blast, lamp})
            shining.setLightReception(ELightReception2D.NONE);
        headlight.setColor(HEADLIGHT).setIntensity(1.2f).setShadows(true);
        lighting.add(headlight);
    }

    private RectangleRenderer sprite(String texture, int width, int height) {
        RectangleRenderer sprite = new RectangleRenderer(EngineResources.TEXTURE_2D);
        sprite.setMainTextureChannel(texture);
        sprite.setReferenceDirection(EDirection.None);
        sprite.setScale(new Vector3f(width / (float) PPU, height / (float) PPU, 1));
        sprites.add(sprite);
        return sprite;
    }

    // The rock, its holes, its shadows and the lights of this dive
    private void take(SubmarineLevel level) {
        dive = level.dives();
        leaveDive();
        map = level.rock().map(resources.getResource(TileSet.class, "submarineTiles"));
        resources.addPreLoadedResource(map);
        rock = new LayersTileMapRenderer(EngineResources.TEXTURE_2D, false);
        rock.setTileMap(new TileMapInstance(map));
        rock.setCutout(TileLayer.DEFAULT_CATEGORY_NAME, ECutoutSide.OUTSIDE);
        rock.getTileMapRenderer(TileLayer.DEFAULT_CATEGORY_NAME)
                .setPosition(new Vector3f(SubmarineRock.left(), SubmarineRock.top(), 0));
        cutout.setSet(level.rock().zones());
        shadows = level.rock().shadowGrid();
        lighting.addOccluderGrid(shadows);

        for (float[] hung : level.lamps())
            lampLights.add(light(9, LAMP_LIGHT).setPosition(hung[0], hung[1]));
        for (SubmarineEnemy enemy : level.enemies())
            enemyLights.add(enemy.kind() == SubmarineEnemy.EKind.JELLYFISH ? light(6, JELLYFISH_LIGHT) : null);
    }

    private PointLight2D light(float size, Color4f color) {
        PointLight2D light = new PointLight2D(size, size);
        light.setColor(color);
        lighting.add(light);
        return light;
    }

    private void leaveDive() {
        if (map == null)
            return;
        rock.unload();
        resources.deleteResource(map);
        map = null;
        lighting.removeOccluderGrid(shadows);
        for (PointLight2D light : lampLights)
            lighting.remove(light);
        for (PointLight2D light : enemyLights) {
            if (light != null)
                lighting.remove(light);
        }
        lampLights.clear();
        enemyLights.clear();
    }

    /** Places the lights of this frame: the light image is drawn when the surface of the scene is started. */
    public void prepare(SubmarineLevel level) {
        if (dive != level.dives())
            take(level);
        part = time.isInterpolating() ? time.tickFraction() : 1;
        camera.getDrawnViewCenter(corner).sub(camera.getViewWidth() / 2, camera.getViewHeight() / 2);
        camera.snapToPixel(snappedCorner.set(corner));

        float distance = level.distance(part);
        float dark = Math.min(slope(distance, DARK_FROM, DARK_OVER), 1 - slope(distance, CLEAR_FROM, CLEAR_OVER));
        ambient.set(OPEN_WATER.x + (CAVE.x - OPEN_WATER.x) * dark, OPEN_WATER.y + (CAVE.y - OPEN_WATER.y) * dark,
                OPEN_WATER.z + (CAVE.z - OPEN_WATER.z) * dark, 1f);
        lighting.setAmbient(ambient);

        withTheView(distance + level.subX(part) + 0.5f, level.subY(part));
        headlight.setPosition(place.x, place.y);
        List<SubmarineEnemy> enemies = level.enemies();
        for (int i = 0; i < enemyLights.size(); ++i) {
            PointLight2D light = enemyLights.get(i);
            if (light != null)
                light.setEnabled(enemies.get(i).isAlive()).setPosition(enemies.get(i).x(), enemies.get(i).y(distance));
        }
    }

    private static float slope(float value, float from, float over) {
        return Math.max(0, Math.min(1, (value - from) / over));
    }

    // What goes with the view is rounded in it, then placed from its rounded corner: rounded in the world, it would go
    // forward and back by a pixel, its steps and those of the view not falling together
    private void withTheView(float x, float y) {
        camera.snapToPixel(place.set(x - corner.x, y - corner.y)).add(snappedCorner);
    }

    public void display(SubmarineLevel level) {
        // The left of the view not moved back, whatever its zoom
        float left = corner.x + (camera.getViewWidth() - SubmarineLevel.VIEW_WIDTH) / 2;
        for (int i = 0; i < backgrounds.length; ++i) {
            if (shown.contains(BACKGROUND_ELEMENTS[i])) {
                backgrounds[i].setOffset(-left * PPU * PACES[i], 0);
                backgrounds[i].display();
            }
        }
        if (shown.contains(ESubmarineElement.ROCK))
            rock.display();

        float distance = level.distance(part);
        if (shown.contains(ESubmarineElement.LAMPS)) {
            for (float[] hung : level.lamps())
                show(lamp, hung[0], hung[1]);
        }
        if (shown.contains(ESubmarineElement.ENEMIES))
            showEnemies(level, distance);
        if (shown.contains(ESubmarineElement.BOSS))
            showBoss(level.boss(), distance);
        if (shown.contains(ESubmarineElement.SPITS)) {
            for (SubmarineMover spit : level.spits())
                show(bubble, spit.x(part), spit.y(part));
        }
        if (shown.contains(ESubmarineElement.TORPEDOES))
            showTorpedoes(level);
        // Every other tenth of a second while nothing hits it
        if (shown.contains(ESubmarineElement.SUBMARINE) && (int) (level.safeSeconds() * 10) % 2 == 0) {
            withTheView(distance + level.subX(part), level.subY(part));
            draw(ship);
        }
        if (shown.contains(ESubmarineElement.BLASTS)) {
            for (SubmarineBlast explosion : level.blasts()) {
                frame(blast, Math.min(BLAST_FRAMES - 1, (int) (explosion.part() * BLAST_FRAMES)), BLAST_FRAMES);
                show(blast, explosion.x(), explosion.y());
            }
        }
    }

    private void showEnemies(SubmarineLevel level, float distance) {
        // By the distance, as its height
        frame(jellyfish, Math.floorMod((int) Math.floor(distance), JELLYFISH_FRAMES), JELLYFISH_FRAMES);
        for (SubmarineEnemy enemy : level.enemies()) {
            if (enemy.isAlive())
                show(enemy.kind() == SubmarineEnemy.EKind.MINE ? mine : jellyfish, enemy.x(), enemy.y(distance));
        }
    }

    private void showBoss(SubmarineBoss boss, float distance) {
        if (!boss.isAlive())
            return;
        if (boss.isHurt())
            large.setFlash(ColorList.White(), 0.8f);
        else
            large.clearFlash();
        if (boss.isWithView(distance)) {
            withTheView(boss.x(distance), boss.y(distance));
            draw(large);
        } else {
            show(large, boss.x(distance), boss.y(distance));
        }
    }

    // Turned, they have no pixel to fall on: not rounded
    private void showTorpedoes(SubmarineLevel level) {
        for (SubmarineMover shot : level.torpedoes()) {
            place.set(shot.x(part), shot.y(part));
            torpedo.setRotationZ(shot.angle());
            draw(torpedo);
        }
    }

    private void frame(RectangleRenderer sprite, int index, int count) {
        sprite.setTextureRegion(region.set(index / (float) count, (index + 1) / (float) count, 0, 1));
    }

    private void show(RectangleRenderer sprite, float x, float y) {
        camera.snapToPixel(place.set(x, y));
        draw(sprite);
    }

    private void draw(RectangleRenderer sprite) {
        sprite.setPosition(place);
        sprite.display();
    }

    public void unload() {
        leaveDive();
        lighting.remove(headlight);
        for (RepeatedImageRenderer background : backgrounds)
            background.unload();
        for (RectangleRenderer sprite : sprites)
            sprite.unload();
    }

    // Read or used by the tests

    /** Draws these elements alone from now on. */
    public void show(Set<ESubmarineElement> elements) {
        shown = EnumSet.copyOf(elements);
    }

    /** Where the last frame was between its two ticks: a frame alone knows it. */
    public float drawnPart() {
        return part;
    }

    public boolean shows(ESubmarineElement element) {
        return shown.contains(element);
    }
}
