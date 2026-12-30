package io.github.mightycode.mightylibdemo.scenes.lighting;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.CutoutOccluderGrid;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.IOccluderGrid2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.OccluderGrids;
import io.github.mightycode.mightylib.physics.CollisionCategories;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.ArrayArcadeGrid;
import io.github.mightycode.mightylib.physics.arcade.CutoutArcadeGrid;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import io.github.mightycode.mightylib.physics.arcade.IArcadeGrid;
import io.github.mightycode.mightylib.physics.arcade.IArcadeListener;
import io.github.mightycode.mightylib.physics.arcade.StackedArcadeGrid;
import io.github.mightycode.mightylib.physics.cutout.CutoutSet2D;
import io.github.mightycode.mightylib.physics.cutout.ECutoutSide;
import io.github.mightycode.mightylib.tweaks.IntTweak;
import io.github.mightycode.mightylib.tweaks.Tweaks;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The room of the zone cutout of Lighting2D, without GL: four layers of cells of 16 pixels at 1 pixel per unit
 * (cutoutRoom.tmj, the same as LAYOUT), the floor and the real walls whole, a hollow wall and a hollow floor that exist
 * outside the zones of the set, planks under the hollow floor, one way, that carry the actor over a pit where a zone
 * opens it, a bridge over a pit that exists only inside the zones; an actor that walks and jumps, with a step height.
 * The map has a fifth layer drawn only, in front of the actor (the foreground), neither solid nor opaque.
 * The two cut layers stop the light by the same pixels as they stop the actor (shadowGrids: the bridge makes a shadow
 * only where it exists). The zones come from the scene (an entity carries them). An actor caught in the grid
 * by a zone that moved away or shrank is moved out to the nearest free place (back to its start when there is none),
 * or the room refuses the change of the zones (REFUSE: beginChange() before it, the scene puts the zone back when
 * accepts() is false).
 */
public final class CutoutRoom {
    public static final int TILE = 16;
    public static final int COLUMNS = 40;
    public static final int ROWS = 20;
    // '#': floor and walls (Walls), 'H': the hollow wall (HollowWalls), 'P': the hollow floor (HollowWalls) over the
    // planks (Planks) in the same cell, 'B': the bridge (Bridge), 'F': the foreground (Foreground, drawn only)
    public static final String[] LAYOUT = {
            "########################################",
            "#             HH                       #",
            "#             HH                       #",
            "#             HH                       #",
            "#             HH                       #",
            "#             HH                       #",
            "#             HH                       #",
            "#             HH                       #",
            "#     FFFFFF  HH                       #",
            "#     FFFFFF  HH                       #",
            "#     FFFFFF  HH                       #",
            "#     FFFFFF  HH                       #",
            "#     FFFFFF  HH                       #",
            "#     FFFFFF  HH                       #",
            "##################PPPP####BBBBBB########",
            "##################    ####      ########",
            "##################    ####      ########",
            "########################################",
            "########################################",
            "########################################",
    };
    // The top of the floor, in tiles
    public static final int FLOOR_ROW = 14;
    public static final int ACTOR_WIDTH = 10;
    public static final int ACTOR_HEIGHT = 14;
    static final float RUN_SPEED = 90f;
    static final float JUMP_SPEED = 330f;
    // The farthest an actor caught in the grid is moved out, in pixels
    static final int FREE_PLACE_DISTANCE = 2 * TILE;

    /** What the room does when a change of the zones would catch the actor in the grid. */
    public enum EEmbedReaction {
        /** The change happens, the actor caught is moved out to the nearest free place at the end of the step. */
        MOVE_OUT,
        /** A change that would catch an actor is refused: the zone is put back as before ({@link #accepts}). */
        REFUSE
    }

    // Tuned while the game runs: command tweak (debug mode)
    public static final IntTweak STEP_HEIGHT = Tweaks.intValue("demo:cutout.step_height", 6).range(0, 16)
            .describe("Step height of the actor of the zone cutout, in pixels: the edges it walks up and down");

    private final ArcadeWorld2D world;
    private final CutoutSet2D set;
    private final ArcadeBody actor;
    private final CutoutArcadeGrid hollowCut;
    private final CutoutArcadeGrid bridgeCut;
    private final IOccluderGrid2D hollowShadows;
    private final IOccluderGrid2D bridgeShadows;
    private final int originX;
    private final int originY;
    private final float startX;
    private final float startY;
    private EEmbedReaction reaction = EEmbedReaction.MOVE_OUT;
    private int embeds;
    private final Vector2f freePlace = new Vector2f();
    private final List<ArcadeBody> caught = new ArrayList<>();
    // The actors caught before the change of the zones being read (beginChange)
    private final List<ArcadeBody> caughtBefore = new ArrayList<>();

