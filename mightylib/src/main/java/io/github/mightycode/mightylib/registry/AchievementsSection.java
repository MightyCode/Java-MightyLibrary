package io.github.mightycode.mightylib.registry;

import io.github.mightycode.mightylib.achievements.Achievement;
import io.github.mightycode.mightylib.achievements.AchievementDeclaration;
import io.github.mightycode.mightylib.achievements.GameFact;
import io.github.mightycode.mightylib.achievements.PlayerCounter;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * The achievements of the player a plugin declares (EngineRegistry.achievements), and its counters. What the player has
 * is read and changed in Engine.achievements.
 */
public final class AchievementsSection {
    private final Registrations registrations;
    private final EngineRegistry registry;

    AchievementsSection(Registrations registrations, EngineRegistry registry) {
        this.registrations = registrations;
        this.registry = registry;
    }

    /**
     * Registers achievements, in the order a list shows them, each with the counter of this plugin it waits for. One
     * may also wait for a counter or a fact of another plugin.
     * @throws IllegalArgumentException if an identifier is outside the namespace of the plugin, or a fact is told with
     *                                  an object of another class
     * @throws IllegalStateException    if an achievement has this identifier, or another counter has the one of its own
     */
    public AchievementsSection register(Achievement... achievements) {
        registrations.checkOpen();
        for (Achievement achievement : achievements) {
            registry.checkNamespace(achievement.identifier());
            registrations.achievements.register(registry.namespace(), achievement.identifier(),
                    new AchievementDeclaration(achievement, registry.namespace()));
            declareNeeds(achievement);
        }
        return this;
    }

    /**
     * Replaces the achievement of a previous plugin with this identifier: what unlocks it, its texts, its icon. The
     * players who have it keep it.
     * @throws IllegalStateException if no achievement has this identifier
     */
    public AchievementsSection replace(Achievement achievement) {
        registrations.checkOpen();
        registrations.achievements.replace(registry.namespace(), achievement.identifier(),
                new AchievementDeclaration(achievement, registry.namespace()));
        declareNeeds(achievement);
        return this;
    }

    // Of another plugin, the counter is only named: that plugin declares it (checked at the freeze)
    private void declareNeeds(Achievement achievement) {
        achievement.fact().ifPresent(this::checkFact);
        achievement.counter().ifPresent(counter -> {
            counter.fact().ifPresent(this::checkFact);
            if (counter.identifier().namespace().equals(registry.namespace()))
                declare(counter);
        });
    }

    /**
     * Declares a counter that no achievement of this plugin waits for: a statistic, or one left to the mods.
     * @throws IllegalArgumentException if its identifier is outside the namespace of the plugin
     * @throws IllegalStateException    if another counter has this identifier
     */
    public AchievementsSection counter(PlayerCounter counter) {
        registrations.checkOpen();
        registry.checkNamespace(counter.identifier());
        counter.fact().ifPresent(this::checkFact);
        declare(counter);
        return this;
    }

    private void declare(PlayerCounter counter) {
        PlayerCounter known = registrations.counters.get(counter.identifier());
        if (known == null)
            registrations.counters.register(registry.namespace(), counter.identifier(), counter);
        else if (!IsSame(known, counter))
            throw new IllegalStateException("Two different counters " + counter + " in the plugin "
                    + registry.namespace() + ": keep one constant and use it everywhere");
    }

    // Two conditions can't be compared: a counter that counts a fact is the same constant
    private static boolean IsSame(PlayerCounter one, PlayerCounter other) {
        return one == other || (one.fact().isEmpty() && other.fact().isEmpty()
                && one.formerIdentifiers().equals(other.formerIdentifiers()));
    }

    private void checkFact(GameFact<?> fact) {
        GameFact<?> known = registrations.facts.putIfAbsent(fact.identifier(), fact);
        if (known != null && known.type() != fact.type())
            throw new IllegalArgumentException("The fact " + fact + " named by " + registry.namespace()
                    + " is told with a " + known.type().getSimpleName() + ", not a " + fact.type().getSimpleName());
    }

    /**
     * Calls this listener each time the player gets an achievement, its own or one of another plugin, on the main
     * thread, in the order of the plugins. Those of the previous runs are not told again: read
     * {@code EngineAchievements.list} at the start to know them. Not called in a replay. One that throws is reported,
     * the next ones are called; in strict mode (EngineConfig.setStrictResources) the exception is thrown again after.
     */
    public AchievementsSection onUnlocked(Consumer<? super Achievement> listener) {
        registrations.checkOpen();
        registrations.addUnlockListener(registry.namespace(), Objects.requireNonNull(listener, "listener"));
        return this;
    }
}
