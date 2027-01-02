package io.github.mightycode.mightylib.services;

import io.github.mightycode.mightylib.achievements.IAchievementNotices;
import io.github.mightycode.mightylib.console.IConsoleService;
import io.github.mightycode.mightylib.graphics.color.IColorService;
import io.github.mightycode.mightylib.graphics.shader.IShaderService;
import io.github.mightycode.mightylib.integrations.links.ILinkService;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.scripting.IScriptService;
import io.github.mightycode.mightylib.sounds.IMusicService;
import io.github.mightycode.mightylib.sounds.ISoundService;

/**
 * The keys of the services registered by the engine (shaders, colors, sound...): a plugin replaces one with
 * registry.services().replace.
 */
public final class EngineServices {
    private EngineServices() {}

    // Always registered, without fallback: the declarations of the shaders and the prelude of their sources
    public static final ServiceKey<IShaderService> SHADERS =
            ServiceKey.of(Identifier.of(Identifier.ENGINE_NAMESPACE, "shaders"), IShaderService.class);

    // Always registered, without fallback: the default color space of the draws
    public static final ServiceKey<IColorService> COLORS =
            ServiceKey.of(Identifier.of(Identifier.ENGINE_NAMESPACE, "colors"), IColorService.class);

    // Always registered: OpenAL, heard from the first output that comes; silent as fallback
    public static final ServiceKey<ISoundService> SOUND =
            ServiceKey.of(Identifier.of(Identifier.ENGINE_NAMESPACE, "sound"), ISoundService.class);

    // Always registered, above the sound: the current music, its fades and its mixes
    public static final ServiceKey<IMusicService> MUSIC =
            ServiceKey.of(Identifier.of(Identifier.ENGINE_NAMESPACE, "music"), IMusicService.class);

    // Always registered: Lua, a service that runs no script as fallback
    public static final ServiceKey<IScriptService> SCRIPTING =
            ServiceKey.of(Identifier.of(Identifier.ENGINE_NAMESPACE, "scripting"), IScriptService.class);

    // Always registered, without fallback: the web pages opened in the browser of the player
    public static final ServiceKey<ILinkService> LINKS =
            ServiceKey.of(Identifier.of(Identifier.ENGINE_NAMESPACE, "links"), ILinkService.class);

    // Always registered, without fallback: what tells the player that they got an achievement
    public static final ServiceKey<IAchievementNotices> ACHIEVEMENT_NOTICES = ServiceKey.of(
            Identifier.of(Identifier.ENGINE_NAMESPACE, "achievement_notices"), IAchievementNotices.class);

    // Only when the player has access to the commands (EngineConfig.setCommandAccess): test it with hasService
    public static final ServiceKey<IConsoleService> CONSOLE =
            ServiceKey.of(Identifier.of(Identifier.ENGINE_NAMESPACE, "console"), IConsoleService.class);
}
