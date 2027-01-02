/**
 * MightyLibrary, a 2D and 3D game engine on LWJGL (OpenGL 3.3, GLFW, OpenAL): windows, scenes, resources loaded in
 * the background, 2D rendering in batches, text, GUI, inputs, sounds and an in-game console. A game describes itself
 * in an {@link io.github.mightycode.mightylib.main.EngineConfig}, its start scene included, and runs it with
 * {@link io.github.mightycode.mightylib.main.MainLoop#run}.
 *
 * <p>Each package declares a status ({@code @API(status = ...)}, shown on its page): {@code STABLE} is the contract
 * promised for the version 1.0, {@code EXPERIMENTAL} may still change in any version. The internal packages of the
 * engine are neither exported nor shown here.
 *
 * <p>Experimental packages (every other package is stable):
 * <ul>
 * <li>{@link io.github.mightycode.mightylib.achievements}</li>
 * <li>{@link io.github.mightycode.mightylib.algorithms}</li>
 * <li>{@link io.github.mightycode.mightylib.algorithms.astar}</li>
 * <li>{@link io.github.mightycode.mightylib.algorithms.dijkstra}</li>
 * <li>{@link io.github.mightycode.mightylib.algorithms.graph}</li>
 * <li>{@link io.github.mightycode.mightylib.algorithms.wavefunctioncollapse}</li>
 * <li>{@link io.github.mightycode.mightylib.console}</li>
 * <li>{@link io.github.mightycode.mightylib.entities}</li>
 * <li>{@link io.github.mightycode.mightylib.entities.combat}</li>
 * <li>{@link io.github.mightycode.mightylib.graphics.color}</li>
 * <li>{@link io.github.mightycode.mightylib.graphics.debug}</li>
 * <li>{@link io.github.mightycode.mightylib.graphics.lighting}</li>
 * <li>{@link io.github.mightycode.mightylib.graphics.lighting.lights}</li>
 * <li>{@link io.github.mightycode.mightylib.graphics.lighting.materials}</li>
 * <li>{@link io.github.mightycode.mightylib.graphics.particles}</li>
 * <li>{@link io.github.mightycode.mightylib.graphics.path}</li>
 * <li>{@link io.github.mightycode.mightylib.graphics.renderer._2D.batch}</li>
 * <li>{@link io.github.mightycode.mightylib.graphics.renderer._2D.cutout}</li>
 * <li>{@link io.github.mightycode.mightylib.graphics.renderer._2D.light}</li>
 * <li>{@link io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect}</li>
 * <li>{@link io.github.mightycode.mightylib.graphics.renderer._2D.svg}</li>
 * <li>{@link io.github.mightycode.mightylib.graphics.renderer._3D}</li>
 * <li>{@link io.github.mightycode.mightylib.graphics.renderer._3D.heightMap}</li>
 * <li>{@link io.github.mightycode.mightylib.graphics.renderer._3D.shape}</li>
 * <li>{@link io.github.mightycode.mightylib.graphics.renderer._3D.terrain}</li>
 * <li>{@link io.github.mightycode.mightylib.integrations.discord}</li>
 * <li>{@link io.github.mightycode.mightylib.integrations.links}</li>
 * <li>{@link io.github.mightycode.mightylib.network}</li>
 * <li>{@link io.github.mightycode.mightylib.options}</li>
 * <li>{@link io.github.mightycode.mightylib.physics}</li>
 * <li>{@link io.github.mightycode.mightylib.physics.arcade}</li>
 * <li>{@link io.github.mightycode.mightylib.physics.collision}</li>
 * <li>{@link io.github.mightycode.mightylib.physics.cutout}</li>
 * <li>{@link io.github.mightycode.mightylib.physics.route}</li>
 * <li>{@link io.github.mightycode.mightylib.random}</li>
 * <li>{@link io.github.mightycode.mightylib.replay}</li>
 * <li>{@link io.github.mightycode.mightylib.resources.animation.aseprite}</li>
 * <li>{@link io.github.mightycode.mightylib.resources.config}</li>
 * <li>{@link io.github.mightycode.mightylib.resources.cubemap}</li>
 * <li>{@link io.github.mightycode.mightylib.resources.map.tiled}</li>
 * <li>{@link io.github.mightycode.mightylib.resources.models}</li>
 * <li>{@link io.github.mightycode.mightylib.resources.particles}</li>
 * <li>{@link io.github.mightycode.mightylib.resources.screeneffect}</li>
 * <li>{@link io.github.mightycode.mightylib.resources.script}</li>
 * <li>{@link io.github.mightycode.mightylib.resources.sound.decoder}</li>
 * <li>{@link io.github.mightycode.mightylib.resources.source}</li>
 * <li>{@link io.github.mightycode.mightylib.resources.svg}</li>
 * <li>{@link io.github.mightycode.mightylib.saves}</li>
 * <li>{@link io.github.mightycode.mightylib.scenes.screen}</li>
 * <li>{@link io.github.mightycode.mightylib.scenes.transition}</li>
 * <li>{@link io.github.mightycode.mightylib.scheduling}</li>
 * <li>{@link io.github.mightycode.mightylib.scripting}</li>
 * <li>{@link io.github.mightycode.mightylib.tweaks}</li>
 * <li>{@link io.github.mightycode.mightylib.utils.valueDebug}</li>
 * </ul>
 *
 * <p>The <a href="{@docRoot}/../">user manual</a> explains how to use the engine.
 */
