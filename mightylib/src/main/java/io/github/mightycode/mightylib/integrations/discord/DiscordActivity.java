package io.github.mightycode.mightylib.integrations.discord;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * What the player is doing, as Discord shows it on their profile: immutable, made by a {@link Builder}
 * ({@code DiscordActivity.builder().details("Level 3").state("In a group").startNow().build()}), given to
 * the setActivity of the Discord service. Every field is optional; Discord shows only the ones set. The texts and images
 * are sent as they are: nothing of the player is added.
 */
public final class DiscordActivity {
    /** Shortest text Discord accepts in details, state and the texts of the images. */
    public static final int MIN_TEXT_LENGTH = 2;
    /** Longest text Discord accepts in details, state and the texts of the images (characters). */
    public static final int MAX_TEXT_LENGTH = 128;
    /** Longest key (or URL) of an image. */
    public static final int MAX_IMAGE_KEY_LENGTH = 256;
    /** Longest identifier of a party. */
    public static final int MAX_PARTY_ID_LENGTH = 128;
    /** At most two buttons. */
    public static final int MAX_BUTTONS = 2;
    /** Longest label of a button. */
    public static final int MAX_BUTTON_LABEL_LENGTH = 32;
    /** Longest URL of a button. */
    public static final int MAX_BUTTON_URL_LENGTH = 512;

    private final EActivityType type;
    private final String details;
    private final String state;
    private final Instant startedAt;
    private final Instant endsAt;
    private final String largeImage;
    private final String largeText;
    private final String smallImage;
    private final String smallText;
    private final String partyId;
    private final int partySize;
    private final int partyMax;
    private final List<String> buttonLabels;
    private final List<String> buttonUrls;
    private final Boolean instance;

    private DiscordActivity(Builder builder) {
        type = builder.type;
        details = builder.details;
        state = builder.state;
        startedAt = builder.startedAt;
        endsAt = builder.endsAt;
        largeImage = builder.largeImage;
        largeText = builder.largeText;
        smallImage = builder.smallImage;
        smallText = builder.smallText;
        partyId = builder.partyId;
        partySize = builder.partySize;
        partyMax = builder.partyMax;
        buttonLabels = Collections.unmodifiableList(new ArrayList<>(builder.buttonLabels));
        buttonUrls = Collections.unmodifiableList(new ArrayList<>(builder.buttonUrls));
        instance = builder.instance;
    }

    /** A builder with nothing set. */
    public static Builder builder() {
        return new Builder();
    }

    /** A builder with every field of this activity, to make a changed copy. */
    public Builder toBuilder() {
        return new Builder(this);
    }

    /** The verb shown before the name of the application; null when not set (Discord shows "Playing"). */
    public EActivityType type() { return type; }

    /** The first line under the name of the application; null when not set. */
    public String details() { return details; }

    /** The second line; null when not set. */
    public String state() { return state; }

    /** The start of the elapsed time Discord counts (wall-clock time); null when not set. */
    public Instant startedAt() { return startedAt; }

    /** The end of the time Discord counts down to (wall-clock time); null when not set. */
    public Instant endsAt() { return endsAt; }

    /** The key (or URL) of the large image; null when not set. */
    public String largeImage() { return largeImage; }

    /** The text shown over the large image; null when not set. */
    public String largeImageText() { return largeText; }

    /** The key (or URL) of the small image, drawn over a corner of the large one; null when not set. */
    public String smallImage() { return smallImage; }

    /** The text shown over the small image; null when not set. */
    public String smallImageText() { return smallText; }

    /** The identifier of the party; null when there is no party. */
    public String partyId() { return partyId; }

    /** The players in the party ("2 of 4": 2); 0 when there is no party. */
    public int partySize() { return partySize; }

    /** The most players of the party ("2 of 4": 4); 0 when there is no party. */
    public int partyMax() { return partyMax; }

    /** The labels of the buttons, in their order (at most two, unmodifiable). */
    public List<String> buttonLabels() { return buttonLabels; }

    /** The URLs the buttons open, in the order of their labels (unmodifiable). */
    public List<String> buttonUrls() { return buttonUrls; }

    /** Whether the activity is an instanced game session (a match); null when not set. */
    public Boolean instance() { return instance; }

