package io.github.mightycode.mightylib.physics.arcade;

import java.util.Arrays;
import java.util.List;

// The step of an ArcadeWorld2D, in order: carriers chosen, kinematic solids moved (pushing and carrying the actors),
// actors moved (pushing the pushable ones, carrying their riders), contacts probed, events given to the listener.
//
// Every move is one pixel on one axis, all or nothing: the mover and what it must push (its group) are checked
// first, then moved together by the same pixel, then the riders of the group are carried by the same pixel, the front
// ones first. A body never blocks one that already overlaps it (only the pixel that enters a body or a cell is
// tested): a body placed inside a wall, or crushed into a solid, gets out freely.
//
// Allocation free once its arrays are large enough: searches and groups are stacks in reused arrays.
final class ArcadeSolver {
    private static final int X = 0;
    private static final int Y = 1;

    private final ArcadeWorld2D world;
    private final List<ArcadeBody> bodies;
    private final ArcadeEvents events;

    // Bodies found by the searches, used as a stack: a search appends after the ones of its callers, which drop
    // theirs (truncate) once done
    private ArcadeBody[] found = new ArcadeBody[32];
    private int foundCount;
    // Bodies checked able to move in the current one-pixel move, in the order they were checked
    private ArcadeBody[] group = new ArcadeBody[32];
    private int groupCount;
    // Actors a kinematic solid could not push in its current pixel: crushed if it goes on
    private ArcadeBody[] crushed = new ArcadeBody[8];
    // The solid that crushes each of them (a part of the set that moves)
    private ArcadeBody[] crushers = new ArcadeBody[8];
    private int crushedCount;
    // The kinematic solids of the current one-pixel move: a solid, then the solids attached to it
    private ArcadeBody[] movers = new ArcadeBody[4];
    private int moverCount;

    private int moveMark;
    private int checkMark;
    private int searchMark;
    // Mark of the current step: the bodies an actor chose as its carrier in it (riddenMark)
    private int stepMark;
    private boolean stuckIncompressible;

    // What refused the last move of an actor: a body, or the cell (blockingColumn, blockingRow) when null
    private ArcadeBody blockingBody;
    // A box of a cell of the grid, read by the grid (left, top, width, height)
    private final int[] box = new int[4];
    private int blockingColumn;
    private int blockingRow;

    private final ArcadeSpatialHash hash = new ArcadeSpatialHash();
    // Searches through every body instead of the spatial hash (the tests compare both)
    private boolean exhaustive;

    // Read at the start of each step
    private IArcadeGrid grid;
    private float pixelsPerUnit;

    ArcadeSolver(ArcadeWorld2D world, List<ArcadeBody> bodies, ArcadeEvents events) {
        this.world = world;
        this.bodies = bodies;
        this.events = events;
    }

    void setExhaustive(boolean exhaustive) {
        this.exhaustive = exhaustive;
    }

    ArcadeSpatialHash hash() {
        return hash;
    }

    // Called by the world when a body leaves it
    void removed(ArcadeBody body) {
        hash.remove(body);
    }

    // The game put, moved or resized a body of the world (add, setPosition, setSize): the hash follows at once, the
    // searches and the queries between the steps see it where it is
    void moved(ArcadeBody body) {
        hash.update(body);
    }

    void step(float seconds) {
        grid = world.grid();
        pixelsPerUnit = world.pixelsPerUnit();

        ++stepMark;
        for (int i = 0; i < bodies.size(); ++i) {
            ArcadeBody body = bodies.get(i);
            ArcadeBody previous = body.carrier;
            chooseCarrier(body);
            if (previous != null && body.carrier == null)
                leaveCarrier(body);
        }

        for (int i = 0; i < bodies.size(); ++i) {
            ArcadeBody body = bodies.get(i);
            if (body.role() == EArcadeRole.KINEMATIC && body.attachedTo == null)
                stepKinematic(body, seconds);
        }

        for (int i = 0; i < bodies.size(); ++i) {
            ArcadeBody body = bodies.get(i);
            if (body.role() == EArcadeRole.ACTOR)
                stepActor(body, seconds * body.timeScale());
        }

        for (int i = 0; i < bodies.size(); ++i)
            readCarrierVelocity(bodies.get(i));
        for (int i = 0; i < bodies.size(); ++i)
            updateContacts(bodies.get(i));
    }

    // ---- Carriers ----

    // The body an actor rides during this step, among the ones whose top its bottom touches: the one it rode in the
    // previous step if it still stands on it (two platforms that cross keep their riders), else the first one in the
    // order of the world
    private void chooseCarrier(ArcadeBody body) {
        ArcadeBody previous = body.carrier;
        body.carrier = null;
        if (body.role() != EArcadeRole.ACTOR)
            return;
        if (body.attachedTo != null) {
            if (body.attachedTo.inWorld)
                body.carrier = body.attachedTo;
            return;
        }

        int start = searchEntering(body, Y, 1);
        for (int i = start; i < foundCount; ++i) {
            ArcadeBody other = found[i];
            if (!carries(other, body) || body.ignores(other))
                continue;

            if (body.carrier == null)
                body.carrier = other;
            if (other == previous) {
                body.carrier = other;
                break;
            }
        }
        truncate(start);
        if (body.carrier != null)
            body.carrier.riddenMark = stepMark;
    }

    // Whether this actor stands on that body (and rides it)
    private static boolean carries(ArcadeBody body, ArcadeBody rider) {
        return rider.sees(body);
    }

