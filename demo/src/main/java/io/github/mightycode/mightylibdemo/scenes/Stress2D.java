package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.ButtonStyle;
import io.github.mightycode.mightylib.graphics.gui.SVGDrawable;
import io.github.mightycode.mightylib.graphics.renderer.Material;
import io.github.mightycode.mightylib.graphics.renderer.Renderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.Animation2DRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawSortKeys;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.EBatch2DMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.ArcRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.CircleRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EStrokeAlignment;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EStrokeUnit;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EllipseRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.GridRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RegularPolygonRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RoundedRectangleRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.Shape2DRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.TriangleRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.VectorShape2DRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.ESVGDrawMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.SVGRenderer;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.resources.animation.Animation;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.animation.Animator;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoCamera;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.scenes.stress.CullingWorld;
import io.github.mightycode.mightylibdemo.scenes.stress.ParticleLoad;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.joml.Vector4f;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.lwjgl.glfw.GLFW.*;

/**
 * Measure of the 2D drawing, one load at a time: N rectangles, three textured ones (regions of one tile set, like an
 * atlas) for one colored one, of several sizes and turning; or, after F, N vector shapes of the engine mixed (rounded
 * rectangle, circle, ellipse, triangle, arc, regular polygon, grid: another kind at each draw, in the order of the
 * calls), of random colors, a third of them with a stroke (widths, alignments and units varied), without texture; or,
 * after F again, N objects mixed like in a game, by 16: 8 animated slimes (start frame from the seed, flipped one in
 * two, scale 1 to 2), 4 rectangles of tiles, 3 vector shapes (the last one with a stroke) and a short text that does
 * not turn, the slimes and the tiles read in one atlas (tools/generate_stress_atlas.py); or, after F again, N SVG
 * files of the demo mixed (coin, heart, button, gear, outline: another file at each draw), of random sizes, turning,
 * the hearts tinted one in two by their currentColor, each file one draw of every vertex of its geometry (T draws them
 * through their images in textures instead: one call per page of the atlas; R trims the dashed ring of one coin in ten
 * and turns the trim: their geometry built again at each frame; N draws the animated files of the demo instead,
 * spinner, pulse, dots and orbit, their SMIL animations played by each renderer); or, after F
 * again, the world of the view culling (CullingWorld: five screens by four of every batched renderer, a fixed
 * population, K and J do nothing); or, after F again, N buttons of one SVG style (gui-button in texture, nine-slice) at
 * random places, three widths, one in four disabled, one in five hovered by a group that moves four times a second
 * (svg-buttons); or, after F again, about N particles alive, born and ended at the same rate (ParticleLoad).
 * K doubles N, J halves it, M changes the mode of the 2D batch (off, orphan, ring,
 * instanced), O sorts the draws by state (DrawSortKeys.layerThenState: the draws of the same state together). In
 * every mode: C turns the view culling of the engine on or off, I reduces its test zone by 200 pixels (what is closer
 * to the edges disappears: nothing may disappear farther), B draws the box of each tested draw (green drawn, red
 * culled), G freezes the boxes of the views (move the camera to see what the frozen box would cull), Q and E (by
 * position) turn the camera. The camera is the free camera of the demo; the counters stay on the screen, those of the
 * command stats (renderCpuMs: CPU time of the display of the windows, without the buffer swap). At the unload, the
 * mode of the batch and the view culling are set back as they were at the launch, and the tools of the culling the keys
 * turned on (test zone reduced, boxes, frozen boxes) are turned off.
 * Check: python tools/scenario.py "scene Stress2D" wait-loaded "input key F" "input key F" "input key F" "input key F"
 * "input key B" "?stats drawCallsPerFrame"
 */
public class Stress2D extends Scene {
    private static final int START_COUNT = 1000;
    private static final int MAX_COUNT = 1 << 17;
    // Tiles per side of the tile set used as an atlas
    private static final int TILES = 8;

    // Kinds of vector shapes of the shapes mode
    private static final int SHAPE_KINDS = 7;
    private static final long SEED = 42;

