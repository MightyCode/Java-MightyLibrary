package io.github.mightycode.mightylib.physics.arcade;

import java.util.Arrays;

// Events of one step, kept in reused arrays (they grow to the most events of a step, then allocate nothing) and given
// to the listener at the end of the step, in the order they happened. Also those of one body kept until its owner reads
// them (ArcadeBody.eventsWanted: the component of an entity, told during the update of its entity)
final class ArcadeEvents {
    // Kept for one body at most, the next ones dropped: its owner does not read them (a world of entities not updated)
    static final int MAX_KEPT = 64;
    private static final int STEP_CAPACITY = 16;
    private static final int BODY_CAPACITY = 4;

    private static final int HIT = 0;
    private static final int LAND = 1;
    private static final int LEAVE_GROUND = 2;
    private static final int CRUSH = 3;
    private static final int EMBED = 4;

    private static final EArcadeSide[] SIDES = EArcadeSide.values();

    private int count;
    private int[] types;
    private ArcadeBody[] bodies;
    private ArcadeBody[] others;
    private int[] sides;
    private float[] speeds;
    private int[] columns;
    private int[] rows;

    ArcadeEvents() {
        this(STEP_CAPACITY);
    }

    private ArcadeEvents(int capacity) {
        types = new int[capacity];
        bodies = new ArcadeBody[capacity];
        others = new ArcadeBody[capacity];
        sides = new int[capacity];
        speeds = new float[capacity];
        columns = new int[capacity];
        rows = new int[capacity];
    }

    void hit(ArcadeBody body, EArcadeSide side, float speed, ArcadeBody other, int column, int row) {
        int index = add(HIT, body);
        others[index] = other;
        sides[index] = side.ordinal();
        speeds[index] = speed;
        columns[index] = column;
        rows[index] = row;
    }

    void ground(ArcadeBody body, boolean landed) {
        add(landed ? LAND : LEAVE_GROUND, body);
    }

    void crush(ArcadeBody body, ArcadeBody solid) {
        int index = add(CRUSH, body);
        others[index] = solid;
    }

    void embed(ArcadeBody body) {
        add(EMBED, body);
    }

    private int add(int type, ArcadeBody body) {
        if (count == types.length) {
            int capacity = count * 2;
            types = Arrays.copyOf(types, capacity);
            bodies = Arrays.copyOf(bodies, capacity);
            others = Arrays.copyOf(others, capacity);
            sides = Arrays.copyOf(sides, capacity);
            speeds = Arrays.copyOf(speeds, capacity);
            columns = Arrays.copyOf(columns, capacity);
            rows = Arrays.copyOf(rows, capacity);
        }

        types[count] = type;
        bodies[count] = body;
        return count++;
    }

    int count() {
        return count;
    }

    // Each event to the listener of the world (null for none), then kept for its body when its owner wants it
    void dispatch(IArcadeListener listener) {
        for (int i = 0; i < count; ++i) {
            if (listener != null)
                tell(listener, i);
            keepForBody(i);
        }
    }

    // The events kept for a body, told then forgotten, also when the listener throws
    void tellKept(IArcadeListener listener) {
        try {
            for (int i = 0; i < count; ++i)
                tell(listener, i);
        } finally {
            clear();
        }
    }

    private void tell(IArcadeListener listener, int i) {
        switch (types[i]) {
            case HIT:
                listener.onHit(bodies[i], SIDES[sides[i]], speeds[i], others[i], columns[i], rows[i]);
                break;
            case LAND:
                listener.onLand(bodies[i]);
                break;
            case LEAVE_GROUND:
                listener.onLeaveGround(bodies[i]);
                break;
            case CRUSH:
                listener.onCrush(bodies[i], others[i]);
                break;
            case EMBED:
                listener.onEmbed(bodies[i]);
                break;
            default:
                // No other type
                break;
        }
    }

    private void keepForBody(int i) {
        ArcadeBody body = bodies[i];
        if (body.eventsWanted == null || !body.eventsWanted.getAsBoolean())
            return;
        if (body.keptEvents == null)
            body.keptEvents = new ArcadeEvents(BODY_CAPACITY);
        ArcadeEvents kept = body.keptEvents;
        if (kept.count == MAX_KEPT)
            return;
        int index = kept.add(types[i], body);
        kept.others[index] = others[i];
        kept.sides[index] = sides[i];
        kept.speeds[index] = speeds[i];
        kept.columns[index] = columns[i];
        kept.rows[index] = rows[i];
    }

    // Forgets the events and the bodies they held
    void clear() {
        Arrays.fill(bodies, 0, count, null);
        Arrays.fill(others, 0, count, null);
        count = 0;
    }
}