    // Nothing carries the actor any more: in the air, it goes on at the velocity of what carried it in the last step.
    // Not on the ground, where nothing would slow it down; never downward, which would shorten a jump
    private void leaveCarrier(ArcadeBody body) {
        if (!body.keepsCarrierVelocity || isBlocked(body, Y, 1))
            return;
        body.velocityX += body.carrierVelocityX;
        body.velocityY += Math.min(0, body.carrierVelocityY);
    }

    // Once every body moved: the velocity of the carrier of this step, and of the ones that carry it
    private static void readCarrierVelocity(ArcadeBody body) {
        float velocityX = 0;
        float velocityY = 0;
        for (ArcadeBody carrier = body.carrier; carrier != null; carrier = carrier.carrier) {
            if (carrier.role() == EArcadeRole.KINEMATIC) {
                ArcadeBody solid = carrier.attachedTo == null ? carrier : carrier.attachedTo;
                velocityX += solid.movedVelocityX;
                velocityY += solid.movedVelocityY;
            } else {
                velocityX += carrier.velocityX * carrier.timeScale();
                velocityY += carrier.velocityY * carrier.timeScale();
            }
        }
        body.carrierVelocityX = velocityX;
        body.carrierVelocityY = velocityY;
    }

    // ---- Kinematic solids ----

    // With the solids attached to it: one rigid set, moved pixel by pixel together
    private void stepKinematic(ArcadeBody body, float worldSeconds) {
        float seconds = worldSeconds * body.timeScale();
        body.movedVelocityX = velocityOf(body.velocityX, body, body.pendingX, worldSeconds);
        body.movedVelocityY = velocityOf(body.velocityY, body, body.pendingY, worldSeconds);
        body.remainderX += body.velocityX * pixelsPerUnit * seconds + body.pendingX;
        body.remainderY += body.velocityY * pixelsPerUnit * seconds + body.pendingY;
        body.pendingX = 0;
        body.pendingY = 0;
        findMovers(body);

        int moveX = Math.round(body.remainderX);
        body.remainderX -= moveX;
        int signX = Integer.signum(moveX);
        for (int left = moveX; left != 0; left -= signX) {
            if (!moveKinematic(X, signX)) {
                body.remainderX = 0;
                body.movedVelocityX = 0;
                break;
            }
        }

        int moveY = Math.round(body.remainderY);
        body.remainderY -= moveY;
        int signY = Integer.signum(moveY);
        for (int left = moveY; left != 0; left -= signY) {
            if (!moveKinematic(Y, signY)) {
                body.remainderY = 0;
                body.movedVelocityY = 0;
                break;
            }
        }
        for (int i = 0; i < moverCount; ++i)
            movers[i] = null;
        moverCount = 0;
    }

    // Velocity of an axis with the displacement asked for the step (physics pixels), in units per second
    private float velocityOf(float velocity, ArcadeBody body, float pending, float worldSeconds) {
        float asked = pending == 0 || worldSeconds == 0 ? 0 : pending / pixelsPerUnit / worldSeconds;
        return velocity * body.timeScale() + asked;
    }

    // The solid and the solids attached to it that are in the world
    private void findMovers(ArcadeBody solid) {
        moverCount = 0;
        movers = append(movers, moverCount++, solid);
        for (int i = 0; i < solid.attachedCount; ++i) {
            ArcadeBody part = solid.attached[i];
            if (part.role() == EArcadeRole.KINEMATIC && part.inWorld)
                movers = append(movers, moverCount++, part);
        }
    }

    // One pixel of the movers, pushing the actors they enter; false when an incompressible actor stops them.
    // An actor they cannot push is crushed: the solids go on through it.
    private boolean moveKinematic(int axis, int sign) {
        ++moveMark;
        ++checkMark;
        groupCount = 0;
        crushedCount = 0;
        stuckIncompressible = false;

        for (int i = 0; i < moverCount; ++i)
            movers[i].leavingMark = moveMark;
        for (int i = 0; i < moverCount; ++i)
            pushEntered(movers[i], axis, sign);

        if (stuckIncompressible) {
            groupCount = 0;
            crushedCount = 0;
            return false;
        }

        moveGroup(true, axis, sign);
        for (int i = 0; i < crushedCount; ++i) {
            events.crush(crushed[i], crushers[i]);
            crushed[i] = null;
            crushers[i] = null;
        }
        crushedCount = 0;
        return true;
    }

    // The actors a solid enters: in the group when they can move, else crushed (once, by the first part of a set)
    private void pushEntered(ArcadeBody solid, int axis, int sign) {
        int start = searchEntering(solid, axis, sign);
        for (int i = start; i < foundCount; ++i) {
            ArcadeBody actor = found[i];
            if (actor.role() != EArcadeRole.ACTOR || !pushes(solid, actor, axis, sign) || isCrushed(actor))
                continue;

            int groupStart = groupCount;
            if (!canMove(actor, axis, sign, true, 1)) {
                dropGroupAfter(groupStart);
                crushed = append(crushed, crushedCount, actor);
                crushers = append(crushers, crushedCount++, solid);
            }
        }
        truncate(start);
    }

    private boolean isCrushed(ArcadeBody actor) {
        for (int i = 0; i < crushedCount; ++i) {
            if (crushed[i] == actor)
                return true;
        }
        return false;
    }

    // Whether this solid is about to move with the current one-pixel move: it leaves the way of what it pushes
    private boolean leaves(ArcadeBody solid) {
        return solid.leavingMark == moveMark && solid.moveMark != moveMark;
    }

    // Whether a kinematic solid pushes this actor it enters
    private static boolean pushes(ArcadeBody solid, ArcadeBody actor, int axis, int sign) {
        if (solid.oneWay)
            return axis == Y && sign < 0 && !actor.ignores(solid) && actor.sees(solid);
        return actor.sees(solid);
    }

