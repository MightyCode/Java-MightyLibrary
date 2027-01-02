package io.github.mightycode.mightylib.achievements.internal;

import io.github.mightycode.mightylib.achievements.Achievement;
import io.github.mightycode.mightylib.achievements.EngineAchievements;
import io.github.mightycode.mightylib.achievements.PlayerCounter;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.registry.ScriptingSection;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.IHostCall;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.scripting.ScriptSignature;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The module {@code achievements} of the scripts: an achievement unlocked, a counter of the player increased, and both
 * read. The facts of the game are told in Java only.
 */
public final class ScriptAchievements {
    public static final String MODULE = "achievements";

    private final Supplier<EngineAchievements> achievements;
    // What the scripts named, at the place of its symbol (null: not met yet): no name read again at each call
    private final List<Achievement> namedAchievements = new ArrayList<>();
    private final List<PlayerCounter> namedCounters = new ArrayList<>();

    private ScriptAchievements(Supplier<EngineAchievements> achievements) {
        this.achievements = Objects.requireNonNull(achievements, "achievements");
    }

    /**
     * Registers the module achievements.
     *
     * @param achievements those the scripts read and change, asked at each call
     */
    public static void Register(ScriptingSection scripting, Supplier<EngineAchievements> achievements) {
        ScriptAchievements module = new ScriptAchievements(achievements);
        scripting.module(MODULE)
                .function("unlock", ScriptSignature.of("Unlocks the achievement of this identifier "
                                + "(\"game:secret_room\"), kept for the next runs; nothing if the player has it")
                        .argument("achievement", EScriptType.SYMBOL),
                        call -> achievements.get().unlock(module.achievement(call)))
                .function("isUnlocked", ScriptSignature.of("Whether the player has the achievement")
                        .argument("achievement", EScriptType.SYMBOL).returns("unlocked", EScriptType.BOOLEAN),
                        call -> call.result(achievements.get().isUnlocked(module.achievement(call))))
                .function("add", ScriptSignature.of("Increases the counter of the player of this identifier "
                                + "(\"game:wins\"), by 1 without number: the achievements whose goal is reached are "
                                + "unlocked").argument("counter", EScriptType.SYMBOL)
                        .optional("number", EScriptType.INTEGER), module::add)
                .function("value", ScriptSignature.of("What the counter holds, whatever the save played")
                        .argument("counter", EScriptType.SYMBOL).returns("value", EScriptType.INTEGER),
                        call -> call.result(achievements.get().value(module.counter(call))));
    }

    private void add(IHostCall call) {
        long number = call.has(1) ? call.integer(1) : 1;
        PlayerCounter counter = counter(call);
        if (number < 0)
            throw new ScriptException("achievements.add: a counter only grows, not by " + number);
        achievements.get().add(counter, number);
    }

    private Achievement achievement(IHostCall call) {
        return Named(call, "achievement", namedAchievements, achievements.get().list(), Achievement::identifier);
    }

    private PlayerCounter counter(IHostCall call) {
        return Named(call, "counter", namedCounters,
                AchievementsAccess.achievements().counters(achievements.get()), PlayerCounter::identifier);
    }

    private static <T> T Named(IHostCall call, String kind, List<T> named, List<T> declared,
                               Function<T, Identifier> identifier) {
        int symbol = call.symbol(0);
        T known = symbol < named.size() ? named.get(symbol) : null;
        if (known != null)
            return known;

        String name = call.service().symbolName(symbol);
        for (T each : declared) {
            if (identifier.apply(each).toString().equals(name)) {
                while (named.size() <= symbol)
                    named.add(null);
                named.set(symbol, each);
                return each;
            }
        }
        throw new ScriptException("achievements: no " + kind + " ->" + name + "<-, a full identifier like "
                + "\"game:name\" (the command \"achievement list\" gives them)");
    }
}
