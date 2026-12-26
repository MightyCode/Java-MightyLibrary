package io.github.mightycode.mightylibdemo.main;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.GaugeRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.TemplateSceneLoading;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.color.ColorList;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.scenes.DemoScenes;
import org.joml.Vector2f;
import org.joml.Vector2i;

/**
 * The loading screen of the demo: the progress of the data the loading brings, counted and as a bar; Escape goes back
 * to the menu.
 */
public final class DemoLoadingScene extends TemplateSceneLoading {
    private Text text;
    private GaugeRenderer bar;
    // Data already loaded when this screen appears: only what this loading adds is counted
    private int doneAtStart = -1;

    @Override
    public void launch(String[] args) {
        Vector2i windowSize = context().getWindow().getInfo().getSizeCopy();

        text = new Text();
        text.setAlignment(ETextAlignment.Center)
                .setColor(ColorList.White())
                .setReference(EDirection.None)
                .setPosition(new Vector2f(windowSize.x * 0.5f, windowSize.y * 0.1f))
                .setFontSize(40)
                .setText("LOADING");

        addDisplayable(text);

        bar = new GaugeRenderer(EngineResources.COLOR_SHAPE_2D);
        bar.setReferenceDirection(EDirection.Up)
                .setPosition(windowSize.x * 0.5f, windowSize.y * 0.1f + 40)
                .setSizePix(windowSize.x * 0.4f, 12)
                .setColors(ColorList.White(), new Color4f(1f, 1f, 1f, 0.2f));

        addDisplayable(bar);
    }

    @Override
    public void update() {
        super.update();

        // x / n of the data this loading brings (n grows when a data read adds dependencies)
        int[] progress = resources().wantedProgress();
        if (doneAtStart < 0) {
            doneAtStart = progress[0];
        }

        int total = progress[1] - doneAtStart;
        int done = progress[0] - doneAtStart;
        if (total > 0 && text != null) {
            text.setText("LOADING " + Math.max(0, done) + " / " + total);
            bar.setValue(done / (float) total);
        }

        // The scene being loaded is left (unloaded or released) when the menu is set
        if (context().getInputManager().inputPressed(ActionId.ESCAPE))
            DemoScenes.OpenMenu(sceneManager());
    }

    @Override
    public void display() {
        super.setVirtualScene();
        clear();
        super.display();

        setClearColor(0.2f, 0.2f, 0.2f, 1.0f);

        super.setAndDisplayRealScene();
    }
}
