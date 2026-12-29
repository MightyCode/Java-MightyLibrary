package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.algorithms.wavefunctioncollapse.WaveFunctionCollapseGrid;
import io.github.mightycode.mightylib.graphics.game.LayersTileMapRenderer;
import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.map.TileLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapInstance;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.resources.map.TileSet;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.cameraComponents.DebugInfoCamera2D;
import io.github.mightycode.mightylib.algorithms.wavefunctioncollapse.WaveCollapseRules;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoCamera;
import io.github.mightycode.mightylibdemo.main.DemoPlugin;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.joml.Vector3f;

public class WaveFunctionCollapse2D extends Scene {
    private static final double SECONDS_PER_STEP = 0.33;

    private TileMap map;
    private LayersTileMapRenderer mapRenderer;
    private WaveFunctionCollapseGrid waveFunctionCollapseGrid;
    private boolean immediateConstruction;


    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{
                "map-assets", "wavecollapse"
        };
    }

    @Override
    public void launch(String[] args) {
        /// SCENE INFORMATION ///

        Camera2D hudCamera = screenCamera2D();

        setClearColor(52, 189, 235, 1f);
        //setClearColor(0, 0, 0, 1f);

        /// RENDERERS ///

        Vector2i mapSize = new Vector2i(100, 100);

        mapRenderer = new LayersTileMapRenderer("texture2D", true);

        WaveCollapseRules rule = resources().getResource(WaveCollapseRules.class, "waveCollapseTest");

        map = new TileMap(DataType.TYPE_SET_UP.IMMEDIATELY_IN_CURRENT_CONTEXT, "waveCollapseTest", "none");
        map.addTileset(resources().getResource(TileSet.class, rule.getRecommendedTileset()), 0);
        map.addDependency(rule);
        map.setInformation(mapSize, new TileLayer[]{emptyLayer(mapSize)}, null, null);
        map.setPreloaded();
        resources().addPreLoadedResource(map);

        TileMapInstance tiles = new TileMapInstance(map);
        waveFunctionCollapseGrid = new WaveFunctionCollapseGrid(rule, tiles, engine().random().game());
        waveFunctionCollapseGrid.waveFunctionAlgorithmStep(1);
        Logger.Debug(DemoPlugin.CATEGORY, "WaveFunctionCollapse2D: atlas loaded " + map.tileSetAtlas().getTextureAtlas().isLoaded());
        mapRenderer.setTileMap(tiles);

        DemoCamera.free(this);

        addUpdatableAndDisplayable(
                new DebugInfoCamera2D(hudCamera).init(camera2D(), new Vector2f(5, 5))
                        .addInfo("position").addInfo("rotation").addInfo("zoom")
        );

        immediateConstruction = false;
        scheduler().every(SECONDS_PER_STEP, this::step).named("wave-step");
    }

    // A new layer is filled with the tile 0
    private static TileLayer emptyLayer(Vector2i size) {
        TileLayer layer = new TileLayer(size);
        for (int y = 0; y < size.y; ++y) {
            for (int x = 0; x < size.x; ++x)
                layer.setTileType(x, y, -1);
        }
        return layer;
    }

    private void step() {
        if (!immediateConstruction && !waveFunctionCollapseGrid.isFinished())
            waveFunctionCollapseGrid.waveFunctionAlgorithmStep(1);
    }


    @Override
    public void update() {
        super.update();

        if (context().getInputManager().inputPressed(ActionId.ESCAPE))
            DemoScenes.OpenMenu(sceneManager());

        IInputManager inputManager = context().getInputManager();

        if (inputManager.inputPressed(ActionId.TAB)){
            waveFunctionCollapseGrid.reset();
        }

        if (inputManager.inputPressed(ActionId.ENTER))
            immediateConstruction = !immediateConstruction;

        if (immediateConstruction && !waveFunctionCollapseGrid.isFinished())
            waveFunctionCollapseGrid.waveFunctionAlgorithm();

        mapRenderer.update();

        //mapRenderer.getBackTileMapRenderer().setScale(new Vector3f(4f, 4f, 1f));
    }


    @Override
    public void display() {
        super.setVirtualScene();
        clear();

        mapRenderer.display();

        if (mapRenderer.containsCategory("Foreground"))
            mapRenderer.getTileMapRenderer("Foreground").setPosition(new Vector3f(0, 0, 0));

        mapRenderer.getTileMapRenderer(TileLayer.DEFAULT_CATEGORY_NAME).setPosition(new Vector3f(0, 0, 0));

        super.display();

        super.setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();

        mapRenderer.unload();
        resources().deleteResource(map);
    }
}
