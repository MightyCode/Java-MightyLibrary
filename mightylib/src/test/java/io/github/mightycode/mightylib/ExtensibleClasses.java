package io.github.mightycode.mightylib;

import java.util.List;

/**
 * The classes of mightylib chosen to be inherited by the projects (docs/architecture/api-publique.md): their
 * hooks are documented, they have no protected field (ExtensionFieldsTest). Every other public concrete class is
 * final. The only list of them, shared by the guard tests.
 */
final class ExtensibleClasses {
    static final List<String> NAMES = List.of(
            // Scenes and views
            "io.github.mightycode.mightylib.scenes.Scene",
            "io.github.mightycode.mightylib.main.WindowView",
            "io.github.mightycode.mightylib.scenes.TemplateSceneLoading",
            "io.github.mightycode.mightylib.scenes.screen.Screen",
            "io.github.mightycode.mightylib.scenes.screen.RollingScreen",
            // Rendering
            "io.github.mightycode.mightylib.graphics.renderer.Mesh",
            "io.github.mightycode.mightylib.graphics.renderer.Renderer",
            "io.github.mightycode.mightylib.graphics.renderer.MeshRenderer",
            "io.github.mightycode.mightylib.graphics.renderer._2D.shape.Shape2DRenderer",
            "io.github.mightycode.mightylib.graphics.renderer._2D.shape.VectorShape2DRenderer",
            "io.github.mightycode.mightylib.graphics.renderer._2D.light.Light2D",
            "io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffect2D",
            // Resources
            "io.github.mightycode.mightylib.resources.DataType",
            "io.github.mightycode.mightylib.resources.SingleSourceDataType",
            "io.github.mightycode.mightylib.resources.MultiSourceDataType",
            "io.github.mightycode.mightylib.resources.ResourceLoader",
            "io.github.mightycode.mightylib.resources.texture.TextureData",
            "io.github.mightycode.mightylib.graphics.GLElement",
            "io.github.mightycode.mightylib.resources.texture.Texture",
            // Commands and GUI
            "io.github.mightycode.mightylib.utils.enginecommand.BaseCommand",
            "io.github.mightycode.mightylib.graphics.gui.GUI",
            // Open to the projects, EXPERIMENTAL
            "io.github.mightycode.mightylib.physics.tweenings.Tweening",
            "io.github.mightycode.mightylib.entities.Entity",
            "io.github.mightycode.mightylib.entities.EntityComponent",
            "io.github.mightycode.mightylib.entities.combat.Hitbox",
            "io.github.mightycode.mightylib.entities.combat.Hurtbox",
            // Sound
            "io.github.mightycode.mightylib.sounds.ForwardingSoundService"
    );

    /*
     * Public concrete classes left open because the library (or its tests) extends them, without being a hook
     * contract for the projects: not in NAMES, their protected members are not documented hooks.
     */
    static final List<String> EXTENDED_BY_THE_LIBRARY = List.of(
            // FallbackShader, FallbackShaderData, FallbackCubeMapData, FallbackModel: the fallback of each type
            "io.github.mightycode.mightylib.graphics.shader.Shader",
            "io.github.mightycode.mightylib.graphics.shader.ShaderData",
            "io.github.mightycode.mightylib.resources.cubemap.CubeMapData",
            "io.github.mightycode.mightylib.resources.models.Model",
            // CommandSyntaxException; an exception stays open like the ones of the JDK
            "io.github.mightycode.mightylib.utils.enginecommand.CommandException",
            // The fake mice of the tests (no-window constructor)
            "io.github.mightycode.mightylib.inputs.MouseManager",
            // FallbackAnimationSetData, FallbackSoundData, BatchResources
            "io.github.mightycode.mightylib.resources.animation.AnimationSetData",
            "io.github.mightycode.mightylib.resources.sound.SoundData",
            "io.github.mightycode.mightylib.resources.data.JSONFile",
            // VirtualSceneRenderer
            "io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer",
            // ConsoleView
            "io.github.mightycode.mightylib.scenes.camera.Camera2D",
            // The lights and PhongMaterial (3D)
            "io.github.mightycode.mightylib.graphics.lighting.materials.BasicPhongMaterial",
            // NodeIntersection, NodeSubIntersection
            "io.github.mightycode.mightylib.algorithms.graph.NodeContainer",
            // Base of Scene, WindowView, Renderer, DataType, Camera, Collision2D (their id)
            "io.github.mightycode.mightylib.utils.math.UUID"
    );

    private ExtensibleClasses() {}
}