    // ---- Actors ----

    private void stepActor(ArcadeBody body, float seconds) {
        float gravityX = world.gravityX();
        float gravityY = world.gravityY();
        body.startVelocityY = body.velocityY;
        // Its time stands still: against a wall, its velocity is not a hit
        if (body.timeScale() == 0)
            return;
        body.velocityX += gravityX * body.gravityScale * seconds;
        body.velocityY += gravityY * body.gravityScale * seconds;
        if (body.velocityY > body.maxFallSpeed)
            body.velocityY = body.maxFallSpeed;

        body.remainderX += body.velocityX * pixelsPerUnit * seconds;
        int moveX = Math.round(body.remainderX);
        body.remainderX -= moveX;
        // Steps walked up and down only from the ground at the start of the step, and not when it jumps
        boolean steps = body.stepHeight > 0 && body.isOnGround() && body.startVelocityY >= 0;
        int startX = body.x;
        if (!moveActor(body, X, moveX, steps) && body.velocityX != 0) {
            // Against what blocks it after its move (arrived exactly there, or already there): a hit now, unless it
            // is a step it walks up at the next pixel
            int sign = body.velocityX > 0 ? 1 : -1;
            if (isBlocked(body, X, sign) && !(steps && climbHeight(body, sign) > 0))
                block(body, X, sign);
        }
        if (steps && body.x != startX)
            stepDown(body);

        body.remainderY += body.velocityY * pixelsPerUnit * seconds;
        int moveY = Math.round(body.remainderY);
        body.remainderY -= moveY;
        if (!moveActor(body, Y, moveY, false) && body.velocityY != 0) {
            // Unless it is a corner it slides around at the next pixel up
            int sign = body.velocityY > 0 ? 1 : -1;
            if (isBlocked(body, Y, sign) && !(sign < 0 && cornerShift(body, signOf(body.velocityX)) != 0))
                block(body, Y, sign);
        }
    }

    private static int signOf(float value) {
        return value > 0 ? 1 : value < 0 ? -1 : 0;
    }

    // A move of an actor asked by the game between the steps (ArcadeBody.move): x then y, pixel by pixel with the
    // rules of a step (pushes, riders); its velocity stays, no hit event. Returns whether an axis was blocked.
    boolean move(ArcadeBody body, float dx, float dy) {
        grid = world.grid();
        pixelsPerUnit = world.pixelsPerUnit();
        body.remainderX += dx * pixelsPerUnit;
        int moveX = Math.round(body.remainderX);
        body.remainderX -= moveX;
        boolean blocked = false;
        // Not when the game moves it up or it jumps
        boolean steps = body.stepHeight > 0 && body.isOnGround() && dy >= 0 && body.velocityY >= 0;
        int startX = body.x;
        int across = signOf(dx);
        if (moveNow(body, X, moveX, steps, across)) {
            body.remainderX = 0;
            blocked = true;
        }
        if (steps && body.x != startX)
            stepDown(body);
        body.remainderY += dy * pixelsPerUnit;
        int moveY = Math.round(body.remainderY);
        body.remainderY -= moveY;
        if (moveNow(body, Y, moveY, false, across)) {
            body.remainderY = 0;
            blocked = true;
        }
        return blocked;
    }

    private boolean moveNow(ArcadeBody body, int axis, int pixels, boolean steps, int across) {
        int sign = Integer.signum(pixels);
        for (int left = pixels; left != 0; left -= sign) {
            ++moveMark;
            if (!movePixel(body, axis, sign) && !passes(body, axis, sign, steps, across))
                return true;
        }
        return false;
    }

    // Moves the actor pixel by pixel; returns whether it was blocked (hit, speed of the axis stopped or bounced).
    // steps: a blocked pixel along x may be a step it walks up.
    private boolean moveActor(ArcadeBody body, int axis, int pixels, boolean steps) {
        int sign = Integer.signum(pixels);
        for (int left = pixels; left != 0; left -= sign) {
            ++moveMark;
            if (!movePixel(body, axis, sign) && !passes(body, axis, sign, steps, signOf(body.velocityX))) {
                block(body, axis, sign);
                return true;
            }
        }
        return false;
    }

    // A pixel just refused, passed another way: up a step along x, around a corner going up
    private boolean passes(ArcadeBody body, int axis, int sign, boolean steps, int across) {
        if (axis == X)
            return steps && climb(body, sign);
        return sign < 0 && slideAroundCorner(body, across);
    }

    // ---- Corners ----

    // The least shift along x (signed, 0 for none), within the corner correction of the actor, that frees its pixel
    // up, just refused (blockingBody): each place on the way free, and the pixel above the last one. Never against its
    // move along x (across: the sign of it; 0: both sides tried, the left one first)
    private int cornerShift(ArcadeBody body, int across) {
        // Stopped by what stands on it, which would move along with it
        if (blockingBody != null && blockingBody.carrier == body)
            return 0;

        boolean left = across <= 0;
        boolean right = across >= 0;
        for (int shift = 1; shift <= body.cornerCorrection && (left || right); ++shift) {
            left = left && isFree(body, body.x - shift, body.y, 1, body.height);
            if (left && isFree(body, body.x - shift, body.y - 1, body.width, 1))
                return -shift;
            right = right && isFree(body, body.x + body.width - 1 + shift, body.y, 1, body.height);
            if (right && isFree(body, body.x + shift, body.y - 1, body.width, 1))
                return shift;
        }
        return 0;
    }

