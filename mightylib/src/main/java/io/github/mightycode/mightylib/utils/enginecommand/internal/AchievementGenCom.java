package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.achievements.Achievement;
import io.github.mightycode.mightylib.achievements.EngineAchievements;
import io.github.mightycode.mightylib.achievements.PlayerCounter;
import io.github.mightycode.mightylib.achievements.internal.AchievementsAccess;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandContext;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.Option;
import io.github.mightycode.mightylib.utils.internal.IdentifierNames;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.choice;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.longValue;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.suggest;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.argument;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.literal;

/** The achievements of the player (Engine.achievements) and its counters: listed, unlocked, counted, forgotten. */
final class AchievementGenCom extends BaseCommand {
    static final String COMMAND_NAME = "achievement";

    private static final String NAME = "name";
    private static final String NUMBER = "number";
    private static final String STATE = "state";
    private static final String ALL = "all";
    private static final String ON = "on";
    private static final String NAME_HELP = "Its identifier (game:ten_wins), or its path alone when no other one has it"
            + " (ten_wins), case ignored";

    private final Supplier<EngineAchievements> achievements;

    AchievementGenCom() {
        this(() -> Views.engine().achievements());
    }

    // The achievements read when the command runs (tests give their own)
    AchievementGenCom(Supplier<EngineAchievements> achievements) {
        super(ListGeneralCommand.Id(COMMAND_NAME), ECommandLevel.DEV,
                "The achievements of the player and its counters: list, unlock, count, reset, suspend; kept for the "
                        + "next runs");
        this.achievements = achievements;
    }

    @Override
    protected void syntax(CommandNode root) {
        root.then(literal("list").executes("Every achievement with its state, then the counters", context -> list()))
                .then(literal("unlock").then(argument(NAME, suggest(() -> IdentifierNames.Completions(byName().keySet())),
                        NAME_HELP).executes("Unlock an achievement, as the game does", this::unlock)))
                .then(literal("add").then(argument(NAME, suggest(() -> IdentifierNames.Completions(
                        countersByName().keySet())), NAME_HELP).then(argument(NUMBER, longValue(0, Long.MAX_VALUE),
                        "How much is counted").executes("Increase a counter", this::add))))
                .then(literal("reset").option(Option.of(ALL, "Every achievement and every counter"))
                        .executes("With --all: as if the player never had nor counted anything",
                                context -> context.has(ALL) ? resetAll() : CommandResult.error(
                                        "Name an achievement or a counter, or --all for everything"))
                        .then(argument(NAME, suggest(() -> IdentifierNames.Completions(all())), NAME_HELP)
                                .executes("Forget an achievement or a counter", context -> context.has(ALL)
                                        ? CommandResult.error("A name or --all, not both") : reset(context))))
                .then(literal("suspend").then(argument(STATE, choice(ON, "off"),
                        "on: nothing is unlocked nor counted any more").executes("Suspend the achievements or not",
                        context -> suspend(context.get(STATE).equals(ON)))));
    }

    // ---- Names ----

    private Map<Identifier, Achievement> byName() {
        return achievements.get().list().stream().collect(Collectors.toMap(Achievement::identifier,
                Function.identity()));
    }

    private Map<Identifier, PlayerCounter> countersByName() {
        return AchievementsAccess.achievements().counters(achievements.get()).stream()
                .collect(Collectors.toMap(PlayerCounter::identifier, Function.identity()));
    }

    private Set<Identifier> all() {
        Set<Identifier> all = new LinkedHashSet<>(byName().keySet());
        all.addAll(countersByName().keySet());
        return all;
    }

    private interface IOnIdentifier {
        CommandResult run(Identifier identifier);
    }

    private static CommandResult WithName(CommandContext context, String kind, Set<Identifier> identifiers,
                                          IOnIdentifier action) {
        String name = context.get(NAME);
        List<Identifier> matches = IdentifierNames.Match(identifiers, name);
        if (matches.isEmpty())
            return CommandResult.error("Unknown " + kind + " ->" + name + "<-: see " + COMMAND_NAME + " list");
        if (matches.size() > 1)
            return CommandResult.error("Ambiguous " + kind + " ->" + name + "<-, give its identifier: "
                    + matches.stream().map(Identifier::toString).collect(Collectors.joining(", ")));
        return action.run(matches.get(0));
    }

    // ---- Actions ----

    private CommandResult unlock(CommandContext context) {
        return WithName(context, "achievement", byName().keySet(), identifier -> {
            Achievement achievement = byName().get(identifier);
            if (achievements.get().isUnlocked(achievement))
                return CommandResult.ok("Already " + line(achievement), json(achievement));
            if (achievements.get().isSuspended())
                return Suspended();
            achievements.get().unlock(achievement);
            return CommandResult.ok(line(achievement), json(achievement));
        });
    }