    // What F cycles through
    private static final int RECTANGLES = 0;
    private static final int SHAPES = 1;
    private static final int MIX = 2;
    private static final int SVG = 3;
    private static final int CULLING = 4;
    // Buttons of one SVG style, their states mixed, the hover moving (a GUI of many buttons)
    private static final int SVG_BUTTONS = 5;
    // Particles born and ended at the same rate (ParticleLoad)
    private static final int PARTICLES = 6;
    // New modes last: the modes reached by a number of F (tools/stress.py, Stress2DGLTest) stay where they were
    private static final String[] MODE_NAMES = {"rectangles", "shapes", "mix", "svg", "culling", "svg-buttons",
            "particles"};
    // The widths of the buttons, their height
    private static final float[] BUTTON_WIDTHS = {64, 96, 128};
    private static final float BUTTON_HEIGHT = 28;
    // The test zone of the culling reduced by I, in pixels
    private static final int INSET = 200;
    // The SVG files of the svg mode (assets/demo/svg), in the order of the calls
    private static final String[] SVG_FILES = {"coin", "heart", "button", "gear", "outline"};
    // The animated ones (N): each renderer plays the animations of its file
    private static final String[] SVG_ANIMATED_FILES = {"smil-spinner", "smil-pulse", "smil-dots", "smil-orbit"};
    // Those that animate their geometry (N again): rebuilt at each frame by each renderer
    private static final String[] SVG_GEOMETRY_FILES = {"smil-bounce", "smil-rings", "smil-dashes"};
    // Pattern of the mix, by index % MIX_PATTERN: slimes, then tiles, then shapes (the last with a stroke), then a text
    private static final int MIX_PATTERN = 16;
    private static final int MIX_TILES = 8;
    private static final int MIX_SHAPES = 12;
    private static final int MIX_STROKED_SHAPE = 14;
    private static final int MIX_TEXT = 15;
    // The tile set is the top of the atlas (tools/generate_stress_atlas.py)
    private static final String ATLAS = "stressAtlas";
    private static final String TILESET = "tileset";

    // The mode svg-buttons: its buttons and their style (gui-button, in texture), made when it starts
    private final List<Button> buttons = new ArrayList<>();
    private ButtonStyle buttonStyle;
    private final List<Renderer> renderers = new ArrayList<>();
    // The SVG files drawn through their images in textures (T)
    private boolean svgTexture;
    // The animated SVG files instead of the still ones (N, svg mode)
    private boolean animatedFiles;
    // Among the animated files, those that animate their geometry (N a second time)
    private boolean geometryFiles;
    // Turning speed of each renderer, 0 for the texts
    private final List<Float> speeds = new ArrayList<>();
    // The slimes of the mix, in the order of the renderers, updated each frame
    private final List<Animation2DRenderer> animations = new ArrayList<>();
    // Same seed at each launch: the same picture for the same N
    private final Random random = new Random(SEED);
    private Vector2i area;
    private int mode = RECTANGLES;
    // N while the culling mode shows its world instead
    private int renderedCount;

    private Material spriteMaterial;
    private Material colorMaterial;
    private Material atlasMaterial;
    // Sizes in pixels of the atlas and of the tile set at its top, read at the launch
    private int atlasWidth;
    private int atlasHeight;
    private int tilesetWidth;
    private int tilesetHeight;

    // The world of the culling mode, null in the other modes
    private CullingWorld world;
    // Where the camera was at the launch: back there when the culling mode is left
    private Vector2f launchCameraPosition;
    // The load of the mode particles, null in the other modes
    private ParticleLoad particles;
    private float cameraRotation;

    // What the scene changes in the engine, set back at the unload as it was at the launch (the sort key is the one
    // of the batch of the scene, which goes with it)
    private EBatch2DMode launchBatchMode;
    private boolean launchViewCulling;
    // The tools of the culling the keys turned on (batch cull), turned off at the unload
    private boolean inset;
    private boolean boxes;
    private boolean frozen;

    // Grey rounded rectangle under the counters, to read them over the moving shapes
    private RoundedRectangleRenderer textBackground;
    private Text counters;
    private float counterTimer;
    private float time;
    // The ring of one coin in ten trimmed and turning (R, svg mode): built again at each frame
    private boolean animatedTrim;

    // The atlas of the mix (tile set and frames of the slime, tools/generate_stress_atlas.py) and its animation
    @Override
    protected String[] getInvolvedBatch() {
        // The world of the culling mode: the slime and the tile map
        // The button of the mode svg-buttons: gui
        return new String[]{"stress", "svg", "anim", "map-assets", "gui"};
    }

    private DemoHelp demoHelp;