    // Slides around a corner: along x by its shift, then one pixel up, by the rules of the solver (riders); false when
    // there is no way around, or a pixel is refused after all (the actor stays where it went)
    private boolean slideAroundCorner(ArcadeBody body, int across) {
        int shift = cornerShift(body, across);
        if (shift == 0)
            return false;

        int sign = Integer.signum(shift);
        for (int left = shift; left != 0; left -= sign) {
            ++moveMark;
            if (!movePixel(body, X, sign))
                return false;
        }
        ++moveMark;
        return movePixel(body, Y, -1);
    }

    // ---- Steps ----

    // The least height (1 to the step height of the actor) that frees the pixel along x: the rows above the actor up
    // to it free, and the actor moved by (sign, -height) overlapping nothing that blocks it; 0 for none
    private int climbHeight(ArcadeBody body, int sign) {
        for (int height = 1; height <= body.stepHeight; ++height) {
            if (!isFree(body, body.x, body.y - height, body.width, 1))
                return 0;
            if (isFree(body, body.x + sign, body.y - height, body.width, body.height))
                return height;
        }
        return 0;
    }

    // Walks up a step: up by its height, then one pixel along x, by the rules of the solver (riders, pushes); false
    // when there is no step, or a pixel is refused after all (the actor stays where it went)
    private boolean climb(ArcadeBody body, int sign) {
        int height = climbHeight(body, sign);
        if (height == 0)
            return false;

        for (int i = 0; i < height; ++i) {
            ++moveMark;
            if (!movePixel(body, Y, -1))
                return false;
        }
        ++moveMark;
        return movePixel(body, X, sign);
    }

    // Walks down a step: an actor left without support after its move along x goes down to the least support
    // within its step height, by the rules of the solver; none: it falls as usual
    private void stepDown(ArcadeBody body) {
        if (body.isDroppingThrough() || isBlocked(body, Y, 1))
            return;

        // Support tried at each height in turn, the actor placed there for the check only (the hash keeps its
        // place: the searches exclude the actor itself); not blocked at a height = free to go one pixel further
        int startY = body.y;
        int height = 0;
        for (int tried = 1; tried <= body.stepHeight && height == 0; ++tried) {
            body.y = startY + tried;
            if (isBlocked(body, Y, 1))
                height = tried;
            body.y = startY;
        }

        for (int i = 0; i < height; ++i) {
            ++moveMark;
            if (!movePixel(body, Y, 1))
                return;
        }
    }

    // The contacts of an actor on the ground without the sides where only a step stops it, that it walks up at its
    // next pixel: no wall
    private int withoutSteps(ArcadeBody body, int contacts) {
        int left = 1 << EArcadeSide.LEFT.ordinal();
        int right = 1 << EArcadeSide.RIGHT.ordinal();
        if ((contacts & left) != 0 && climbHeight(body, -1) > 0)
            contacts &= ~left;
        if ((contacts & right) != 0 && climbHeight(body, 1) > 0)
            contacts &= ~right;
        return contacts;
    }

    // Whether the actor would find a support past this side (sign: -1 left, 1 right): on a step it would walk up, or
    // under the pixel column just beside it, at the height of its feet or down to its step height (the actor made
    // this column for the check only, as stepDown)
    boolean hasGroundAhead(ArcadeBody body, int sign) {
        grid = world.grid();
        if (body.stepHeight > 0 && isBlocked(body, X, sign) && climbHeight(body, sign) > 0)
            return true;

        int startX = body.x;
        int startY = body.y;
        int width = body.width;
        body.x = sign > 0 ? startX + width : startX - 1;
        body.width = 1;
        boolean ground = false;
        for (int down = 0; down <= body.stepHeight && !ground; ++down) {
            body.y = startY + down;
            ground = isBlocked(body, Y, 1);
        }
        body.x = startX;
        body.y = startY;
        body.width = width;
        return ground;
    }

    // Whether a box (physics pixels) overlaps no solid cell of the grid and no body that blocks the actor, by its
    // mask: one-way bodies, the bodies it overlaps already and those standing on it, that move along with it, left out
    private boolean isFree(ArcadeBody body, int left, int top, int width, int height) {
        if (!world.fitsPixels(left, top, (long) left + width, (long) top + height))
            return false;

        int right = left + width;
        int bottom = top + height;
        if (exhaustive) {
            for (int i = 0; i < bodies.size(); ++i) {
                if (blocksBox(body, bodies.get(i), left, top, right, bottom))
                    return false;
            }
            return true;
        }

        int count = hash.query(left, top, right, bottom);
        boolean free = true;
        for (int i = 0; i < count && free; ++i)
            free = !blocksBox(body, hash.result(i), left, top, right, bottom);
        hash.releaseResults();
        return free;
    }

    private static boolean blocksBox(ArcadeBody body, ArcadeBody other, int left, int top, int right, int bottom) {
        return other != body && other.inWorld && !other.oneWay && body.sees(other)
                && overlaps(other, left, top, right, bottom) && !overlaps(other, body)
                && !(other.carrier == body && other.y + other.height <= body.y);
    }

    // One pixel of an actor with its group, then its riders; false (nothing moved) when blocked
    private boolean movePixel(ArcadeBody body, int axis, int sign) {
        ++checkMark;
        groupCount = 0;
        blockingBody = null;
        if (!canMove(body, axis, sign, false, 0)) {
            groupCount = 0;
            return false;
        }

        moveGroup(false, axis, sign);
        return true;
    }

