package io.github.mightycode.mightylibdemo.scenes.gui;

import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.gui.TextureDrawable;
import io.github.mightycode.mightylib.scenes.screen.Screen;
import io.github.mightycode.mightylib.utils.math.color.Color4f;

// A picture the scene never loads: the screen holds its batch from its opening to its closing
final class PictureScreen extends Screen {
    private static final String BATCH = "guiscreen", TEXTURE = "container2";
    private static final float SIZE = 360;

    private TextureDrawable picture;

    PictureScreen() {
        setVeil(new Color4f(0, 0, 0, 0.6f), 0.2f);
    }

    @Override
    protected String[] getInvolvedBatch() { return new String[]{BATCH}; }

    @Override
    protected void launch() { picture = new TextureDrawable(TEXTURE); }

    @Override
    protected void display() {
        picture.draw(screenCamera2D(), (screenCamera2D().getViewWidth() - SIZE) * 0.5f,
                (screenCamera2D().getViewHeight() - SIZE) * 0.5f, SIZE, SIZE, EGUIState.NORMAL);
    }

    @Override
    protected void unload() { picture.unload(); }
}
