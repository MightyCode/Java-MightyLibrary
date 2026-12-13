package io.github.mightycode.mightylib.resources.animation;

/**
 * The order in which a clip plays its frames. A ping-pong never plays the frame of an end twice in a row: one turn is
 * the way there and back.
 */
public enum EAnimationDirection {
    /** From the first frame to the last one. */
    FORWARD("forward"),
    /** From the last frame to the first one. */
    REVERSE("reverse"),
    /** From the first frame to the last one, then back to the second one. */
    PING_PONG("pingpong"),
    /** From the last frame to the first one, then back to the one before the last. */
    PING_PONG_REVERSE("pingpong_reverse");

    private final String jsonName;

    EAnimationDirection(String jsonName) {
        this.jsonName = jsonName;
    }

    /** Its name in the files of the animations ("forward", "reverse", "pingpong", "pingpong_reverse"). */
    public String jsonName() {
        return jsonName;
    }

    /**
     * The direction of this name of the files, without case; "ping-pong" and "ping_pong" are accepted for "pingpong"
     * (and the same for the reverse one). Null if none.
     */
    public static EAnimationDirection FromJson(String name) {
        String key = name.toLowerCase(java.util.Locale.ROOT).replace("-", "").replace("_", "");
        for (EAnimationDirection direction : values()) {
            if (direction.jsonName.replace("_", "").equals(key))
                return direction;
        }

        return null;
    }
}
