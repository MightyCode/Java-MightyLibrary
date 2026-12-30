package io.github.mightycode.mightylib.physics.route;

import java.util.Arrays;

/**
 * Moves a position along a {@link Route} when the game advances it: a speed (or the duration of a whole way), a pause
 * at each point, a mode at the end, and an acceleration at the stops only (pause, end of the route, stop asked), with a
 * trapezoid profile. Not thread-safe; no allocation per advance once running (the list of the points reached grows
 * only when more points are reached in one advance than ever before).
 *
 * <p>Each advance goes on by the distance of its time and carries the rest over to the next segment: no drift at the
 * corners, and a time longer than the whole route stays right. The state the game may save is four values:
 * {@link #isRunning()}, {@link #direction()}, {@link #progress()} and {@link #waitLeft()}.
 */
public final class RouteFollower {
    private static final double EPSILON = 1e-9;

    private final Route route;
    private final float[] sample = new float[4];
    private final float[] heading = new float[4];

    private float speed = 1;
    private float duration = Float.NaN;
    private float pause;
    private float acceleration;
    private ERouteMode mode;
    private int startPoint;

    private boolean running;
    private boolean stopAsked;
    private int direction = 1;
    private double progress;
    private double velocity;
    private double pauseLeft;
    // The station ahead: a point of the route, or the first point again at the end of a loop
    private int nextStation;
    private int lastPoint;
    private float directionX;
    private float directionY;

    private int[] reached = new int[8];
    private int reachedCount;

    /** A follower stopped on the first point of the route, at 1 unit per second, without pause or acceleration. */
    public RouteFollower(Route route) {
        if (route == null)
            throw new IllegalArgumentException("A route follower needs a route");
        this.route = route;
        place(0);
    }

    /** The route followed. */
    public Route route() {
        return route;
    }

    /**
     * Speed of the follower, in units per second, used where a point gives none; replaces a duration given before.
     *
     * @throws IllegalArgumentException for a negative or not finite speed
     */
    public RouteFollower setSpeed(float unitsPerSecond) {
        if (!(unitsPerSecond >= 0) || Float.isInfinite(unitsPerSecond))
            throw new IllegalArgumentException("The speed of a route follower is from 0: " + unitsPerSecond);
        speed = unitsPerSecond;
        duration = Float.NaN;
        return this;
    }

    /**
     * Duration of a whole way along the route, in seconds, pauses and ramps not counted: the speed is the length
     * followed in the mode over it. Replaces a speed given before.
     *
     * @throws IllegalArgumentException for a duration not above 0
     */
    public RouteFollower setDuration(float seconds) {
        if (!(seconds > 0) || Float.isInfinite(seconds))
            throw new IllegalArgumentException("The duration of a route is above 0 seconds: " + seconds);
        duration = seconds;
        return this;
    }

    /** Speed used where a point gives none, in units per second (drawn from the duration when one is given). */
    public float speed() {
        if (Float.isNaN(duration))
            return speed;
        return (float) (trackLength() / duration);
    }

    /** Duration given by {@link #setDuration}, in seconds, or {@code NaN} when the speed was given. */
    public float duration() {
        return duration;
    }

    /**
     * Pause at each point, in seconds, used where a point gives none (0 by default).
     *
     * @throws IllegalArgumentException for a negative pause
     */
    public RouteFollower setWait(float seconds) {
        if (!(seconds >= 0) || Float.isInfinite(seconds))
            throw new IllegalArgumentException("The pause of a route follower is from 0 seconds: " + seconds);
        pause = seconds;
        return this;
    }

    /** Pause at each point, in seconds, used where a point gives none. */
    public float waitTime() {
        return pause;
    }

    /**
     * Acceleration and braking at the stops, in units per second squared; 0 (default) = full speed at once.
     *
     * @throws IllegalArgumentException for a negative acceleration
     */
    public RouteFollower setAcceleration(float unitsPerSecondSquared) {
        if (!(unitsPerSecondSquared >= 0) || Float.isInfinite(unitsPerSecondSquared))
            throw new IllegalArgumentException("The acceleration of a route follower is from 0: "
                    + unitsPerSecondSquared);
        acceleration = unitsPerSecondSquared;
        return this;
    }

