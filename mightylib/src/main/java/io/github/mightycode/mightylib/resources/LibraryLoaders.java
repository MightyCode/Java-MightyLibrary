package io.github.mightycode.mightylib.resources;

import io.github.mightycode.mightylib.algorithms.wavefunctioncollapse.WaveCollapseRulesLoader;
import io.github.mightycode.mightylib.graphics.shader.IShaderService;
import io.github.mightycode.mightylib.graphics.shader.ShaderLoader;
import io.github.mightycode.mightylib.graphics.text.FontLoader;
import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.resources.animation.AnimationSetLoader;
import io.github.mightycode.mightylib.resources.animation.AnimationSetReader;
import io.github.mightycode.mightylib.resources.animation.aseprite.AsepriteAnimationReader;
import io.github.mightycode.mightylib.resources.cubemap.CubeMapLoader;
import io.github.mightycode.mightylib.resources.config.ConfigData;
import io.github.mightycode.mightylib.resources.config.ConfigDataLoader;
import io.github.mightycode.mightylib.resources.data.JSONLoader;
import io.github.mightycode.mightylib.resources.internal.BatchLoader;
import io.github.mightycode.mightylib.resources.map.MapWorldLoader;
import io.github.mightycode.mightylib.resources.map.TextTileMapReader;
import io.github.mightycode.mightylib.resources.map.TextTileSetReader;
import io.github.mightycode.mightylib.resources.map.TileMapLoader;
import io.github.mightycode.mightylib.resources.map.TileSetLoader;
import io.github.mightycode.mightylib.resources.models.ModelLoader;
import io.github.mightycode.mightylib.resources.script.ScriptDataLoader;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectLoader;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectReader;
import io.github.mightycode.mightylib.resources.screeneffect.ScreenEffectPresetLoader;
import io.github.mightycode.mightylib.resources.screeneffect.ScreenEffectPresetReader;
import io.github.mightycode.mightylib.resources.sound.MusicLoader;
import io.github.mightycode.mightylib.resources.sound.MusicReader;
import io.github.mightycode.mightylib.resources.sound.SoundDescriptionReader;
import io.github.mightycode.mightylib.resources.sound.SoundLoader;
import io.github.mightycode.mightylib.resources.svg.SVGDataLoader;
import io.github.mightycode.mightylib.resources.texture.IconLoader;
import io.github.mightycode.mightylib.resources.texture.TextureDataAtlasLoader;
import io.github.mightycode.mightylib.resources.texture.TextureDataLoader;
import io.github.mightycode.mightylib.scripting.IScriptService;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * The loaders of the library. The engine registers the mandatory ones itself; a game registers the optional ones it
 * uses, one by one or all of them: registry.resources().addAll(LibraryLoaders.all()).
 */
public final class LibraryLoaders {
    private LibraryLoaders() {}

    /**
     * New instances of the optional loaders: tile sets, tile maps, sounds, musics, models, texture atlases, rules of
     * the wave function collapse, cubemaps, SVG files.
     */
    public static List<ResourceLoader> all() {
        List<ResourceLoader> loaders = new ArrayList<>();
        loaders.add(new TileSetLoader());
        loaders.add(new TileMapLoader());
        loaders.add(new SoundLoader());
        loaders.add(new MusicLoader());
        loaders.add(new ModelLoader());
        loaders.add(new TextureDataAtlasLoader());
        loaders.add(new WaveCollapseRulesLoader());
        loaders.add(new CubeMapLoader());
        loaders.add(new SVGDataLoader());
        return loaders;
    }

    /**
     * New instances of the readers of the library, registered by the plugin of the engine: the text formats of the
     * engine for the tile maps (.tilemap), the tile sets (.tileset), the sets of animations (.anim), the sounds drawn
     * from several files (.sound), the musics (.music), the particle effects (.particles), the presets of full
     * screen effects (.screeneffects), and the exports of Aseprite (.aseprite.json).
     */
    public static List<IResourceReader<?>> readers() {
        List<IResourceReader<?>> readers = new ArrayList<>();
        readers.add(new TextTileSetReader());
        readers.add(new TextTileMapReader());
        readers.add(new AnimationSetReader());
        readers.add(new AsepriteAnimationReader());
        readers.add(new SoundDescriptionReader());
        readers.add(new MusicReader());
        readers.add(new ParticleEffectReader());
        readers.add(new ScreenEffectPresetReader());
        return readers;
    }

    /**
     * New instances of the mandatory loaders, registered by the plugin of the engine (a plugin replaces one with
     * registry.resources().replace).
     * @param shaderService read by the loader of the shaders when it works (the services are created after the
     *                      registration of the plugins)
     * @param scriptService read by the loader of the scripts when a script runs
     * @param playerData    writes the player's layers of the configurations (Engine.playerData())
     */
    public static List<ResourceLoader> mandatory(Supplier<IShaderService> shaderService,
                                                 Supplier<IScriptService> scriptService, PlayerData playerData) {
        return Mandatory(shaderService, scriptService, new ConfigDataLoader(playerData));
    }

    // configs: the loader of the configurations, null to leave it out
    private static List<ResourceLoader> Mandatory(Supplier<IShaderService> shaderService,
                                                  Supplier<IScriptService> scriptService, ResourceLoader configs) {
        List<ResourceLoader> loaders = new ArrayList<>();
        loaders.add(new ShaderLoader(shaderService));
        loaders.add(new IconLoader());
        loaders.add(new TextureDataLoader());
        loaders.add(new AnimationSetLoader());
        // After the textures and the sets of animations its emitters name
        loaders.add(new ParticleEffectLoader());
        // After the textures of its tables
        loaders.add(new ScreenEffectPresetLoader());
        loaders.add(new FontLoader());
        loaders.add(new JSONLoader());
        loaders.add(new ScriptDataLoader(scriptService));
        // Without a reader of worlds (Tiled.register) it finds no file
        loaders.add(new MapWorldLoader());
        if (configs != null)
            loaders.add(configs);
        loaders.add(new BatchLoader());
        return loaders;
    }

    // The simple name of the library loader of this type of data, null if none
    static String loaderName(Class<? extends DataType> type) {
        for (ResourceLoader loader : all()) {
            if (loader.getType().equals(type))
                return loader.getClass().getSimpleName();
        }
        // The loader of the configurations needs the data of the player: its type is enough
        if (type.equals(ConfigData.class))
            return ConfigDataLoader.class.getSimpleName();
        for (ResourceLoader loader : Mandatory(() -> null, () -> null, null)) {
            if (loader.getType().equals(type))
                return loader.getClass().getSimpleName();
        }

        return null;
    }
}
