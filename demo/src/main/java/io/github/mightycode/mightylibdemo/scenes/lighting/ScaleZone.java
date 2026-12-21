package io.github.mightycode.mightylibdemo.scenes.lighting;

import io.github.mightycode.mightylib.entities.ArcadeBodyComponent;
import io.github.mightycode.mightylib.entities.Cutout2DComponent;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.Occluder2DComponent;
import io.github.mightycode.mightylib.entities.SpriteComponent;
import io.github.mightycode.mightylib.graphics.renderer.EBlendMode;
import io.github.mightycode.mightylib.graphics.renderer.Material;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.CutoutOccluderGrid;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.OccluderGrids;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.PointLight2D;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.CutoutArcadeGrid;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import io.github.mightycode.mightylib.physics.arcade.EArcadeSide;
import io.github.mightycode.mightylib.physics.arcade.IArcadeGrid;
import io.github.mightycode.mightylib.physics.arcade.StackedArcadeGrid;
import io.github.mightycode.mightylib.physics.cutout.CutoutSet2D;
import io.github.mightycode.mightylib.physics.cutout.ECutoutSide;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.tweaks.BoolTweak;
import io.github.mightycode.mightylib.tweaks.IntTweak;
import io.github.mightycode.mightylib.tweaks.Tweaks;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

/**
 * The zone scale of Lighting2D: the cost of the lighting at the scale of a game. A map made by code (ScaleRoom, ten
 * screens), hundreds of torches with shadows (the tweak demo:lighting.scale_torches), moving platforms that carry an
 * occluder, doors that open and close by turns, an actor that carries a cutout zone through the hollow walls of the
 * bottom row (its collisions, its shadows and its drawing cut). The tweak demo:lighting.scale_view_only turns off the
 * torches whose light misses the view: the difference is what the others cost.
 */
public final class ScaleZone {
    public static final float WIDTH = ScaleRoom.COLUMNS * ScaleRoom.TILE;
    public static final float HEIGHT = ScaleRoom.ROWS * ScaleRoom.TILE;
    private static final int TILE = ScaleRoom.TILE;
    private static final float TORCH_SIZE = 220f;
    private static final float DOOR_SECONDS = 0.25f;
    private static final float ACTOR_SPEED = 90f;
    private static final Color4f TORCH = new Color4f(1f, 0.75f, 0.45f, 1f);

    // Tuned while the game runs: command tweak (debug mode)
    public static final IntTweak TORCHES = Tweaks.intValue("demo:lighting.scale_torches", 500)
            .range(0, ScaleRoom.MAX_TORCHES)
            .describe("Torches with shadows of the zone scale of Lighting2D, on and off the view");
    public static final BoolTweak VIEW_ONLY = Tweaks.boolValue("demo:lighting.scale_view_only", false)
            .describe("Only the torches of the zone scale whose light touches the view are on (measures the others)");

    private final Lighting2D lighting;
    private final ScaleRoom room;
    private final List<PointLight2D> torches = new ArrayList<>();
    private final float[] place = new float[2];
    private boolean viewOnly;
    private final ArcadeWorld2D physics;
    private final ArcadeBody actor;
    private float direction = 1f;
    private float doorTime;
    private int nextDoor;
    private final Material wallMaterial;
    private final Material hollowMaterial;
    private final Material flameMaterial;
    private final int wallColor = new Color4f(0.4f, 0.38f, 0.36f, 1f).toIntRGBA();
    private final int hollowColor = new Color4f(0.5f, 0.42f, 0.32f, 1f).toIntRGBA();
    private final int flameColor = new Color4f(1f, 0.85f, 0.5f, 1f).toIntRGBA();
    // The runs of wall cells, row by row: left, top, right, bottom in pixels of the world; rebuilt when a door changes
    private final float[] wallRuns;
    private int wallRunCount;
    private final float[] hollowRuns;
    private final int hollowRunCount;
    private final Vector2f viewCenter = new Vector2f();