    /**
     * @param walls  the floor and the real walls, whole
     * @param planks the planks under the hollow floor, one way, whole
     * @param hollow the hollow wall and the hollow floor, kept outside the zones
     * @param bridge the bridge, kept inside the zones
     * @param world  the physics world of the room, at 1 pixel per unit, without body
     */
    public CutoutRoom(IArcadeGrid walls, IArcadeGrid planks, IArcadeGrid hollow, IArcadeGrid bridge,
                      ArcadeWorld2D world) {
        this.world = Objects.requireNonNull(world, "world");
        set = CutoutSet2D.of(world);
        originX = walls.originX();
        originY = walls.originY();
        hollowCut = new CutoutArcadeGrid(hollow, set, ECutoutSide.OUTSIDE);
        bridgeCut = new CutoutArcadeGrid(bridge, set, ECutoutSide.INSIDE);
        world.setGravity(0, 900).setGrid(new StackedArcadeGrid(walls, planks, hollowCut, bridgeCut));
        // The same layers and the same sides for the light: what stops the actor stops the light
        float pixelsPerUnit = world.pixelsPerUnit();
        hollowShadows = new CutoutOccluderGrid(OccluderGrids.of(hollow, pixelsPerUnit), set, ECutoutSide.OUTSIDE);
        bridgeShadows = new CutoutOccluderGrid(OccluderGrids.of(bridge, pixelsPerUnit), set, ECutoutSide.INSIDE);
        startX = originX + 4 * TILE;
        startY = originY + FLOOR_ROW * TILE - ACTOR_HEIGHT;
        actor = world.createActor(startX, startY, ACTOR_WIDTH, ACTOR_HEIGHT);
        actor.setName("cutout actor");
        world.setListener(new IArcadeListener() {
            @Override
            public void onEmbed(ArcadeBody body) {
                ++embeds;
                moveOut(body);
            }
        });
    }

    // At the end of the step: the nearest free place within two tiles, else the start of the room, else the nearest
    // free place from the start. Caught there still (the room filled), it stays caught without another onEmbed
    private void moveOut(ArcadeBody body) {
        if (world.findFreePlace(body, FREE_PLACE_DISTANCE, body.mask(), freePlace)) {
            body.setPosition(freePlace.x, freePlace.y);
            return;
        }
        body.setPosition(startX, startY);
        if (world.findFreePlace(body, FREE_PLACE_DISTANCE, body.mask(), freePlace))
            body.setPosition(freePlace.x, freePlace.y);
    }

    /** What the room does when a change of the zones catches the actor in the grid. */
    public EEmbedReaction reaction() {
        return reaction;
    }

    public CutoutRoom setReaction(EEmbedReaction reaction) {
        this.reaction = Objects.requireNonNull(reaction, "reaction");
        return this;
    }

    /** Remembers the actors caught now, before a change of the zones that {@link #accepts} reads. */
    public void beginChange() {
        world.embeddedBodies(CollisionCategories.ALL_BITS, caughtBefore);
    }

    /**
     * Whether the zones as they are now may stay: always when the actor is moved out, else only when the change
     * caught no actor that was free at {@link #beginChange} (the scene puts the zone back as before when false). Read
     * after a zone moved or changed its shape, before the next step.
     */
    public boolean accepts() {
        if (reaction != EEmbedReaction.REFUSE)
            return true;
        world.embeddedBodies(CollisionCategories.ALL_BITS, caught);
        for (int i = 0; i < caught.size(); ++i) {
            if (!caughtBefore.contains(caught.get(i)))
                return false;
        }
        return true;
    }

    /** The actors caught in the grid since the room was made (onEmbed). */
    public int embeds() {
        return embeds;
    }

    // Whether this layer has a tile there in LAYOUT: 'P' in the layer of the hollow wall and in the one of the planks
    static boolean IsIn(char layer, int column, int row) {
        char kind = LAYOUT[row].charAt(column);
        return kind == layer || kind == 'P' && layer == 'H';
    }

    /** A layer of LAYOUT ('#', 'P', 'H', 'B') as an array grid at this origin (the tests, without the map). */
    public static ArrayArcadeGrid LayoutGrid(char layer, int originX, int originY) {
        EArcadeCell cell = layer == 'P' ? EArcadeCell.ONE_WAY : EArcadeCell.SOLID;
        ArrayArcadeGrid grid = new ArrayArcadeGrid(COLUMNS, ROWS, TILE).setOrigin(originX, originY);
        for (int row = 0; row < ROWS; ++row) {
            for (int column = 0; column < COLUMNS; ++column) {
                if (IsIn(layer, column, row))
                    grid.set(column, row, cell);
            }
        }
        return grid;
    }

    /**
     * The commands of a tick, before the step: run left or right, jump from the ground.
     * @param stepHeight the step height of the actor in pixels (STEP_HEIGHT in the scene)
     */
    public void input(boolean left, boolean right, boolean jump, int stepHeight) {
        actor.setStepHeight(stepHeight);
        actor.setVelocityX(((right ? 1 : 0) - (left ? 1 : 0)) * RUN_SPEED);
        if (jump && actor.isOnGround())
            actor.setVelocityY(-JUMP_SPEED);
    }

    public ArcadeWorld2D world() {
        return world;
    }

    /** The zones that cut the hollow wall and show the bridge. */
    public CutoutSet2D set() {
        return set;
    }

    /** The occluder grids of the hollow wall and of the bridge, cut as the collisions are: to add to the lighting. */
    public IOccluderGrid2D[] shadowGrids() {
        return new IOccluderGrid2D[]{hollowShadows, bridgeShadows};
    }

    // The collision grids of the hollow wall and of the bridge, cut (the tests compare them with shadowGrids)
    CutoutArcadeGrid hollowGrid() {
        return hollowCut;
    }

    CutoutArcadeGrid bridgeGrid() {
        return bridgeCut;
    }

    public ArcadeBody actor() {
        return actor;
    }

    public int originX() {
        return originX;
    }

    public int originY() {
        return originY;
    }
}