    /**
     * The activity as Discord reads it in SET_ACTIVITY: only the fields set, times in milliseconds since the epoch.
     * A new object at each call.
     */
    public JSONObject toJson() {
        JSONObject json = new JSONObject();
        if (type != null)
            json.put("type", type.code());
        if (details != null)
            json.put("details", details);
        if (state != null)
            json.put("state", state);
        if (startedAt != null || endsAt != null) {
            JSONObject timestamps = new JSONObject();
            if (startedAt != null)
                timestamps.put("start", startedAt.toEpochMilli());
            if (endsAt != null)
                timestamps.put("end", endsAt.toEpochMilli());
            json.put("timestamps", timestamps);
        }
        if (largeImage != null || smallImage != null) {
            JSONObject assets = new JSONObject();
            if (largeImage != null)
                assets.put("large_image", largeImage);
            if (largeText != null)
                assets.put("large_text", largeText);
            if (smallImage != null)
                assets.put("small_image", smallImage);
            if (smallText != null)
                assets.put("small_text", smallText);
            json.put("assets", assets);
        }
        if (partyId != null) {
            JSONObject party = new JSONObject();
            party.put("id", partyId);
            party.put("size", new JSONArray().put(partySize).put(partyMax));
            json.put("party", party);
        }
        if (!buttonLabels.isEmpty()) {
            JSONArray buttons = new JSONArray();
            for (int i = 0; i < buttonLabels.size(); ++i)
                buttons.put(new JSONObject().put("label", buttonLabels.get(i)).put("url", buttonUrls.get(i)));
            json.put("buttons", buttons);
        }
        if (instance != null)
            json.put("instance", instance.booleanValue());
        return json;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other)
            return true;
        if (!(other instanceof DiscordActivity))
            return false;
        DiscordActivity that = (DiscordActivity) other;
        return type == that.type && partySize == that.partySize && partyMax == that.partyMax
                && Objects.equals(details, that.details) && Objects.equals(state, that.state)
                && Objects.equals(startedAt, that.startedAt) && Objects.equals(endsAt, that.endsAt)
                && Objects.equals(largeImage, that.largeImage) && Objects.equals(largeText, that.largeText)
                && Objects.equals(smallImage, that.smallImage) && Objects.equals(smallText, that.smallText)
                && Objects.equals(partyId, that.partyId) && buttonLabels.equals(that.buttonLabels)
                && buttonUrls.equals(that.buttonUrls) && Objects.equals(instance, that.instance);
    }

    @Override
    public int hashCode() {
        return Objects.hash(type, details, state, startedAt, endsAt, largeImage, largeText, smallImage, smallText,
                partyId, partySize, partyMax, buttonLabels, buttonUrls, instance);
    }

    @Override
    public String toString() {
        return toJson().toString();
    }

    /**
     * Sets the fields of a {@link DiscordActivity}, then checks them against the limits of Discord in {@link #build()}.
     * Not thread-safe: one builder per thread.
     */
    public static final class Builder {
        private EActivityType type;
        private String details;
        private String state;
        private Instant startedAt;
        private Instant endsAt;
        private String largeImage;
        private String largeText;
        private String smallImage;
        private String smallText;
        private String partyId;
        private int partySize;
        private int partyMax;
        private final List<String> buttonLabels = new ArrayList<>(MAX_BUTTONS);
        private final List<String> buttonUrls = new ArrayList<>(MAX_BUTTONS);
        private Boolean instance;

        private Builder() {}

        private Builder(DiscordActivity activity) {
            type = activity.type;
            details = activity.details;
            state = activity.state;
            startedAt = activity.startedAt;
            endsAt = activity.endsAt;
            largeImage = activity.largeImage;
            largeText = activity.largeText;
            smallImage = activity.smallImage;
            smallText = activity.smallText;
            partyId = activity.partyId;
            partySize = activity.partySize;
            partyMax = activity.partyMax;
            buttonLabels.addAll(activity.buttonLabels);
            buttonUrls.addAll(activity.buttonUrls);
            instance = activity.instance;
        }

        /** The verb shown before the name of the application; null removes it. */
        public Builder type(EActivityType type) {
            this.type = type;
            return this;
        }

        /** The first line, 2 to 128 characters; null removes it. */
        public Builder details(String details) {
            this.details = details;
            return this;
        }

        /** The second line, 2 to 128 characters; null removes it. */
        public Builder state(String state) {
            this.state = state;
            return this;
        }

        /** Discord counts the time elapsed since this wall-clock time; null removes it. */
        public Builder startedAt(Instant start) {
            this.startedAt = start;
            return this;
        }

        /** Discord counts the time elapsed from now. */
        public Builder startNow() {
            return startedAt(Instant.now());
        }

        /** Discord counts down to this wall-clock time; null removes it. */
        public Builder endsAt(Instant end) {
            this.endsAt = end;
            return this;
        }

        /**
         * The large image: the key of an image uploaded to the application on the Developer Portal of Discord, or an
         * URL; its text (null for none) is shown over it. A null key removes both.
         */
        public Builder largeImage(String key, String text) {
            this.largeImage = key;
            this.largeText = key == null ? null : text;
            return this;
        }

        /** The small image, drawn over a corner of the large one, as {@link #largeImage}. */
        public Builder smallImage(String key, String text) {
            this.smallImage = key;
            this.smallText = key == null ? null : text;
            return this;
        }

        /** A party of {@code size} players out of {@code max} ("2 of 4"); a null id removes it. */
        public Builder party(String id, int size, int max) {
            this.partyId = id;
            this.partySize = id == null ? 0 : size;
            this.partyMax = id == null ? 0 : max;
            return this;
        }

        /** Adds a button that opens the URL (at most two, checked by {@link #build()}). */
        public Builder button(String label, String url) {
            buttonLabels.add(Objects.requireNonNull(label, "label"));
            buttonUrls.add(Objects.requireNonNull(url, "url"));
            return this;
        }

        /** Removes the buttons. */
        public Builder clearButtons() {
            buttonLabels.clear();
            buttonUrls.clear();
            return this;
        }

        /** Whether the activity is an instanced game session (a match); null removes it. */
        public Builder instance(Boolean instance) {
            this.instance = instance;
            return this;
        }

        /**
         * The activity, checked against the limits of Discord (the constants of {@link DiscordActivity}).
         * @throws IllegalArgumentException when a field is out of its limits: the message names the field
         */
        public DiscordActivity build() {
            checkText("details", details);
            checkText("state", state);
            checkText("large image text", largeText);
            checkText("small image text", smallText);
            checkLength("large image", largeImage, 1, MAX_IMAGE_KEY_LENGTH);
            checkLength("small image", smallImage, 1, MAX_IMAGE_KEY_LENGTH);
            if (startedAt != null && endsAt != null && endsAt.isBefore(startedAt))
                throw new IllegalArgumentException("The end of the activity (" + endsAt + ") is before its start ("
                        + startedAt + ")");
            if (partyId != null) {
                checkLength("party id", partyId, 1, MAX_PARTY_ID_LENGTH);
                if (partySize < 1 || partyMax < partySize)
                    throw new IllegalArgumentException("The party size must be 1 <= size <= max, got " + partySize
                            + " of " + partyMax);
            }
            if (buttonLabels.size() > MAX_BUTTONS)
                throw new IllegalArgumentException("At most " + MAX_BUTTONS + " buttons, got " + buttonLabels.size());
            for (int i = 0; i < buttonLabels.size(); ++i) {
                checkLength("button label", buttonLabels.get(i), 1, MAX_BUTTON_LABEL_LENGTH);
                checkLength("button url", buttonUrls.get(i), 1, MAX_BUTTON_URL_LENGTH);
            }
            return new DiscordActivity(this);
        }

        private static void checkText(String field, String value) {
            checkLength(field, value, MIN_TEXT_LENGTH, MAX_TEXT_LENGTH);
        }

        private static void checkLength(String field, String value, int min, int max) {
            if (value == null)
                return;
            int length = value.codePointCount(0, value.length());
            if (length < min || length > max)
                throw new IllegalArgumentException("The " + field + " of the activity must have " + min + " to " + max
                        + " characters, got " + length + ": ->" + value + "<-");
        }
    }
}