    /** Acceleration and braking at the stops, in units per second squared. */
    public float acceleration() {
        return acceleration;
    }

    /**
     * What the follower does at the end; {@code null} = the default of the route ({@link ERouteMode#LOOP} for a closed
     * route, {@link ERouteMode#PING_PONG} for an open one). The progress, the speed, a pause going on and a stop asked
     * are kept, the progress within the new length.
     */
    public RouteFollower setMode(ERouteMode value) {
        mode = value;
        double keptVelocity = velocity;
        double keptPause = pauseLeft;
        boolean keptStop = stopAsked;
        setProgress((float) progress);
        velocity = keptVelocity;
        pauseLeft = keptPause;
        stopAsked = keptStop;
        return this;
    }

    /** What the follower does at the end of the route. */
    public ERouteMode mode() {
        if (mode != null)
            return mode;
        return route.isClosed() ? ERouteMode.LOOP : ERouteMode.PING_PONG;
    }

    /**
     * Places the follower on the point (from 0), stopped, going forward (backward from the last point of an open
     * route): the start of the route.
     *
     * @throws IndexOutOfBoundsException for an index outside the points
     */
    public RouteFollower setStartPoint(int index) {
        if (index < 0 || index >= route.pointCount())
            throw new IndexOutOfBoundsException("Point " + index + " of a route of " + route.pointCount() + " points");
        startPoint = index;
        place(index);
        return this;
    }

    /** The start point given by {@link #setStartPoint}, 0 by default. */
    public int startPoint() {
        return startPoint;
    }

    /**
     * Starts or goes on moving; cancels a stop asked and not yet done. At the end of a {@link ERouteMode#ONCE} route
     * it goes back the other way.
     */
    public void start() {
        stopAsked = false;
        if (running)
            return;
        running = true;
        velocity = 0;
        pauseLeft = 0;
        turnAtEnd();
    }

    /** Stops: at once without acceleration or in a pause, else after braking ({@link #isRunning()} true meanwhile). */
    public void stop() {
        if (!running)
            return;
        if (acceleration <= 0 || velocity <= 0 || pauseLeft > 0)
            halt();
        else
            stopAsked = true;
    }

    /** Whether the follower moves or pauses at a point (true while it brakes on a stop asked). */
    public boolean isRunning() {
        return running;
    }

    /** Whether a stop was asked and the follower still brakes. */
    public boolean isStopping() {
        return stopAsked;
    }

    /** Whether the follower pauses at a point. */
    public boolean isWaiting() {
        return pauseLeft > 0;
    }

    /** The time left of the pause going on at a point, in seconds; 0 without pause. */
    public float waitLeft() {
        return (float) pauseLeft;
    }

    /**
     * Moves the follower by the time, in seconds: pauses, ramps, points reached ({@link #reached(int)}) and the end of
     * the route included. A time not above 0 only empties the points reached.
     */
    public void advance(float seconds) {
        reachedCount = 0;
        double length = trackLength();
        if (!(seconds > 0) || !running || length <= 0)
            return;
        double time = seconds;
        // Every turn spends time, reaches a station or changes of phase: the guard only stops a numeric stall
        int guard = 16 + 8 * stationCount() * (int) Math.min(1000, 1 + seconds * Math.max(1, speed()) / length);
        for (int turn = 0; turn < guard; ++turn) {
            if (time <= EPSILON || !running)
                break;
            if (pauseLeft > 0) {
                double spent = Math.min(time, pauseLeft);
                pauseLeft -= spent;
                time -= spent;
                if (pauseLeft <= EPSILON)
                    pauseLeft = 0;
                continue;
            }
            time -= move(time);
        }
        sample();
    }

    /** Number of points reached by the last {@link #advance}, in order. */
    public int reachedCount() {
        return reachedCount;
    }

    /** The {@code i}-th point (from 0) reached by the last {@link #advance}. */
    public int reached(int i) {
        if (i < 0 || i >= reachedCount)
            throw new IndexOutOfBoundsException("Point reached " + i + " of " + reachedCount);
        return reached[i];
    }