    /**
     * @param set the cutout set of the scene (the one of its cutout image): the zone of the actor goes into it
     * @param x   the left of the zone, in pixels of the world
     * @param y   the top of the zone, in pixels of the world
     */
    public ScaleZone(Lighting2D lighting, EntityWorld world, ZoneShapes shapes, CutoutSet2D set, int x, int y) {
        this.lighting = lighting;
        room = new ScaleRoom(x, y, 11);
        shapes.rectangle(x, y, WIDTH, HEIGHT, new Color4f(0.55f, 0.5f, 0.45f, 1f));
        lighting.addOccluderGrid(OccluderGrids.of(room.walls(), 1f));
        lighting.addOccluderGrid(new CutoutOccluderGrid(OccluderGrids.of(room.hollow(), 1f), set,
                ECutoutSide.OUTSIDE));

        wallMaterial = new Material(EngineResources.COLOR_SHAPE_2D).setBlendMode(EBlendMode.ALPHA);
        hollowMaterial = new Material(EngineResources.COLOR_SHAPE_2D).setBlendMode(EBlendMode.ALPHA)
                .setCutout(ECutoutSide.OUTSIDE);
        flameMaterial = new Material(EngineResources.COLOR_SHAPE_2D).setBlendMode(EBlendMode.ALPHA);
        wallMaterial.retain();
        hollowMaterial.retain();
        flameMaterial.retain();
        // At most a run every other cell of a row
        wallRuns = new float[(ScaleRoom.COLUMNS / 2 + 1) * ScaleRoom.ROWS * 4];
        hollowRuns = new float[wallRuns.length];
        wallRunCount = Runs(room.walls(), wallRuns);
        hollowRunCount = Runs(room.hollow(), hollowRuns);

        // Platforms that carry their shadow across the rooms of the middle rows
        for (int roomRow = 1; roomRow < ScaleRoom.ROOMS_DOWN - 1; ++roomRow) {
            for (int roomColumn = roomRow % 2; roomColumn < ScaleRoom.ROOMS_ACROSS; roomColumn += 2) {
                float left = x + (roomColumn * ScaleRoom.ROOM_COLUMNS + 3) * TILE;
                float top = y + (roomRow * ScaleRoom.ROOM_ROWS + 11) * TILE;
                Entity platform = new MovingPlatform(left, left + 11 * TILE).setBox(left, top, 48, 12);
                platform.add(new SpriteComponent(ZoneShapes.rectangleOf(48, 12,
                        new Color4f(0.3f, 0.3f, 0.35f, 1f)))).setOwnsRenderer(true);
                platform.add(new Occluder2DComponent());
                world.add(platform);
            }
        }

        // The actor of the bottom row, its zone opening the hollow walls it walks through
        physics = new ArcadeWorld2D("scale").setPixelsPerUnit(1);
        physics.setGravity(0, 900).setGrid(new StackedArcadeGrid(room.walls(),
                new CutoutArcadeGrid(room.hollow(), set, ECutoutSide.OUTSIDE)));
        float floor = y + (ScaleRoom.ROWS - 1) * TILE;
        actor = physics.createActor(x + 3 * TILE, floor - 14, 10, 14);
        actor.setName("scale actor");
        Entity carrier = new Entity("scale actor");
        carrier.add(new ArcadeBodyComponent(actor));
        carrier.add(new SpriteComponent(ZoneShapes.rectangleOf(10, 14, new Color4f(0.85f, 0.85f, 0.95f, 1f))))
                .setOwnsRenderer(true);
        carrier.add(new Cutout2DComponent(40));
        world.add(carrier);

        setTorchCount(TORCHES.get());
    }

    // The runs of solid cells of a grid, row by row, into out: their count
    private static int Runs(IArcadeGrid grid, float[] out) {
        int count = 0;
        for (int row = 0; row < grid.rows(); ++row) {
            int start = -1;
            for (int column = 0; column <= grid.columns(); ++column) {
                boolean solid = column < grid.columns() && grid.cell(column, row) == EArcadeCell.SOLID;
                if (solid && start < 0)
                    start = column;
                if (!solid && start >= 0) {
                    out[count * 4] = grid.originX() + start * TILE;
                    out[count * 4 + 1] = grid.originY() + row * TILE;
                    out[count * 4 + 2] = grid.originX() + column * TILE;
                    out[count * 4 + 3] = grid.originY() + (row + 1) * TILE;
                    ++count;
                    start = -1;
                }
            }
        }
        return count;
    }

    private void setTorchCount(int count) {
        while (torches.size() < count) {
            room.torch(torches.size(), place);
            PointLight2D torch = new PointLight2D(TORCH_SIZE, TORCH_SIZE);
            torch.setColor(TORCH).setIntensity(1.3f).setShadows(true).setPosition(place[0], place[1]);
            lighting.add(torch);
            torches.add(torch);
        }
        while (torches.size() > count)
            lighting.remove(torches.remove(torches.size() - 1));
    }