    private CommandResult add(CommandContext context) {
        return WithName(context, "counter", countersByName().keySet(), identifier -> {
            if (achievements.get().isSuspended())
                return Suspended();
            PlayerCounter counter = countersByName().get(identifier);
            achievements.get().add(counter, context.get(NUMBER));
            return CommandResult.ok(line(counter), json(counter));
        });
    }

    private static CommandResult Suspended() {
        return CommandResult.error("The achievements are suspended: see " + COMMAND_NAME + " suspend off");
    }

    private CommandResult reset(CommandContext context) {
        return WithName(context, "achievement or counter", all(), identifier -> {
            Achievement achievement = byName().get(identifier);
            PlayerCounter counter = countersByName().get(identifier);
            if (achievement != null)
                AchievementsAccess.achievements().reset(achievements.get(), achievement);
            if (counter != null)
                AchievementsAccess.achievements().reset(achievements.get(), counter);
            return achievement == null ? CommandResult.ok(line(counter), json(counter))
                    : CommandResult.ok(line(achievement) + comesBack(achievement), json(achievement));
        });
    }

    // Its counter stays, for the other achievements that wait for it
    private String comesBack(Achievement achievement) {
        return achievement.counter().filter(counter -> achievements.get().value(counter) >= achievement.goal())
                .map(counter -> ", unlocked again at the next count or start: reset " + counter + " too").orElse("");
    }

    private CommandResult resetAll() {
        List<Achievement> list = achievements.get().list();
        List<PlayerCounter> counters = AchievementsAccess.achievements().counters(achievements.get());
        for (Achievement achievement : list)
            AchievementsAccess.achievements().reset(achievements.get(), achievement);
        for (PlayerCounter counter : counters)
            AchievementsAccess.achievements().reset(achievements.get(), counter);
        return CommandResult.ok(list.size() + " achievement(s) and " + counters.size() + " counter(s) forgotten",
                new JSONObject().put("count", list.size()).put("counterCount", counters.size()));
    }

    private CommandResult suspend(boolean suspended) {
        achievements.get().setSuspended(suspended);
        return CommandResult.ok("Achievements " + (suspended ? "suspended" : "not suspended"),
                new JSONObject().put("suspended", suspended));
    }

    // ---- Texts ----

    private CommandResult list() {
        EngineAchievements all = achievements.get();
        long unlocked = all.list().stream().filter(all::isUnlocked).count();
        StringBuilder message = new StringBuilder(unlocked + " / " + all.list().size() + " achievement(s)"
                + (all.isSuspended() ? ", suspended" : ""));
        JSONArray list = new JSONArray();
        for (Achievement achievement : all.list()) {
            message.append('\n').append(line(achievement)).append(", ").append(achievement.label());
            list.put(json(achievement));
        }
        JSONArray counters = new JSONArray();
        for (PlayerCounter counter : AchievementsAccess.achievements().counters(all)) {
            message.append("\ncounter ").append(line(counter));
            counters.put(json(counter));
        }
        return CommandResult.ok(message.toString(), new JSONObject().put("count", all.list().size())
                .put("unlocked", unlocked).put("suspended", all.isSuspended()).put("achievements", list)
                .put("counters", counters));
    }

    private String line(Achievement achievement) {
        EngineAchievements all = achievements.get();
        String state = all.unlockedAt(achievement).map(date -> "unlocked " + date).orElse("locked");
        return achievement + ": " + state + achievement.counter().map(counter -> " (" + all.value(counter) + " / "
                + achievement.goal() + ")").orElse("");
    }

    private String line(PlayerCounter counter) { return counter + " = " + achievements.get().value(counter); }

    private JSONObject json(Achievement achievement) {
        EngineAchievements all = achievements.get();
        JSONObject json = new JSONObject()
                .put("id", achievement.toString())
                .put("unlocked", all.isUnlocked(achievement))
                .put("progress", all.progress(achievement))
                .put("label", achievement.label())
                .put("description", achievement.description())
                .put("icon", achievement.icon())
                .put("hidden", achievement.isHidden())
                .put("plugin", AchievementsAccess.achievements().plugin(all, achievement));
        // Absent otherwise
        all.unlockedAt(achievement).ifPresent(date -> json.put("unlockedAt", date.toString()));
        achievement.counter().ifPresent(counter -> json.put("counter", counter.toString())
                .put("value", all.value(counter)).put("goal", achievement.goal()));
        achievement.fact().ifPresent(fact -> json.put("fact", fact.toString()));
        return json;
    }

    private JSONObject json(PlayerCounter counter) {
        JSONObject json = new JSONObject().put("id", counter.toString()).put("value", achievements.get().value(counter));
        counter.fact().ifPresent(fact -> json.put("fact", fact.toString()));
        return json;
    }
}