    /** The last point reached or passed (the start point before any). */
    public int lastPoint() {
        return lastPoint;
    }

    /** X of the position, in units. */
    public float x() {
        return sample[0];
    }

    /** Y of the position, in units. */
    public float y() {
        return sample[1];
    }

    /** X of the unit vector of the move (the last one known when stopped). */
    public float directionX() {
        return directionX;
    }

    /** Y of the unit vector of the move (the last one known when stopped). */
    public float directionY() {
        return directionY;
    }

    /** Way along the route: +1 forward (point 0 to the last), -1 backward. */
    public int direction() {
        return direction;
    }

    /** Sets the way along the route (+1 for any value from 0, else -1), keeping the progress. */
    public void setDirection(int value) {
        direction = value >= 0 ? 1 : -1;
        locate();
        sample();
    }

    /** Current speed along the route, in units per second (0 when stopped or in a pause). */
    public float currentSpeed() {
        return running && pauseLeft <= 0 ? (float) velocity : 0;
    }

    /** Distance from the first point along the route, in units. */
    public float progress() {
        return (float) progress;
    }

    /**
     * Places the follower at the distance from the first point (kept within the route, around it in a loop), at rest:
     * no pause, no speed, no stop asked; whether it runs is kept.
     */
    public void setProgress(float distance) {
        double length = trackLength();
        double value = Float.isFinite(distance) ? distance : 0;
        if (wraps() && length > 0) {
            value %= length;
            if (value < 0)
                value += length;
        } else {
            value = Math.max(0, Math.min(length, value));
        }
        progress = onStation(value);
        velocity = 0;
        pauseLeft = 0;
        stopAsked = false;
        locate();
        lastPoint = pointOf(nextStation - direction);
        sample();
    }

    /**
     * Restores a state saved from {@link #isRunning()}, {@link #direction()} and {@link #progress()}, without a pause
     * going on.
     */
    public void restore(boolean isRunning, int way, float distance) {
        restore(isRunning, way, distance, 0);
    }

    /**
     * Restores a state saved from {@link #isRunning()}, {@link #direction()}, {@link #progress()} and
     * {@link #waitLeft()}: a pause going on ends after the time it had left. A time not above 0 or not finite, or a
     * follower that does not run: no pause.
     */
    public void restore(boolean isRunning, int way, float distance, float secondsLeft) {
        direction = way >= 0 ? 1 : -1;
        setProgress(distance);
        running = isRunning;
        if (!running)
            return;
        turnAtEnd();
        if (secondsLeft > 0 && Float.isFinite(secondsLeft))
            pauseLeft = secondsLeft;
    }

    private void place(int point) {
        running = false;
        stopAsked = false;
        velocity = 0;
        pauseLeft = 0;
        progress = route.pointDistanceExact(point);
        lastPoint = point;
        direction = !wraps() && point == route.pointCount() - 1 && point > 0 ? -1 : 1;
        locate();
        sample();
        // The first direction known: the segment ahead, the one behind in the other way
        heading(-direction, direction);
    }

    private void halt() {
        running = false;
        stopAsked = false;
        velocity = 0;
        pauseLeft = 0;
    }