// The resources of the engine (assets/mightylib/) need no "opens": ClasspathSource looks up the folder
// "assets/mightylib" (package "assets", not a package of any module, so not encapsulated) then reads it as a path
// (folder or jar file system), never through the module.
module io.github.mightycode.mightylib {
    // In the public API (signatures): readable by the modules that read the engine
    requires transitive java.desktop;
    requires transitive org.joml;
    requires transitive org.json;
    // Annotations only (statuses of the API), optional at run time and at the compilation of a game; transitive as
    // they annotate exported types (-Xlint:exports), as JUnit 5 does
    requires static transitive org.apiguardian.api;
    // The key codes of GLFW (GLFW_KEY_*) are the vocabulary of the keys in the API (KeyboardManager, bindings): a
    // game reads them without requiring GLFW itself (org.lwjgl comes with it, transitive in GLFW)
    requires transitive org.lwjgl.glfw;

    requires jdk.jfr;
    // StAX reader of the SVG files (resources.svg); no XML type in the public API
    requires java.xml;
    // Provider of the jar file systems (ClasspathSource), only looked up at run time: named so that an image built
    // by jlink contains it
    requires jdk.zipfs;
    // HTTP debug server of the pages of a browser (command web, debug mode only); no HTTP type in the public API
    requires jdk.httpserver;
    requires org.lwjgl;
    requires org.lwjgl.assimp;
    requires org.lwjgl.openal;
    requires org.lwjgl.opengl;
    requires org.lwjgl.sdl;
    requires org.lwjgl.stb;
    // Automatic modules, named after their jar (no module name of their own): see docs/later.md
    requires jlayer;
    requires opensimplex;
    // Lua 5.4 of the script service (scripting.internal); no LuaJava type in the public API. Their jar of natives has
    // no class: it stays on the class path, where the loader of LuaJava finds its libraries as resources
    requires party.iroiro.luajava;
    requires party.iroiro.luajava.lua54;