    /** The torches of the zone now. */
    public int torchCount() {
        return torches.size();
    }

    /**
     * The step of the physics of the actor, before the update of the entities (the zone carried is the one of the
     * step).
     */
    public void step() {
        if (physics.willStep()) {
            if (actor.isOnWall(direction > 0 ? EArcadeSide.RIGHT : EArcadeSide.LEFT))
                direction = -direction;
            actor.setVelocityX(direction * ACTOR_SPEED);
        }
        physics.step();
    }

    /**
     * @param seconds the time of the frame
     * @param camera  the camera of the scene (the view, for the tweak view only)
     */
    public void update(float seconds, Camera2D camera) {
        setTorchCount(TORCHES.get());
        boolean onlyView = VIEW_ONLY.get();
        if (onlyView) {
            camera.getViewCenter(viewCenter);
            float halfWidth = camera.getViewWidth() * 0.5f + TORCH_SIZE * 0.5f;
            float halfHeight = camera.getViewHeight() * 0.5f + TORCH_SIZE * 0.5f;
            for (int i = 0; i < torches.size(); ++i) {
                PointLight2D torch = torches.get(i);
                torch.setEnabled(Math.abs(torch.getPosition().x() - viewCenter.x) <= halfWidth
                        && Math.abs(torch.getPosition().y() - viewCenter.y) <= halfHeight);
            }
        } else if (viewOnly) {
            for (int i = 0; i < torches.size(); ++i)
                torches.get(i).setEnabled(true);
        }
        viewOnly = onlyView;

        doorTime += seconds;
        if (doorTime >= DOOR_SECONDS && room.doorCount() > 0) {
            doorTime -= DOOR_SECONDS;
            room.switchDoor(nextDoor);
            nextDoor = (nextDoor + 1) % room.doorCount();
            wallRunCount = Runs(room.walls(), wallRuns);
        }
    }

    /** The walls, the hollow walls and the flames of the torches in the view, through this camera. */
    public void display(DrawBatch2D batch, Camera2D camera) {
        camera.getViewCenter(viewCenter);
        float left = viewCenter.x - camera.getViewWidth() * 0.5f;
        float top = viewCenter.y - camera.getViewHeight() * 0.5f;
        float right = left + camera.getViewWidth();
        float bottom = top + camera.getViewHeight();
        if (right < room.originX() || left > room.originX() + WIDTH || bottom < room.originY()
                || top > room.originY() + HEIGHT)
            return;

        drawRuns(batch, batch.state(wallMaterial, camera), wallRuns, wallRunCount, wallColor, left, top, right,
                bottom);
        drawRuns(batch, batch.state(hollowMaterial, camera), hollowRuns, hollowRunCount, hollowColor, left, top,
                right, bottom);
        int flames = batch.state(flameMaterial, camera, ELightReception2D.NONE);
        if (flames < 0)
            return;
        for (int i = 0; i < torches.size(); ++i) {
            PointLight2D torch = torches.get(i);
            float centerX = torch.getPosition().x();
            float centerY = torch.getPosition().y();
            if (centerX < left || centerX > right || centerY < top || centerY > bottom)
                continue;
            batch.quad(flames, 0, 0f, centerX - 3, centerY - 3, 0f, 0f, centerX + 3, centerY - 3, 1f, 0f,
                    centerX + 3, centerY + 3, 1f, 1f, centerX - 3, centerY + 3, 0f, 1f, flameColor);
        }
    }

    private static void drawRuns(DrawBatch2D batch, int state, float[] runs, int count, int color, float left,
                                 float top, float right, float bottom) {
        if (state < 0)
            return;
        for (int i = 0; i < count; ++i) {
            float runLeft = runs[i * 4];
            float runTop = runs[i * 4 + 1];
            float runRight = runs[i * 4 + 2];
            float runBottom = runs[i * 4 + 3];
            if (runRight < left || runLeft > right || runBottom < top || runTop > bottom)
                continue;
            batch.quad(state, 0, 0f, runLeft, runTop, 0f, 0f, runRight, runTop, 1f, 0f, runRight, runBottom, 1f, 1f,
                    runLeft, runBottom, 0f, 1f, color);
        }
    }

    public void unload() {
        physics.unregister();
        wallMaterial.release();
        hollowMaterial.release();
        flameMaterial.release();
    }
}