    // Moves for at most the time, returns the time spent
    private double move(double time) {
        if (!turnAtEnd())
            return time;
        int station = nextStation;
        double stationDistance = Math.abs(stationDistance(station) - progress);
        double stopDistance = distanceToStop();
        double target = speedFrom(pointOf(station - direction));
        double a = acceleration;

        if (a <= 0) {
            if (stopAsked) {
                halt();
                return 0;
            }
            velocity = target;
            if (target <= 0)
                return time;
            double toStation = stationDistance / target;
            if (toStation <= time) {
                progress = stationDistance(station);
                heading(direction, direction);
                arrive(station);
                return toStation;
            }
            progress += direction * target * time;
            heading(direction, direction);
            return time;
        }

        double brakingDistance = velocity * velocity / (2 * a);
        boolean stopAhead = stopDistance < Double.POSITIVE_INFINITY;
        double tau;
        boolean reachesStation;
        if (stopAhead && brakingDistance >= stopDistance - EPSILON) {
            // Brakes to land on the stop
            if (stopDistance <= EPSILON || velocity <= 0) {
                arrive(station);
                return 0;
            }
            double decel = velocity * velocity / (2 * stopDistance);
            double toStation = timeToCover(velocity, -decel, stationDistance);
            reachesStation = toStation <= time;
            tau = reachesStation ? toStation : time;
            progress += direction * (velocity * tau - 0.5 * decel * tau * tau);
            velocity = Math.max(0, velocity - decel * tau);
        } else if (stopAsked) {
            // Brakes on a stop asked, before the next stop
            double toRest = velocity / a;
            double toStation = timeToCover(velocity, -a, stationDistance);
            reachesStation = toStation <= time && toStation <= toRest;
            boolean rests = !reachesStation && toRest <= time;
            tau = reachesStation ? toStation : rests ? toRest : time;
            progress += direction * (velocity * tau - 0.5 * a * tau * tau);
            velocity = Math.max(0, velocity - a * tau);
            if (rests) {
                heading(direction, direction);
                halt();
                return tau;
            }
        } else if (velocity < target - EPSILON) {
            // Ramps up, until the speed, the point where it must brake, or the station
            double toTarget = (target - velocity) / a;
            double toBrake = stopAhead
                    ? timeToCover(velocity, a, Math.max(0, (stopDistance - brakingDistance) / 2))
                    : Double.POSITIVE_INFINITY;
            double toStation = timeToCover(velocity, a, stationDistance);
            double phase = Math.min(toTarget, toBrake);
            reachesStation = toStation <= time && toStation <= phase;
            boolean atTarget = !reachesStation && toTarget <= time && toTarget <= toBrake;
            tau = reachesStation ? toStation : Math.min(time, phase);
            progress += direction * (velocity * tau + 0.5 * a * tau * tau);
            velocity = atTarget ? target : velocity + a * tau;
        } else {
            velocity = target;
            if (target <= 0)
                return time;
            double toBrake = stopAhead
                    ? Math.max(0, (stopDistance - brakingDistance(target)) / target)
                    : Double.POSITIVE_INFINITY;
            double toStation = stationDistance / target;
            reachesStation = toStation <= time && toStation <= toBrake;
            tau = reachesStation ? toStation : Math.min(time, toBrake);
            progress += direction * target * tau;
        }
        if (tau > 0)
            heading(direction, direction);
        if (reachesStation)
            arrive(station);
        return tau;
    }

    private double brakingDistance(double value) {
        return value * value / (2 * acceleration);
    }

    // Time to cover the distance from the speed under the acceleration (infinite if it stops before)
    private static double timeToCover(double v, double a, double distance) {
        if (distance <= 0)
            return 0;
        if (Math.abs(a) < EPSILON)
            return v > 0 ? distance / v : Double.POSITIVE_INFINITY;
        double discriminant = v * v + 2 * a * distance;
        if (discriminant < 0) {
            // Braking on exactly this distance: the rounding may leave the root just below 0
            if (discriminant > -EPSILON * Math.max(1, v * v))
                return -v / a;
            return Double.POSITIVE_INFINITY;
        }
        return (-v + Math.sqrt(discriminant)) / a;
    }

    private void arrive(int station) {
        progress = stationDistance(station);
        int point = pointOf(station);
        if (reachedCount == reached.length)
            reached = Arrays.copyOf(reached, reached.length * 2);
        reached[reachedCount++] = point;
        lastPoint = point;

        int last = stationCount() - 1;
        boolean end = !wraps() && (station == 0 || station == last);
        float wait = waitAt(point);
        if (wraps() && direction > 0 && station == last)
            progress = 0;
        else if (wraps() && direction < 0 && station == 0)
            progress = trackLength();

        if (end) {
            velocity = 0;
            direction = -direction;
            locate();
            if (mode() == ERouteMode.ONCE || stopAsked) {
                halt();
                return;
            }
            pauseLeft = wait;
            return;
        }
        locate();
        if (wait > 0) {
            velocity = 0;
            if (stopAsked) {
                halt();
                return;
            }
            pauseLeft = wait;
            return;
        }
        // A point crossed: the speed of the next segment at once, unless the follower still ramps or brakes below it
        double target = speedFrom(point);
        if (velocity > target || (!stopAsked && velocity >= speedFrom(pointOf(station - direction)) - EPSILON))
            velocity = target;
    }

