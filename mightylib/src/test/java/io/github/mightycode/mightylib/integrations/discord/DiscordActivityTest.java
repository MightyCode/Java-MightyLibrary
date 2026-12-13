package io.github.mightycode.mightylib.integrations.discord;

import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The JSON of SET_ACTIVITY: exact, only the fields set, times in milliseconds; the limits of Discord refused with a
// message that names the field; immutable, copied by toBuilder
class DiscordActivityTest {
    private static String repeat(char c, int count) {
        StringBuilder text = new StringBuilder(count);
        for (int i = 0; i < count; ++i)
            text.append(c);
        return text.toString();
    }

    @Test
    void emptyActivityIsAnEmptyObject() {
        assertEquals("{}", DiscordActivity.builder().build().toJson().toString());
    }

    @Test
    void everyFieldIsWrittenAsDiscordReadsIt() {
        DiscordActivity activity = DiscordActivity.builder()
                .type(EActivityType.COMPETING)
                .details("Level 3").state("In a group")
                .startedAt(Instant.ofEpochMilli(1_700_000_000_123L)).endsAt(Instant.ofEpochMilli(1_700_000_600_000L))
                .largeImage("map", "The map").smallImage("hero", null)
                .party("party-1", 2, 4)
                .button("Website", "https://example.com").button("Wiki", "https://example.com/wiki")
                .instance(true)
                .build();

        JSONObject expected = new JSONObject("{\"type\":5,\"details\":\"Level 3\",\"state\":\"In a group\","
                + "\"timestamps\":{\"start\":1700000000123,\"end\":1700000600000},"
                + "\"assets\":{\"large_image\":\"map\",\"large_text\":\"The map\",\"small_image\":\"hero\"},"
                + "\"party\":{\"id\":\"party-1\",\"size\":[2,4]},"
                + "\"buttons\":[{\"label\":\"Website\",\"url\":\"https://example.com\"},"
                + "{\"label\":\"Wiki\",\"url\":\"https://example.com/wiki\"}],"
                + "\"instance\":true}");
        assertTrue(expected.similar(activity.toJson()), activity.toJson().toString());
    }

    @Test
    void fieldsNotSetAreOmitted() {
        JSONObject json = DiscordActivity.builder().state("Menu").startedAt(Instant.ofEpochMilli(5)).build().toJson();
        assertEquals(2, json.length());
        assertEquals("Menu", json.getString("state"));
        assertEquals(1, json.getJSONObject("timestamps").length());
        assertEquals(5L, json.getJSONObject("timestamps").getLong("start"));
        assertFalse(json.has("details"));
        assertFalse(json.has("assets"));
        assertFalse(json.has("party"));
        assertFalse(json.has("buttons"));
    }

    @Test
    void nullRemovesAField() {
        DiscordActivity activity = DiscordActivity.builder().details("Level").largeImage("map", "Map")
                .party("p", 1, 2).build();
        DiscordActivity removed = activity.toBuilder().details(null).largeImage(null, "ignored").party(null, 1, 2)
                .build();
        assertEquals("{}", removed.toJson().toString());
        assertNull(removed.largeImageText());
        assertEquals(0, removed.partyMax());
    }

    @Test
    void startNowIsTheWallClock() {
        long before = System.currentTimeMillis();
        DiscordActivity activity = DiscordActivity.builder().startNow().build();
        long after = System.currentTimeMillis();
        long start = activity.toJson().getJSONObject("timestamps").getLong("start");
        assertTrue(start >= before && start <= after, start + " not in [" + before + ", " + after + "]");
    }

    @Test
    void textsOutOfTheirLimitsAreRefusedWithTheirField() {
        assertRefused("details", DiscordActivity.builder().details("a"));
        assertRefused("state", DiscordActivity.builder().state(repeat('s', 129)));
        assertRefused("large image text", DiscordActivity.builder().largeImage("map", "x"));
        assertRefused("small image text", DiscordActivity.builder().smallImage("map", repeat('t', 200)));
        assertRefused("large image", DiscordActivity.builder().largeImage("", null));
        assertRefused("small image", DiscordActivity.builder().smallImage(repeat('k', 257), null));
        assertRefused("party id", DiscordActivity.builder().party(repeat('p', 129), 1, 2));
        assertRefused("button label", DiscordActivity.builder().button(repeat('b', 33), "https://a.b"));
        assertRefused("button url", DiscordActivity.builder().button("Site", ""));

        // The bounds themselves are accepted
        DiscordActivity.builder().details("ab").state(repeat('s', 128)).largeImage(repeat('k', 256), null)
                .button(repeat('b', 32), repeat('u', 512)).build();
    }

    @Test
    void charactersAreCountedNotUtf16Units() {
        // Two emoji: two characters, four UTF-16 units
        assertEquals("😀😀",
                DiscordActivity.builder().state("😀😀").build().state());
        assertRefused("state", DiscordActivity.builder().state("😀"));
    }

    @Test
    void partyAndButtonsAndTimesAreChecked() {
        assertRefused("party size", DiscordActivity.builder().party("p", 5, 4));
        assertRefused("party size", DiscordActivity.builder().party("p", 0, 4));
        assertRefused("2 buttons, got 3",DiscordActivity.builder().button("A1", "u").button("B2", "u").button("C3", "u"));
        assertRefused("before its start", DiscordActivity.builder().startedAt(Instant.ofEpochMilli(10))
                .endsAt(Instant.ofEpochMilli(5)));
    }

    @Test
    void activityIsImmutable() {
        DiscordActivity.Builder builder = DiscordActivity.builder().details("First").button("Site", "https://a.b");
        DiscordActivity activity = builder.build();
        builder.details("Second").button("Wiki", "https://c.d");

        assertEquals("First", activity.details());
        assertEquals(List.of("Site"), activity.buttonLabels());
        assertThrows(UnsupportedOperationException.class, () -> activity.buttonLabels().add("x"));
        assertThrows(UnsupportedOperationException.class, () -> activity.buttonUrls().clear());
    }

    @Test
    void toBuilderCopiesEveryFieldAndEqualsComparesThem() {
        DiscordActivity activity = DiscordActivity.builder().type(EActivityType.WATCHING).details("Boss")
                .state("Phase 2").startedAt(Instant.ofEpochMilli(1)).largeImage("boss", "Boss").smallImage("hp", "Hp")
                .party("p", 3, 4).button("Site", "https://a.b").instance(false).build();
        DiscordActivity copy = activity.toBuilder().build();

        assertEquals(activity, copy);
        assertEquals(activity.hashCode(), copy.hashCode());
        assertNotEquals(activity, activity.toBuilder().party("p", 4, 4).build());
        assertNotEquals(activity, activity.toBuilder().clearButtons().build());
    }

    private static void assertRefused(String expectedInMessage, DiscordActivity.Builder builder) {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, builder::build);
        assertTrue(error.getMessage().contains(expectedInMessage), error.getMessage());
    }
}
