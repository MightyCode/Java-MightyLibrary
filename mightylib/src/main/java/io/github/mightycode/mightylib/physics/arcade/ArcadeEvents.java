package io.github.mightycode.mightylib.physics.arcade;

import java.util.Arrays;

// Events of one step, kept in reused arrays (they grow to the most events of a step, then allocate nothing) and given
// to the listener at the end of the step, in the order they happened
final class ArcadeEvents {
    private static final int HIT = 0;
    private static final int LAND = 1;
    private static final int LEAVE_GROUND = 2;
    private static final int CRUSH = 3;
    private static final int EMBED = 4;

    private static final EArcadeSide[] SIDES = EArcadeSide.values();

    private int count;
    private int[] types = new int[16];
    private ArcadeBody[] bodies = new ArcadeBody[16];
    private ArcadeBody[] others = new ArcadeBody[16];
    private int[] sides = new int[16];
    private float[] speeds = new float[16];
    private int[] columns = new int[16];
    private int[] rows = new int[16];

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

    void dispatch(IArcadeListener listener) {
        if (listener == null)
            return;

        for (int i = 0; i < count; ++i) {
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
    }

    // Forgets the events and the bodies they held
    void clear() {
        Arrays.fill(bodies, 0, count, null);
        Arrays.fill(others, 0, count, null);
        count = 0;
    }
}