    @Override
    public void launch(String[] args) {
        DemoCamera.free(this);
        demoHelp = DemoHelp.of(this);
        demoHelp.keys("ESCAPE goes back to the menu (the batch and the culling as they were)",
                        demoHelp.key(GLFW_KEY_F) + " changes the load: rectangles, the seven vector shapes, a mix "
                                + "like in a game, SVG files, the world of the culling, SVG buttons, particles",
                        demoHelp.key(GLFW_KEY_K) + " doubles N, " + demoHelp.key(GLFW_KEY_J)
                                + " halves it (not in the world of the culling)",
                        demoHelp.key(GLFW_KEY_M) + " changes the mode of the 2D batch, " + demoHelp.key(GLFW_KEY_O)
                                + " sorts the draws by state",
                        demoHelp.key(GLFW_KEY_C) + " turns the view culling off and on, " + demoHelp.key(GLFW_KEY_I)
                                + " reduces its test zone by " + INSET + " pixels",
                        demoHelp.key(GLFW_KEY_B) + " draws the box of each draw, " + demoHelp.key(GLFW_KEY_G)
                                + " freezes the boxes of the views",
                        demoHelp.key(GLFW_KEY_T) + " draws the SVG files in texture or in vector",
                        demoHelp.key(GLFW_KEY_R) + " trims the ring of one coin in ten and turns it (SVG files)",
                        demoHelp.key(GLFW_KEY_N) + " draws the animated SVG files of the demo (SMIL), those "
                                + "that animate their geometry, or the still ones",
                        demoHelp.key(GLFW_KEY_Q) + " and " + demoHelp.key(GLFW_KEY_E) + " turn the camera")
                .commands("stats",
                        "batch",
                        "batch cull");
        launchBatchMode = engine().batch2DMode();
        launchViewCulling = engine().isViewCulling2D();

        setClearColor(30, 30, 40, 1f);
        area = context().getWindow().getInfo().getVirtualSizeCopy();
        Camera2D hud = screenCamera2D();
        launchCameraPosition = camera2D().getCamPosCopy();

        spriteMaterial = new Material("texture2D").setMainTexture(TILESET);
        colorMaterial = new Material("colorShape2D");
        atlasMaterial = new Material("texture2D").setMainTexture(ATLAS);
        TextureData atlas = resources().getResource(TextureData.class, ATLAS);
        TextureData tileset = resources().getResource(TextureData.class, TILESET);
        atlasWidth = atlas.getWidth();
        atlasHeight = atlas.getHeight();
        tilesetWidth = tileset.getWidth();
        tilesetHeight = tileset.getHeight();
        // Kept by the scene: N may drop every renderer of one of them, then grow again
        spriteMaterial.retain();
        colorMaterial.retain();
        atlasMaterial.retain();
        resize(START_COUNT);

        counters = new Text();
        counters.setReferenceCamera(hud);
        counters.setFontSize(18).setReference(EDirection.LeftUp).setPosition(new Vector2f(10, 10));

        textBackground = new RoundedRectangleRenderer();
        textBackground.setCornerRadius(8f);
        textBackground.setColorMode(new Color4f(0.25f, 0.25f, 0.27f, 0.88f));
        textBackground.setPosition(new Vector2f(4, 4));
        textBackground.setReferenceCamera(hud);
        fitBackground();
    }

    private void resize(int count) {
        if (mode == SVG_BUTTONS) {
            resizeButtons(count);
            return;
        }
        if (mode == PARTICLES) {
            if (particles != null)
                particles.unload();
            particles = count == 0 ? null : new ParticleLoad(count, area.x, area.y, SEED);
            return;
        }
        while (renderers.size() > count) {
            Renderer removed = renderers.remove(renderers.size() - 1);
            if (removed instanceof Animation2DRenderer)
                animations.remove(animations.size() - 1);
            removed.unload();
            speeds.remove(speeds.size() - 1);
        }

        while (renderers.size() < count)
            renderers.add(create(renderers.size()));
    }

    // Buttons of the style at random places, a width of three, one in four disabled
    private void resizeButtons(int count) {
        if (buttonStyle == null)
            buttonStyle = new ButtonStyle().setBackground(new SVGDrawable("gui-button"));
        while (buttons.size() > count)
            buttons.remove(buttons.size() - 1).unload();
        while (buttons.size() < count) {
            Button button = new Button(context(), buttonStyle);
            float width = BUTTON_WIDTHS[random.nextInt(BUTTON_WIDTHS.length)];
            button.setPosition(random.nextFloat() * (area.x - width), random.nextFloat() * (area.y - BUTTON_HEIGHT))
                    .setSize(width, BUTTON_HEIGHT);
            button.setEnabled(buttons.size() % 4 != 3);
            buttons.add(button);
        }
    }