    exports io.github.mightycode.mightylib.achievements;
    exports io.github.mightycode.mightylib.algorithms;
    exports io.github.mightycode.mightylib.algorithms.astar;
    exports io.github.mightycode.mightylib.algorithms.dijkstra;
    exports io.github.mightycode.mightylib.algorithms.graph;
    exports io.github.mightycode.mightylib.algorithms.wavefunctioncollapse;
    exports io.github.mightycode.mightylib.console;
    exports io.github.mightycode.mightylib.entities;
    exports io.github.mightycode.mightylib.entities.combat;
    exports io.github.mightycode.mightylib.graphics;
    exports io.github.mightycode.mightylib.graphics.color;
    exports io.github.mightycode.mightylib.graphics.debug;
    exports io.github.mightycode.mightylib.graphics.game;
    exports io.github.mightycode.mightylib.graphics.gui;
    exports io.github.mightycode.mightylib.graphics.lighting;
    exports io.github.mightycode.mightylib.graphics.lighting.lights;
    exports io.github.mightycode.mightylib.graphics.lighting.materials;
    exports io.github.mightycode.mightylib.graphics.particles;
    exports io.github.mightycode.mightylib.graphics.path;
    exports io.github.mightycode.mightylib.graphics.renderer;
    exports io.github.mightycode.mightylib.graphics.renderer._2D;
    exports io.github.mightycode.mightylib.graphics.renderer._2D.batch;
    exports io.github.mightycode.mightylib.graphics.renderer._2D.cutout;
    exports io.github.mightycode.mightylib.graphics.renderer._2D.light;
    exports io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect;
    exports io.github.mightycode.mightylib.graphics.renderer._2D.shape;
    exports io.github.mightycode.mightylib.graphics.renderer._2D.svg;
    exports io.github.mightycode.mightylib.graphics.renderer._3D;
    exports io.github.mightycode.mightylib.graphics.renderer._3D.heightMap;
    exports io.github.mightycode.mightylib.graphics.renderer._3D.shape;
    exports io.github.mightycode.mightylib.graphics.renderer._3D.terrain;
    exports io.github.mightycode.mightylib.graphics.renderer.utils;
    exports io.github.mightycode.mightylib.graphics.shader;
    exports io.github.mightycode.mightylib.graphics.surface;
    exports io.github.mightycode.mightylib.graphics.text;
    exports io.github.mightycode.mightylib.graphics.utils;
    exports io.github.mightycode.mightylib.integrations.discord;
    exports io.github.mightycode.mightylib.integrations.links;
    exports io.github.mightycode.mightylib.inputs;
    exports io.github.mightycode.mightylib.inputs.inputType;
    exports io.github.mightycode.mightylib.inputs.text;
    exports io.github.mightycode.mightylib.main;
    exports io.github.mightycode.mightylib.main.monitors;
    exports io.github.mightycode.mightylib.main.utils;
    exports io.github.mightycode.mightylib.network;
    exports io.github.mightycode.mightylib.options;
    exports io.github.mightycode.mightylib.physics;
    exports io.github.mightycode.mightylib.physics.arcade;
    exports io.github.mightycode.mightylib.physics.collision;
    exports io.github.mightycode.mightylib.physics.cutout;
    exports io.github.mightycode.mightylib.physics.route;
    exports io.github.mightycode.mightylib.physics.tweenings;
    exports io.github.mightycode.mightylib.physics.tweenings.type;
    exports io.github.mightycode.mightylib.random;
    exports io.github.mightycode.mightylib.registry;
    exports io.github.mightycode.mightylib.replay;
    exports io.github.mightycode.mightylib.resources;
    exports io.github.mightycode.mightylib.resources.animation;
    exports io.github.mightycode.mightylib.resources.animation.aseprite;
    exports io.github.mightycode.mightylib.resources.cubemap;
    exports io.github.mightycode.mightylib.resources.config;
    exports io.github.mightycode.mightylib.resources.data;
    exports io.github.mightycode.mightylib.resources.map;
    exports io.github.mightycode.mightylib.resources.map.tiled;
    exports io.github.mightycode.mightylib.resources.models;
    exports io.github.mightycode.mightylib.resources.particles;
    exports io.github.mightycode.mightylib.resources.screeneffect;
    exports io.github.mightycode.mightylib.resources.script;
    exports io.github.mightycode.mightylib.resources.sound;
    exports io.github.mightycode.mightylib.resources.sound.decoder;
    exports io.github.mightycode.mightylib.resources.source;
    exports io.github.mightycode.mightylib.resources.svg;
    exports io.github.mightycode.mightylib.resources.texture;
    exports io.github.mightycode.mightylib.saves;
    exports io.github.mightycode.mightylib.scenes;
    exports io.github.mightycode.mightylib.scenes.camera;
    exports io.github.mightycode.mightylib.scenes.camera.cameraComponents;
    exports io.github.mightycode.mightylib.scenes.screen;
    exports io.github.mightycode.mightylib.scenes.transition;
    exports io.github.mightycode.mightylib.scheduling;
    exports io.github.mightycode.mightylib.scripting;
    exports io.github.mightycode.mightylib.services;
    exports io.github.mightycode.mightylib.sounds;
    exports io.github.mightycode.mightylib.tweaks;
    exports io.github.mightycode.mightylib.utils;
    exports io.github.mightycode.mightylib.utils.enginecommand;
    exports io.github.mightycode.mightylib.utils.enginecommand.syntax;
    exports io.github.mightycode.mightylib.utils.json;
    exports io.github.mightycode.mightylib.utils.math;
    exports io.github.mightycode.mightylib.utils.math.color;
    exports io.github.mightycode.mightylib.utils.math.geometry;
    exports io.github.mightycode.mightylib.utils.valueDebug;
}
