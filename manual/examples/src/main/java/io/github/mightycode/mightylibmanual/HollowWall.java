package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.CutoutOccluderGrid;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.OccluderGrids;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.PointLight2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.ArrayArcadeGrid;
import io.github.mightycode.mightylib.physics.arcade.CutoutArcadeGrid;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import io.github.mightycode.mightylib.physics.arcade.IArcadeListener;
import io.github.mightycode.mightylib.physics.arcade.StackedArcadeGrid;
import io.github.mightycode.mightylib.physics.cutout.CutoutSet2D;
import io.github.mightycode.mightylib.physics.cutout.CutoutShapes;
import io.github.mightycode.mightylib.physics.cutout.CutoutZone2D;
import io.github.mightycode.mightylib.physics.cutout.ECutoutSide;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;

/**
 * A hollow wall: a circle of a cutout set removes the same pixels of a wall from its collisions (a cut arcade grid
 * stacked over the floor), from its shadows (a cut occluder grid) and from its drawing (a material seen outside the
 * zones). A walker goes through the hole; the floor under the circle stays whole. When the circle moves away while the
 * walker is in the wall, the walker is moved out to the nearest free place.
 */
// @start region=scene
public class HollowWall extends Scene {
    static final int CELL = 16;

    // One pixel of the physics per unit, like the camera of the scene
    private final ArcadeWorld2D physics = new ArcadeWorld2D("hollow");
    private CutoutZone2D stone;
    private ArcadeBody walker;
    private RectangleRenderer walkerSprite;
    private final Vector2f freePlace = new Vector2f();
    private int embeds;

    @Override
    public void launch(String[] args) {
        setClearColor(0.5f, 0.5f, 0.55f);
        Lighting2D lighting = enableLighting2D();
        lighting.setAmbient(new Color4f(0.1f, 0.1f, 0.15f, 1f));

        // The floor on the row 12, and the hollow wall in the column 12 above it: two layers
        ArrayArcadeGrid floor = new ArrayArcadeGrid(25, 15, CELL).fill(0, 12, 25, 3, EArcadeCell.SOLID);
        ArrayArcadeGrid hollow = new ArrayArcadeGrid(25, 15, CELL).fill(12, 0, 1, 12, EArcadeCell.SOLID);

        // The zones, in pixels of the physics: a circle of 24 pixels at the foot of the wall
        CutoutSet2D set = CutoutSet2D.of(physics);
        stone = new CutoutZone2D(CutoutShapes.circle(24)).setPosition(12 * CELL + CELL / 2, 12 * CELL - 8);
        set.add(stone);

        // Collisions: the hollow wall exists outside the zones, the floor is never cut
        physics.setGravity(0, 900).setGrid(new StackedArcadeGrid(floor,
                new CutoutArcadeGrid(hollow, set, ECutoutSide.OUTSIDE)));
        walker = physics.createActor(4 * CELL, 12 * CELL - 14, 10, 14).setVelocityX(60);

        // The wall closed on the walker (the circle moved away or shrank): out to the nearest free place
        physics.setListener(new IArcadeListener() {
            @Override
            public void onEmbed(ArcadeBody body) {
                ++embeds;
                if (physics.findFreePlace(body, 2 * CELL, body.mask(), freePlace))
                    body.setPosition(freePlace.x, freePlace.y);
            }
        });

        // Shadows: the same pixels stop the light
        lighting.addOccluderGrid(OccluderGrids.of(floor, 1f));
        lighting.addOccluderGrid(new CutoutOccluderGrid(OccluderGrids.of(hollow, 1f), set, ECutoutSide.OUTSIDE));
        lighting.add(new PointLight2D(300, 300).setShadows(true).setPosition(18 * CELL, 6 * CELL));

        // Drawing: the zones drawn into the cutout image of the scene, the wall seen outside them
        enableCutout2D().setSet(set);
        rectangle(0, 12 * CELL, 25 * CELL, 3 * CELL, new Color4f(0.35f, 0.3f, 0.3f, 1f));
        rectangle(12 * CELL, 0, CELL, 12 * CELL, new Color4f(0.6f, 0.55f, 0.5f, 1f)).setCutout(ECutoutSide.OUTSIDE);
        walkerSprite = rectangle(0, 0, 10, 14, new Color4f(0.9f, 0.9f, 1f, 1f));
    }

    private RectangleRenderer rectangle(float x, float y, float width, float height, Color4f color) {
        RectangleRenderer rectangle = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
        rectangle.setColorMode(color);
        rectangle.setSizePix(width, height);
        rectangle.setPosition(new Vector2f(x, y));
        addDisplayable(rectangle);
        return rectangle;
    }

    /** Moves the circle, in pixels of the physics: the hole follows at the next step and the next frame. */
    public void moveStone(int x, int y) {
        stone.setPosition(x, y);
    }

    ArcadeBody walker() {
        return walker;
    }

    ArcadeWorld2D physics() {
        return physics;
    }

    int embeds() {
        return embeds;
    }

    @Override
    public void update() {
        super.update();
        physics.step();
        walkerSprite.setPosition(new Vector2f(walker.pixelX(), walker.pixelY()));
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();
        super.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();
        physics.unregister();
    }
}
// @end