    // One button in five hovered, the group moving four times a second; pressed by a held click
    private void updateButtons() {
        int phase = (int) (time * 4f);
        IInputManager input = context().getInputManager();
        for (int i = 0; i < buttons.size(); ++i) {
            Button button = buttons.get(i);
            button.forceSelect((i + phase) % 5 == 0);
            button.update(input, ActionId.LEFT_CLICK);
        }
    }

    // The same picture for the same N in each mode: the renderers made again from the seed. The world of the culling
    // replaces them, N kept for the next mode
    private void nextMode() {
        int count = mode == CULLING ? renderedCount : objectCount();
        resize(0);
        if (buttonStyle != null) {
            buttonStyle.unload();
            buttonStyle = null;
        }
        animatedTrim = false;
        animatedFiles = false;
        geometryFiles = false;
        if (mode == CULLING) {
            world.unload();
            world = null;
            camera2D().setPos(launchCameraPosition);
        }

        mode = (mode + 1) % MODE_NAMES.length;
        if (mode == CULLING) {
            renderedCount = count;
            world = new CullingWorld();
            world.launch(engine().resources(), context().getWindow().getInfo().getVirtualSizeCopy());
            Vector2f center = world.center();
            camera2D().setPos(new Vector2f(center.x - area.x / 2f, center.y - area.y / 2f));
            return;
        }
        random.setSeed(SEED);
        resize(count);
    }

    private Renderer create(int index) {
        switch (mode) {
            case SHAPES:
                return createShape(index % SHAPE_KINDS, index % 3 == 0);
            case MIX:
                return createMixed(index);
            case SVG:
                return createSVG(index);
            case RECTANGLES:
            default:
                return createRectangle(index);
        }
    }

    // The object of this place of the pattern of the mix
    private Renderer createMixed(int index) {
        int place = index % MIX_PATTERN;
        if (place < MIX_TILES)
            return createSlime(place);
        if (place < MIX_SHAPES)
            return createTile();
        if (place < MIX_TEXT) {
            // The shapes of the mix in the order of their creation, their kind turning like in the shapes mode
            int shape = index / MIX_PATTERN * (MIX_TEXT - MIX_SHAPES) + place - MIX_SHAPES;
            return createShape(shape % SHAPE_KINDS, place == MIX_STROKED_SHAPE);
        }
        return createText(index);
    }

    private Animation2DRenderer createSlime(int place) {
        Animator animator = new Animator(resources().getResource(AnimationSetData.class, "stressSlime"));
        Animation played = animator.getCurrentAnimation();
        played.setFrame(random.nextInt(played.clipPlayed().frameCount()));

        Animation2DRenderer slime = new Animation2DRenderer("texture2D");
        slime.init(animator);
        slime.setHorizontalFlip(place % 2 != 0);
        slime.setScale(new Vector2f(1 + random.nextFloat()));
        slime.setPosition(new Vector2f(random.nextFloat() * area.x, random.nextFloat() * area.y));
        speeds.add((random.nextFloat() - 0.5f) * 4f);
        animations.add(slime);
        return slime;
    }

    // A tile of the tile set at the top of the atlas, its coordinates in pixels of the atlas
    private RectangleRenderer createTile() {
        RectangleRenderer tile = new RectangleRenderer(atlasMaterial);
        int tileWidth = tilesetWidth / TILES, tileHeight = tilesetHeight / TILES;
        float x = random.nextInt(TILES) * tileWidth / (float) atlasWidth;
        float y = random.nextInt(TILES) * tileHeight / (float) atlasHeight;
        tile.setTexturePosition(new Vector4f(x, y, x + tileWidth / (float) atlasWidth,
                y + tileHeight / (float) atlasHeight));
        place(tile, 8 + random.nextFloat() * 40);
        return tile;
    }

    // About eight characters, in two sizes, not turning
    private Text createText(int index) {
        Text text = new Text();
        text.setFontSize(index / MIX_PATTERN % 2 == 0 ? 12 : 20).setReference(EDirection.None)
                .setPosition(new Vector2f(random.nextFloat() * area.x, random.nextFloat() * area.y));
        text.setText("slime " + index / MIX_PATTERN % 100);
        speeds.add(0f);
        return text;
    }