    // Whether the actor would be blocked by a move of one pixel (nothing moves)
    private boolean isBlocked(ArcadeBody body, int axis, int sign) {
        ++moveMark;
        ++checkMark;
        groupCount = 0;
        blockingBody = null;
        boolean blocked = !canMove(body, axis, sign, false, 0);
        groupCount = 0;
        return blocked;
    }

    private void block(ArcadeBody body, int axis, int sign) {
        if (axis == X) {
            hit(body, sign > 0 ? EArcadeSide.RIGHT : EArcadeSide.LEFT, body.velocityX);
            body.remainderX = 0;
            body.velocityX = body.speedAfterHit(body.velocityX);
        } else {
            hit(body, sign > 0 ? EArcadeSide.BOTTOM : EArcadeSide.TOP, body.velocityY);
            body.remainderY = 0;
            body.velocityY = body.speedAfterHit(body.velocityY);
        }
    }

    // A hit on a side not touched at the end of the previous step becomes an event
    private void hit(ArcadeBody body, EArcadeSide side, float velocity) {
        if (!body.isTouching(side))
            events.hit(body, side, Math.abs(velocity), blockingBody, blockingBody == null ? blockingColumn : 0,
                    blockingBody == null ? blockingRow : 0);
    }

    // ---- One-pixel moves ----

    // Whether the actor can move by one pixel with what it must push, which joins the group (after it, in the order
    // checked). Pushed by a kinematic solid (byKinematic), an actor pushes every blocking actor it enters; otherwise
    // it pushes the pushable ones, horizontally only. Going up, it always pushes its riders. Remembered for the
    // current check (checkMark).
    private boolean canMove(ArcadeBody body, int axis, int sign, boolean byKinematic, int depth) {
        if (body.checkMark == checkMark)
            return body.checkResult;

        body.checkMark = checkMark;
        body.checkResult = false;
        boolean movable = body.moveMark != moveMark && canMoveUnchecked(body, axis, sign, byKinematic, depth);
        body.checkResult = movable;
        if (movable)
            group = append(group, groupCount++, body);
        else if (body.incompressible)
            stuckIncompressible = true;
        return movable;
    }

    private boolean canMoveUnchecked(ArcadeBody body, int axis, int sign, boolean byKinematic, int depth) {
        if (gridBlocks(body, axis, sign)) {
            if (depth == 0)
                blockingBody = null;
            return false;
        }

        boolean up = axis == Y && sign < 0;
        boolean movable = true;
        int start = searchEntering(body, axis, sign);
        for (int i = start; i < foundCount && movable; ++i) {
            ArcadeBody other = found[i];
            if (other.role() == EArcadeRole.KINEMATIC) {
                movable = leaves(other) || !blocksActor(other, body, axis, sign);
            } else {
                boolean rider = up && other.carrier == body;
                if (!rider && !blocksActor(other, body, axis, sign))
                    continue;

                if (rider || byKinematic || (axis == X && other.pushable))
                    movable = canMove(other, axis, sign, byKinematic, depth + 1);
                else
                    movable = false;
            }

            if (!movable && depth == 0)
                blockingBody = other;
        }
        truncate(start);
        return movable;
    }

    // Whether this body blocks an actor that enters it by one pixel
    private static boolean blocksActor(ArcadeBody other, ArcadeBody actor, int axis, int sign) {
        if (other.oneWay)
            return axis == Y && sign > 0 && !actor.ignores(other) && actor.sees(other);
        return actor.sees(other);
    }

    // The group checked can move: the movers (withMovers: the kinematic solids) and the group move by one pixel, then
    // the riders of all of them are carried, the front ones first
    private void moveGroup(boolean withMovers, int axis, int sign) {
        int riders = foundCount;
        int solids = withMovers ? moverCount : 0;
        ++searchMark;
        for (int i = 0; i < solids; ++i)
            findRiders(movers[i]);
        for (int i = 0; i < groupCount; ++i)
            findRiders(group[i]);
        sortFrontFirst(riders, axis, sign);

        for (int i = 0; i < solids; ++i)
            shift(movers[i], axis, sign);
        for (int i = 0; i < groupCount; ++i) {
            shift(group[i], axis, sign);
            group[i] = null;
        }
        groupCount = 0;

        for (int i = riders; i < foundCount; ++i) {
            ArcadeBody rider = found[i];
            if (rider.moveMark == moveMark)
                continue;

            ++checkMark;
            groupCount = 0;
            if (canMove(rider, axis, sign, false, 1))
                moveGroup(false, axis, sign);
            else
                groupCount = 0;
        }
        truncate(riders);
    }

    private void shift(ArcadeBody body, int axis, int sign) {
        if (axis == X)
            body.x += sign;
        else
            body.y += sign;
        body.moveMark = moveMark;
        hash.update(body);
    }

    // Appends the riders of the carrier not listed yet (searchMark): actors that chose it, standing on it or
    // attached to it
    private void findRiders(ArcadeBody carrier) {
        for (int i = 0; i < carrier.attachedCount; ++i)
            addRider(carrier, carrier.attached[i]);
        if (carrier.riddenMark != stepMark)
            return;

        int start = searchEntering(carrier, Y, -1);
        int kept = start;
        for (int i = start; i < foundCount; ++i) {
            ArcadeBody rider = found[i];
            if (isNewRider(carrier, rider)) {
                rider.searchMark = searchMark;
                found[kept++] = rider;
            }
        }
        truncate(kept);
    }

    private void addRider(ArcadeBody carrier, ArcadeBody rider) {
        if (rider.inWorld && isNewRider(carrier, rider)) {
            rider.searchMark = searchMark;
            found = append(found, foundCount++, rider);
        }
    }