    // At the end of an open route, looking out of it: turns back (true if it can move)
    private boolean turnAtEnd() {
        if (wraps())
            return true;
        int count = stationCount();
        if (nextStation < 0 || nextStation >= count) {
            direction = -direction;
            locate();
        }
        return nextStation >= 0 && nextStation < count;
    }

    // Distance to the next station where the follower must be at rest, along its way (infinite in a loop without stop)
    private double distanceToStop() {
        int count = stationCount();
        int station = nextStation;
        double total = Math.abs(stationDistance(station) - progress);
        int last = count - 1;
        for (int i = 0; i <= count; ++i) {
            if (isStop(station))
                return total;
            int next;
            double step;
            if (wraps() && direction > 0 && station == last) {
                next = Math.min(1, last);
                step = stationDistance(next);
            } else if (wraps() && direction < 0 && station == 0) {
                next = Math.max(0, last - 1);
                step = trackLength() - stationDistance(next);
            } else {
                next = station + direction;
                if (next < 0 || next > last)
                    return total;
                step = Math.abs(stationDistance(next) - stationDistance(station));
            }
            total += step;
            station = next;
        }
        return Double.POSITIVE_INFINITY;
    }

    private boolean isStop(int station) {
        if (!wraps() && (station == 0 || station == stationCount() - 1))
            return true;
        return waitAt(pointOf(station)) > 0;
    }

    // The station ahead of the progress in the direction (out of the stations at the end of an open route)
    private void locate() {
        int count = stationCount();
        if (count <= 1) {
            nextStation = direction > 0 ? count : -1;
            return;
        }
        if (direction > 0) {
            int station = 0;
            while (station < count && stationDistance(station) <= progress + EPSILON)
                ++station;
            if (station >= count && wraps()) {
                progress = 0;
                station = 1;
            }
            nextStation = station;
        } else {
            int station = count - 1;
            while (station >= 0 && stationDistance(station) >= progress - EPSILON)
                --station;
            if (station < 0 && wraps()) {
                progress = trackLength();
                station = count - 2;
            }
            nextStation = station;
        }
    }

    private void sample() {
        route.sample(progress, direction, closing(), sample);
    }

    // The direction of the segment behind the progress in the way, times the sign, if it has a length
    private void heading(int way, int sign) {
        heading[2] = 0;
        heading[3] = 0;
        route.sample(progress, way, closing(), heading);
        if (heading[2] != 0 || heading[3] != 0) {
            directionX = heading[2] * sign;
            directionY = heading[3] * sign;
        }
    }

    private boolean closing() {
        return wraps() && !route.isClosed();
    }

    private boolean wraps() {
        return mode() == ERouteMode.LOOP && route.pointCount() > 1;
    }

    // The points, and the first point again at the end of a closed route or of a loop
    private int stationCount() {
        int count = route.pointCount();
        return count > 1 && (route.isClosed() || wraps()) ? count + 1 : count;
    }

    // A progress saved on a point is the float of its distance: put exactly on it, or a follower that left this point
    // would reach it again
    private double onStation(double distance) {
        for (int station = stationCount() - 1; station >= 0; --station) {
            double exact = stationDistance(station);
            if ((float) exact == (float) distance)
                return exact;
        }
        return distance;
    }

    private double stationDistance(int station) {
        if (station >= route.pointCount())
            return trackLength();
        return route.pointDistanceExact(Math.max(0, station));
    }

    private int pointOf(int station) {
        int count = route.pointCount();
        if (station >= count)
            return 0;
        return Math.max(0, station);
    }

    private double trackLength() {
        return route.trackLength(closing());
    }

    private float waitAt(int point) {
        float value = route.pointWait(point);
        return Float.isNaN(value) ? pause : value;
    }

    private double speedFrom(int point) {
        float value = route.pointSpeed(point);
        return Float.isNaN(value) ? speed() : value;
    }
}