    private Shape2DRenderer createShape(int kind, boolean stroke) {
        float size = 8 + random.nextFloat() * 40;
        VectorShape2DRenderer shape;
        switch (kind) {
            case 0:
                shape = new RoundedRectangleRenderer().setCornerRadius(size * 0.2f);
                break;
            case 1:
                shape = new CircleRenderer();
                break;
            case 2:
                shape = new EllipseRenderer();
                break;
            case 3:
                shape = new TriangleRenderer();
                break;
            case 4:
                shape = new ArcRenderer().setInnerRatio(0.4f)
                        .setAngles(random.nextFloat() * 6.28f, 1.5f + random.nextFloat() * 4f);
                break;
            case 5:
                shape = new RegularPolygonRenderer(3 + random.nextInt(6));
                break;
            default:
                shape = new GridRenderer().setSpacing(size / 4, size / 4);
                break;
        }

        shape.setColorMode(randomColor());
        if (stroke) {
            EStrokeAlignment[] alignments = EStrokeAlignment.values();
            EStrokeUnit[] units = EStrokeUnit.values();
            shape.setStrokeWidth(1 + random.nextFloat() * 3)
                    .setStrokeAlignment(alignments[random.nextInt(alignments.length)])
                    .setStrokeUnit(units[random.nextInt(units.length)])
                    .setStrokeColor(randomColor());
        }

        place(shape, size);
        return shape;
    }

    // A file of the demo at a random size (its longest side 12 to 56 pixels), turning; a heart in two tinted
    private SVGRenderer createSVG(int index) {
        String[] files = geometryFiles ? SVG_GEOMETRY_FILES : animatedFiles ? SVG_ANIMATED_FILES : SVG_FILES;
        SVGRenderer svg = new SVGRenderer(files[index % files.length]);
        // The size of the document first, then the same proportions at the size drawn
        svg.prepare();
        float longest = 12 + random.nextFloat() * 44;
        float scale = longest / Math.max(svg.getWidth(), svg.getHeight());
        svg.setSize(svg.getWidth() * scale, svg.getHeight() * scale);
        svg.setReferenceDirection(EDirection.None);
        svg.setX(random.nextFloat() * area.x);
        svg.setY(random.nextFloat() * area.y);
        if (index % (2 * SVG_FILES.length) == 1)
            svg.setCurrentColor(randomColor());
        if (svgTexture)
            svg.setDrawMode(ESVGDrawMode.TEXTURE);
        svg.prepare();
        speeds.add((random.nextFloat() - 0.5f) * 4f);
        return svg;
    }

    private Color4f randomColor() {
        return new Color4f(random.nextFloat(), random.nextFloat(), random.nextFloat(), 1f);
    }

    private Shape2DRenderer createRectangle(int index) {
        RectangleRenderer rectangle;
        if (index % 4 == 3) {
            rectangle = new RectangleRenderer(colorMaterial);
            rectangle.setColorMode(new Color4f(random.nextFloat(), random.nextFloat(), random.nextFloat(), 1f));
        } else {
            rectangle = new RectangleRenderer(spriteMaterial);
            float x = random.nextInt(TILES) / (float) TILES;
            float y = random.nextInt(TILES) / (float) TILES;
            rectangle.setTexturePosition(new Vector4f(x, y, x + 1f / TILES, y + 1f / TILES));
        }

        place(rectangle, 8 + random.nextFloat() * 40);
        return rectangle;
    }

    // Size, place and turning speed, the same for the rectangles and the shapes
    private void place(Shape2DRenderer renderer, float size) {
        renderer.setSizePix(size, size * (0.5f + random.nextFloat()));
        renderer.setReferenceDirection(EDirection.None);
        renderer.setPosition(new Vector2f(random.nextFloat() * area.x, random.nextFloat() * area.y));
        speeds.add((random.nextFloat() - 0.5f) * 4f);
    }