    private boolean isNewRider(ArcadeBody carrier, ArcadeBody rider) {
        return rider.carrier == carrier && rider.searchMark != searchMark && rider.moveMark != moveMark;
    }

    // Sorts found[from..] so that the body furthest in the direction of the move comes first (then in the order of
    // the world): a rider is never stopped by one behind it that has not moved yet
    private void sortFrontFirst(int from, int axis, int sign) {
        for (int i = from + 1; i < foundCount; ++i) {
            ArcadeBody body = found[i];
            int j = i - 1;
            while (j >= from && isBefore(body, found[j], axis, sign)) {
                found[j + 1] = found[j];
                --j;
            }
            found[j + 1] = body;
        }
    }

    private static boolean isBefore(ArcadeBody a, ArcadeBody b, int axis, int sign) {
        int frontA = (axis == X ? a.x : a.y) * sign;
        int frontB = (axis == X ? b.x : b.y) * sign;
        if (frontA != frontB)
            return frontA > frontB;
        return a.index < b.index;
    }

    // Forgets the members of the group from this place (an actor that could not be pushed): they are checked again
    // if another one needs them
    private void dropGroupAfter(int place) {
        for (int i = place; i < groupCount; ++i) {
            group[i].checkMark = checkMark - 1;
            group[i] = null;
        }
        groupCount = place;
    }

    // ---- Searches ----

    // Appends to found the bodies of the world entered by a move of the body by one pixel (overlapping the strip of
    // pixels in front of it, not overlapping the body already), in the order of the world; returns where they start
    private int searchEntering(ArcadeBody body, int axis, int sign) {
        int left;
        int top;
        int right;
        int bottom;
        if (axis == X) {
            left = sign > 0 ? body.x + body.width : body.x - 1;
            right = left + 1;
            top = body.y;
            bottom = body.y + body.height;
        } else {
            top = sign > 0 ? body.y + body.height : body.y - 1;
            bottom = top + 1;
            left = body.x;
            right = body.x + body.width;
        }

        int start = foundCount;
        if (exhaustive) {
            for (int i = 0; i < bodies.size(); ++i) {
                ArcadeBody other = bodies.get(i);
                if (other != body && overlaps(other, left, top, right, bottom) && !overlaps(other, body))
                    found = append(found, foundCount++, other);
            }
            return start;
        }

        int count = hash.query(left, top, right, bottom);
        for (int i = 0; i < count; ++i) {
            ArcadeBody other = hash.result(i);
            if (other != body && !overlaps(other, body))
                found = append(found, foundCount++, other);
        }
        hash.releaseResults();
        return start;
    }

    // The bodies of the world overlapping the box (pixels, right and bottom excluded) whose categories have a bit of
    // the mask, but the excluded one, in the order of the world: out cleared then filled. Through every body when the
    // box covers more cells of the hash than there are bodies (same result).
    int query(int left, int top, int right, int bottom, int mask, ArcadeBody exclude, List<ArcadeBody> out) {
        out.clear();
        long columns = ((right - 1) >> ArcadeSpatialHash.CELL_SHIFT) - (left >> ArcadeSpatialHash.CELL_SHIFT) + 1L;
        long rows = ((bottom - 1) >> ArcadeSpatialHash.CELL_SHIFT) - (top >> ArcadeSpatialHash.CELL_SHIFT) + 1L;
        if (exhaustive || columns * rows > bodies.size()) {
            for (int i = 0; i < bodies.size(); ++i) {
                ArcadeBody other = bodies.get(i);
                if (other != exclude && (other.categories & mask) != 0 && overlaps(other, left, top, right, bottom))
                    out.add(other);
            }
            return out.size();
        }

        int count = hash.query(left, top, right, bottom);
        try {
            for (int i = 0; i < count; ++i) {
                ArcadeBody other = hash.result(i);
                if (other != exclude && (other.categories & mask) != 0)
                    out.add(other);
            }
        } finally {
            hash.releaseResults();
        }
        return out.size();
    }

    // Whether a body of the world but the excluded one, whose categories have a bit of the mask, overlaps the box
    // (pixels, right and bottom excluded): query without list nor order, stopped at the first. Through every body when
    // the box covers more cells of the hash than there are bodies, as query
    boolean anyBodyIn(int left, int top, int right, int bottom, int mask, ArcadeBody exclude) {
        if (mask == 0)
            return false;
        long columns = ((right - 1) >> ArcadeSpatialHash.CELL_SHIFT) - (left >> ArcadeSpatialHash.CELL_SHIFT) + 1L;
        long rows = ((bottom - 1) >> ArcadeSpatialHash.CELL_SHIFT) - (top >> ArcadeSpatialHash.CELL_SHIFT) + 1L;
        if (exhaustive || columns * rows > bodies.size()) {
            for (int i = 0; i < bodies.size(); ++i) {
                ArcadeBody other = bodies.get(i);
                if (other != exclude && (other.categories & mask) != 0 && overlaps(other, left, top, right, bottom))
                    return true;
            }
            return false;
        }
        return hash.any(left, top, right, bottom, mask, exclude);
    }

    private static boolean overlaps(ArcadeBody body, int left, int top, int right, int bottom) {
        return body.x < right && body.x + body.width > left && body.y < bottom && body.y + body.height > top;
    }

    private static boolean overlaps(ArcadeBody a, ArcadeBody b) {
        return overlaps(a, b.x, b.y, b.x + b.width, b.y + b.height);
    }

    private void truncate(int count) {
        Arrays.fill(found, count, foundCount, null);
        foundCount = count;
    }

