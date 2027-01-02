package io.github.mightycode.mightylib.achievements;

import io.github.mightycode.mightylib.achievements.internal.AchievementsAccess;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.PlayerDataTestAccess;
import io.github.mightycode.mightylib.registry.AchievementsSection;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.registry.Registrations;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

// The achievements of plugins without a started engine (BareEngineExtension, MainThreadTestAccess.setCurrentAsMain)
public final class TestAchievements {
    private TestAchievements() {}

    // A plugin that only declares achievements
    public static IPlugin plugin(String namespace, Consumer<AchievementsSection> register) {
        return new IPlugin() {
            @Override
            public String namespace() { return namespace; }

            @Override
            public void register(EngineRegistry registry) { register.accept(registry.achievements()); }
        };
    }

    // As at the start of an engine whose player has this folder
    public static EngineAchievements start(Path folder, Executor executor, boolean strict, IPlugin... plugins) {
        Registrations registrations = EngineRegistry.Collect(plugin(Identifier.ENGINE_NAMESPACE, section -> {}),
                List.of(plugins));
        EngineAchievements achievements = AchievementsAccess.achievements().create(Engine.current(),
                registrations.achievements(), registrations.counters(), registrations.unlockListeners(),
                PlayerDataTestAccess.withExecutor(folder, executor), strict);
        AchievementsAccess.achievements().start(achievements);
        return achievements;
    }
}