    @Override
    public void update() {
        super.update();

        KeyboardManager keyboard = context().getKeyboardManager();
        if (keyboard.keyPressed(GLFW_KEY_ESCAPE)) {
            DemoScenes.OpenMenu(sceneManager());
            return;
        }

        // Page Up and Page Down are the keys of the zones of the demo (DemoZones); the world of the culling is fixed
        if (keyboard.keyPressed(GLFW_KEY_K) && mode != CULLING)
            resize(Math.min(MAX_COUNT, objectCount() * 2));
        if (keyboard.keyPressed(GLFW_KEY_J) && mode != CULLING)
            resize(Math.max(1, objectCount() / 2));
        if (keyboard.keyPressed(GLFW_KEY_F))
            nextMode();
        if (keyboard.keyPressed(GLFW_KEY_T)) {
            svgTexture = !svgTexture;
            for (Renderer renderer : renderers) {
                if (renderer instanceof SVGRenderer)
                    ((SVGRenderer) renderer).setDrawMode(svgTexture ? ESVGDrawMode.TEXTURE : ESVGDrawMode.VECTOR);
            }
        }
        if (keyboard.keyPressed(GLFW_KEY_O))
            setDrawSortKey(batch2D().getDrawSortKey() == null ? DrawSortKeys.layerThenState() : null);
        if (keyboard.keyPressed(GLFW_KEY_R) && mode == SVG && !animatedFiles)
            setAnimatedTrim(!animatedTrim);
        if (keyboard.keyPressed(GLFW_KEY_N) && mode == SVG) {
            setAnimatedTrim(false);
            // The still files, the animated ones, those that animate their geometry, the still ones again
            boolean wasAnimated = animatedFiles;
            animatedFiles = !geometryFiles;
            geometryFiles = wasAnimated && !geometryFiles;
            int count = renderers.size();
            resize(0);
            resize(count);
        }
        if (keyboard.keyPressed(GLFW_KEY_M)) {
            EBatch2DMode[] modes = EBatch2DMode.values();
            engine().setBatch2DMode(modes[(engine().batch2DMode().ordinal() + 1) % modes.length]);
        }
        updateCulling(keyboard);

        time += GameTime.DeltaTime();
        for (int i = 0; i < renderers.size(); ++i) {
            float speed = speeds.get(i);
            if (speed != 0f)
                renderers.get(i).setRotationZ(time * speed);
        }
        if (animatedTrim && mode == SVG)
            updateTrims();
        if (mode == SVG_BUTTONS)
            updateButtons();
        for (Animation2DRenderer animation : animations)
            animation.update();
        if (world != null)
            world.update();
        if (particles != null)
            particles.update();

        counterTimer -= GameTime.DeltaTime();
        if (counterTimer <= 0) {
            counterTimer = 0.5f;
            counters.setText(describeCounters());
            fitBackground();
        }
    }

    // The coins of one renderer in ten (the files in turn: the renderer 0 is a coin), the new ones included
    private void updateTrims() {
        float offset = time * 0.25f;
        for (int i = 0; i < renderers.size(); i += 10)
            ((SVGRenderer) renderers.get(i)).element("rim").setTrim(0f, 0.75f).setTrimOffset(offset);
    }

    private void setAnimatedTrim(boolean on) {
        animatedTrim = on;
        if (!on) {
            for (int i = 0; i < renderers.size(); i += 10)
                ((SVGRenderer) renderers.get(i)).element("rim").clearTrim();
        }
    }

    // The keys of the view culling and of the camera, in every mode
    private void updateCulling(KeyboardManager keyboard) {
        if (keyboard.keyPressed(GLFW_KEY_C))
            engine().setViewCulling2D(!engine().isViewCulling2D());
        if (keyboard.keyPressed(GLFW_KEY_I)) {
            inset = !inset;
            engine().commands().execute("batch cull inset " + (inset ? INSET : 0));
        }
        if (keyboard.keyPressed(GLFW_KEY_B)) {
            boxes = !boxes;
            engine().commands().execute("batch cull show " + (boxes ? "on" : "off"));
        }
        if (keyboard.keyPressed(GLFW_KEY_G)) {
            frozen = !frozen;
            engine().commands().execute("batch cull " + (frozen ? "freeze" : "unfreeze"));
        }

        // Set only when it turns: the measure of the other frames is not changed
        float turn = (keyboard.getKeyState(GLFW_KEY_E) ? 1f : 0f) - (keyboard.getKeyState(GLFW_KEY_Q) ? 1f : 0f);
        if (turn != 0f) {
            cameraRotation += turn * GameTime.DeltaTime();
            camera2D().setRotation(cameraRotation);
        }
    }

    // Around the counters, with a margin
    private void fitBackground() {
        float right = counters.leftUpPosition().x + counters.size().x;
        float bottom = counters.leftUpPosition().y + counters.size().y;
        textBackground.setSizePix(right + 8 - 4, bottom + 14 - 4);
    }