    private static ArcadeBody[] append(ArcadeBody[] array, int index, ArcadeBody body) {
        ArcadeBody[] target = index < array.length ? array : Arrays.copyOf(array, array.length * 2);
        target[index] = body;
        return target;
    }

    // ---- Contacts ----

    private void updateContacts(ArcadeBody body) {
        boolean wasOnGround = body.isOnGround();
        body.ground = null;
        if (body.role() != EArcadeRole.ACTOR) {
            body.contacts = 0;
            body.embedded = false;
            return;
        }

        int contacts = 0;
        if (touches(body, X, -1))
            contacts |= 1 << EArcadeSide.LEFT.ordinal();
        if (touches(body, X, 1))
            contacts |= 1 << EArcadeSide.RIGHT.ordinal();
        if (touches(body, Y, -1))
            contacts |= 1 << EArcadeSide.TOP.ordinal();
        if (touches(body, Y, 1))
            contacts |= 1 << EArcadeSide.BOTTOM.ordinal();
        if (body.stepHeight > 0 && (contacts & 1 << EArcadeSide.BOTTOM.ordinal()) != 0)
            contacts = withoutSteps(body, contacts);

        body.contacts = contacts;
        updateStepsSinceGround(body);
        if (body.isOnGround() != wasOnGround)
            events.ground(body, !wasOnGround);

        endDrops(body);

        // Caught in the grid, whatever changed it (a tile, a cutout zone, the game placing it): read at each step, the
        // grids declare no change; the event once, from free to caught, after the other events of the body
        boolean wasEmbedded = body.embedded;
        body.embedded = world.overlapsSolidCell(body);
        if (body.embedded && !wasEmbedded)
            events.embed(body);
    }

    // The count of the steps in the air: from the ground, the step that ends in the air tells how the actor left it
    // (rising when its velocity went up at the start of the step, before gravity)
    private static void updateStepsSinceGround(ArcadeBody body) {
        if (body.isOnGround()) {
            body.stepsSinceGround = 0;
            body.leftGroundRising = false;
        } else if (body.stepsSinceGround != ArcadeBody.NEVER_ON_GROUND) {
            if (body.stepsSinceGround == 0)
                body.leftGroundRising = body.startVelocityY < 0;
            ++body.stepsSinceGround;
        }
    }

    // Whether something blocks the side of the actor one pixel away (a pushable body too); the first body under it
    // becomes its ground
    private boolean touches(ArcadeBody body, int axis, int sign) {
        boolean touching = false;
        int start = searchEntering(body, axis, sign);
        for (int i = start; i < foundCount; ++i) {
            ArcadeBody other = found[i];
            if (blocksActor(other, body, axis, sign)) {
                touching = true;
                if (axis == Y && sign > 0)
                    body.ground = other;
                break;
            }
        }
        truncate(start);
        return touching || gridBlocks(body, axis, sign);
    }

    // ---- Drop through ----

    boolean startDropThrough(ArcadeBody body) {
        grid = world.grid();
        boolean dropping = false;
        if (oneWayCellUnder(body)) {
            body.dropGrid = true;
            body.dropLine = body.y + body.height;
            dropping = true;
        }

        int start = searchEntering(body, Y, 1);
        for (int i = start; i < foundCount; ++i) {
            ArcadeBody other = found[i];
            if (other.oneWay && !body.ignores(other)) {
                body.dropBodies = append(body.dropBodies, body.dropBodyCount++, other);
                dropping = true;
            }
        }
        truncate(start);
        return dropping;
    }

    // The drop through the cells ends once the body left their line or stands above none of them; through a body,
    // once the body neither overlaps nor touches it
    private void endDrops(ArcadeBody body) {
        if (body.dropGrid && (body.y + body.height != body.dropLine || !oneWayCellUnder(body)))
            body.dropGrid = false;

        int kept = 0;
        for (int i = 0; i < body.dropBodyCount; ++i) {
            ArcadeBody other = body.dropBodies[i];
            boolean near = other.inWorld && (overlaps(body, other) || (other.y == body.y + body.height
                    && other.x < body.x + body.width && other.x + other.width > body.x));
            body.dropBodies[i] = null;
            if (near)
                body.dropBodies[kept++] = other;
        }
        body.dropBodyCount = kept;
    }

    // Whether a one-way cell (or a one-way box) starts just under the bottom of the body, a pixel of it at least not
    // held by a solid box of the same cell
    private boolean oneWayCellUnder(ArcadeBody body) {
        IArcadeGrid cells = grid;
        if (cells == null)
            return false;

        int size = cells.cellSize();
        int entered = body.y + body.height - cells.originY();
        boolean boxes = cells.hasBoxes();
        if (!boxes && Math.floorMod(entered, size) != 0)
            return false;

        int row = Math.floorDiv(entered, size);
        int local = Math.floorMod(entered, size);
        int firstColumn = Math.floorDiv(body.x - cells.originX(), size);
        int last = body.x + body.width - 1;
        int lastColumn = Math.floorDiv(last - cells.originX(), size);
        for (int column = firstColumn; column <= lastColumn; ++column) {
            EArcadeCell kind = cells.cell(column, row);
            if (kind == EArcadeCell.ONE_WAY
                    ? entersCell(cells, column, row, kind, false, true, Y, 1, local, body.x, last)
                    : kind == EArcadeCell.SOLID && boxes && oneWayBoxCarries(cells, column, row, local, body.x, last))
                return true;
        }
        return false;
    }

    // Whether a one-way box of a solid cell carries the body (from first to last, physics pixels) by a pixel that no
    // solid box of the cell carries too: a plank goes on under what is left of a cut floor
    private boolean oneWayBoxCarries(IArcadeGrid cells, int column, int row, int local, int first, int last) {
        int count = cells.boxCount(column, row);
        int across = cells.originX() + column * cells.cellSize();
        for (int i = 0; i < count; ++i) {
            cells.box(column, row, i, box);
            if (box[1] != local || cells.boxKind(column, row, i) != EArcadeCell.ONE_WAY)
                continue;

            int pixel = Math.max(first - across, box[0]);
            int end = Math.min(last - across, box[0] + box[2] - 1);
            while (pixel <= end) {
                int next = afterSolidBox(cells, column, row, count, local, pixel);
                if (next == pixel)
                    return true;
                pixel = next;
            }
        }
        return false;
    }

    // The first pixel after the solid box of the cell whose top is at this line and that holds this pixel (both in the
    // cell); the pixel itself without one
    private int afterSolidBox(IArcadeGrid cells, int column, int row, int count, int local, int pixel) {
        for (int i = 0; i < count; ++i) {
            cells.box(column, row, i, box);
            if (box[1] == local && box[0] <= pixel && pixel < box[0] + box[2]
                    && cells.boxKind(column, row, i) == EArcadeCell.SOLID)
                return box[0] + box[2];
        }
        return pixel;
    }

    // ---- Grid ----

    // Whether a cell of the grid blocks a move of the body by one pixel. A cell (or a box of a cell) blocks only the
    // pixel that enters it. A one-way cell blocks only a body that goes down onto its top, unless the body drops
    // through that line.
    private boolean gridBlocks(ArcadeBody body, int axis, int sign) {
        IArcadeGrid cells = grid;
        if (cells == null)
            return false;

        int size = cells.cellSize();
        boolean boxes = cells.hasBoxes();
        if (axis == X) {
            int entered = (sign > 0 ? body.x + body.width : body.x - 1) - cells.originX();
            if (!boxes && Math.floorMod(sign > 0 ? entered : entered + 1, size) != 0)
                return false;

            int column = Math.floorDiv(entered, size);
            int local = Math.floorMod(entered, size);
            int firstRow = Math.floorDiv(body.y - cells.originY(), size);
            int lastRow = Math.floorDiv(body.y + body.height - 1 - cells.originY(), size);
            for (int row = firstRow; row <= lastRow; ++row) {
                if (cells.cell(column, row) == EArcadeCell.SOLID
                        && entersCell(cells, column, row, EArcadeCell.SOLID, true, false, X, sign, local, body.y,
                        body.y + body.height - 1))
                    return blockedBy(column, row);
            }
            return false;
        }

        int entered = (sign > 0 ? body.y + body.height : body.y - 1) - cells.originY();
        if (!boxes && Math.floorMod(sign > 0 ? entered : entered + 1, size) != 0)
            return false;

        int row = Math.floorDiv(entered, size);
        int local = Math.floorMod(entered, size);
        int firstColumn = Math.floorDiv(body.x - cells.originX(), size);
        int lastColumn = Math.floorDiv(body.x + body.width - 1 - cells.originX(), size);
        boolean oneWayBlocks = sign > 0 && !body.passesOneWayCells
                && !(body.dropGrid && body.y + body.height == body.dropLine);
        for (int column = firstColumn; column <= lastColumn; ++column) {
            EArcadeCell kind = cells.cell(column, row);
            if ((kind == EArcadeCell.SOLID || (oneWayBlocks && kind == EArcadeCell.ONE_WAY))
                    && entersCell(cells, column, row, kind, true, oneWayBlocks, Y, sign, local, body.x,
                    body.x + body.width - 1))
                return blockedBy(column, row);
        }
        return false;
    }

    /*
     * Whether the pixel line entered (local: its place in the cell along the axis) enters the cell or one of its boxes,
     * on its side for this direction, where it meets the body across the axis (from first to last, physics pixels).
     * The whole cell: entered by its first pixel only. Only what is of a kind asked counts (solids, oneWays), kind
     * being the one of the cell, not empty: a solid cell may have one-way boxes, a one-way cell no solid one.
     */
    private boolean entersCell(IArcadeGrid cells, int column, int row, EArcadeCell kind, boolean solids,
                               boolean oneWays, int axis, int sign, int local, int first, int last) {
        int size = cells.cellSize();
        int count = cells.hasBoxes() ? cells.boxCount(column, row) : 0;
        if (count <= 0)
            return (kind == EArcadeCell.SOLID ? solids : oneWays) && local == (sign > 0 ? 0 : size - 1);

        // Across the axis: the cell starts at this pixel
        int across = axis == X ? cells.originY() + row * size : cells.originX() + column * size;
        for (int i = 0; i < count; ++i) {
            cells.box(column, row, i, box);
            int start = axis == X ? box[0] : box[1];
            int length = axis == X ? box[2] : box[3];
            int side = sign > 0 ? start : start + length - 1;
            if (local != side)
                continue;

            int acrossStart = across + (axis == X ? box[1] : box[0]);
            int acrossEnd = acrossStart + (axis == X ? box[3] : box[2]) - 1;
            if (acrossStart > last || acrossEnd < first)
                continue;
            if (solids && oneWays)
                return true;
            EArcadeCell boxKind = kind == EArcadeCell.SOLID ? cells.boxKind(column, row, i) : kind;
            if (boxKind == EArcadeCell.SOLID ? solids : oneWays)
                return true;
        }
        return false;
    }

    private boolean blockedBy(int column, int row) {
        blockingColumn = column;
        blockingRow = row;
        return true;
    }
}