    private String describeCounters() {
        JSONObject stats = engine().stats().toJson();
        return MODE_NAMES[mode] + (mode == SVG && animatedFiles ? (geometryFiles ? " animated geometry ("
                : " animated (") + stats.getJSONObject("svgAnimations")
                .optDouble("evaluated") + " animations evaluated)" : "")
                + (mode == SVG && svgTexture || mode == SVG_BUTTONS ? " in texture" : "") + " " + objectCount()
                + "   mode " + engine().batch2DMode().optionName()
                + (batch2D().getDrawSortKey() == null ? "" : " sorted by state") + "   fps "
                + stats.optInt("fps") + "   frame " + stats.optDouble("frameMs") + " ms   render CPU "
                + stats.optDouble("renderCpuMs") + " ms"
                + "\ndraw calls " + stats.optDouble("drawCallsPerFrame") + " (batch "
                + stats.optDouble("batchFlushesPerFrame") + " for " + stats.optDouble("batchedDrawsPerFrame")
                + " draws, barriers " + stats.optDouble("batchBarriersPerFrame") + ")   program binds "
                + stats.optDouble("programBindsPerFrame") + "   texture binds " + stats.optDouble("textureBindsPerFrame")
                + "   uniforms " + stats.optDouble("uniformUploadsPerFrame")
                + "\nview culling " + (engine().isViewCulling2D() ? "on" : "off")
                + (inset ? " (zone -" + INSET + " px)" : "") + (boxes ? ", boxes" : "") + (frozen ? ", frozen" : "")
                + "   tested " + stats.optDouble("viewCullTestedPerFrame") + " culled "
                + stats.optDouble("viewCulledPerFrame") + " no box " + stats.optDouble("viewCullNoBoundsPerFrame")
                + (mode == SVG ? "\nSVG geometries of the renderers "
                + stats.getJSONObject("svgInstances").optInt("ranges") + ", built per frame "
                + stats.getJSONObject("svgInstances").optDouble("rebuilds") + " in "
                + stats.getJSONObject("svgInstances").optDouble("rebuildMs") + " ms" : "")
                + (mode == PARTICLES && particles != null ? "\nparticles alive " + particles.aliveCount()
                + ", simulation " + stats.getJSONObject("particles2D").optDouble("simulationMsPerFrame")
                + " ms per frame" : "");
    }

    // The N objects or the world of the culling, without the texts on the screen (Stress2DGLTest compares their
    // pictures)
    void displayObjects() {
        if (world != null)
            world.display();
        for (Renderer renderer : renderers)
            renderer.display();
        for (Button button : buttons)
            button.display();
        if (particles != null)
            particles.display();
    }

    // N, or the draws of the world of the culling
    int objectCount() {
        if (world != null)
            return world.drawCount();
        if (mode == PARTICLES)
            return particles == null ? 0 : particles.count();
        return mode == SVG_BUTTONS ? buttons.size() : renderers.size();
    }

    @Override
    public void display() {
        clear();
        displayObjects();

        textBackground.display();
        counters.display();

        super.display();
        demoHelp.display();
    }

    @Override
    public void unload() {
        super.unload();

        // Set back as it was at the launch: the next scenes are drawn as without this one
        if (launchBatchMode != null) {
            if (engine().batch2DMode() != launchBatchMode)
                engine().setBatch2DMode(launchBatchMode);
            engine().setViewCulling2D(launchViewCulling);
        }
        if (inset)
            engine().commands().execute("batch cull inset 0");
        if (boxes)
            engine().commands().execute("batch cull show off");
        if (frozen)
            engine().commands().execute("batch cull unfreeze");

        if (world != null) {
            world.unload();
            world = null;
        }
        if (particles != null) {
            particles.unload();
            particles = null;
        }
        for (Renderer renderer : renderers)
            renderer.unload();
        renderers.clear();
        for (Button button : buttons)
            button.unload();
        buttons.clear();
        if (buttonStyle != null) {
            buttonStyle.unload();
            buttonStyle = null;
        }
        speeds.clear();
        animations.clear();
        if (textBackground != null)
            textBackground.unload();
        if (counters != null)
            counters.unload();
        // Freed now: their renderers are gone
        if (spriteMaterial != null)
            spriteMaterial.release();
        if (colorMaterial != null)
            colorMaterial.release();
        if (atlasMaterial != null)
            atlasMaterial.release();
    }
}
