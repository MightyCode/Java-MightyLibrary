package io.github.mightycode.mightylib.achievements;

import io.github.mightycode.mightylib.graphics.color.ERenderColorSpace;
import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.gui.IGUIDrawable;
import io.github.mightycode.mightylib.graphics.gui.TextureDrawable;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.BatchAccess;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.Batches2D;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.IView;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.resources.internal.ResourcesAccess;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.Camera3D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;
import org.joml.Vector2i;

// The GL objects of the notices of the achievements, over the main window in its virtual size. Created with the first
// notice, main thread, the window bound
final class NoticePanel {
    static final Class<TextureData> ICON_TYPE = TextureData.class;

    // Font size by default: the virtual height divided by this
    private static final float LINES_PER_SCREEN = 30;
    // Of the font size: inside the panel, and around it
    private static final float PADDING = 0.7f, MARGIN = 0.8f;
    // Of the virtual width: a longer label goes to the next line
    private static final float LONGEST_TEXT = 0.4f;
    private static final float TITLE_OPACITY = 0.65f;

    private final Engine engine;
    // The owner of the icon in the resources
    private final String owner;
    private final OverlayView view;
    private final IGUIDrawable background;
    private final Text titleText, labelText;
    // Null until the icon of the notice is ready
    private TextureDrawable icon;
    private final Vector2f place = new Vector2f();
    // The virtual size of the last draw: a scene may change it during a notice
    private final Vector2i drawnSize = new Vector2i();

    NoticePanel(Engine engine, IGUIDrawable background, Color4f textColor, String fontName, String owner) {
        this.engine = engine;
        this.background = background;
        this.owner = owner;
        view = new OverlayView(engine, engine.contexts().requireMainWindow());
        try (Views.Scope ignored = Views.enter(view)) {
            Color4f faint = textColor.copy();
            faint.setA(faint.getA() * TITLE_OPACITY);
            titleText = text(fontName, faint);
            labelText = text(fontName, textColor);
        }
    }

    private Text text(String fontName, Color4f color) {
        Text text = new Text();
        text.setReferenceCamera(view.camera);
        if (fontName != null)
            text.setFont(fontName);
        return text.setColor(color).setReference(EDirection.LeftUp);
    }

    // iconName: held by the owner, null for none
    void display(String title, String label, String iconName, EDirection corner, float fontSize) {
        Vector2i screen = view.window.getWindow().getInfo().getVirtualSizeRef();
        if (!drawnSize.equals(screen)) {
            drawnSize.set(screen);
            view.camera.updateProjection();
        }
        float size = fontSize > 0 ? fontSize : screen.y / LINES_PER_SCREEN;
        try (Views.Scope ignored = Views.enter(view)) {
            titleText.setFontSize(size).setMaxWidth(screen.x * LONGEST_TEXT).setText(title);
            labelText.setFontSize(size).setMaxWidth(screen.x * LONGEST_TEXT).setText(label);
            float titleHeight = title.isEmpty() ? 0 : titleText.size().y;
            float textWidth = Math.max(title.isEmpty() ? 0 : titleText.size().x, labelText.size().x);
            float textHeight = titleHeight + labelText.size().y;

            // Two lines high, its place kept while it loads
            float iconSize = iconName == null ? 0 : 2 * labelText.lineHeight();
            float padding = size * PADDING, margin = size * MARGIN;
            float textLeft = iconName == null ? 0 : iconSize + padding;
            float height = Math.max(iconSize, textHeight) + 2 * padding;
            float width = textLeft + textWidth + 2 * padding;
            boolean left = corner == EDirection.LeftUp || corner == EDirection.LeftDown;
            boolean up = corner == EDirection.LeftUp || corner == EDirection.RightUp;
            float x = left ? margin : screen.x - margin - width;
            float y = up ? margin : screen.y - margin - height;

            background.draw(view.camera, x, y, width, height, EGUIState.NORMAL);
            if (iconName != null)
                drawIcon(iconName, x + padding, y + (height - iconSize) / 2, iconSize);
            float textTop = y + (height - textHeight) / 2;
            if (!title.isEmpty()) {
                titleText.setPosition(place.set(x + padding + textLeft, textTop));
                titleText.display();
            }
            labelText.setPosition(place.set(x + padding + textLeft, textTop + titleHeight));
            labelText.display();
            view.end();
        }
    }

    private void drawIcon(String name, float x, float y, float size) {
        if (icon == null) {
            TextureData data = engine.resources().getResource(ICON_TYPE, name);
            if (!ResourcesAccess.resources().isReady(engine.resources(), data, owner))
                return;
            icon = new TextureDrawable(name).setUniform(true);
        }
        icon.draw(view.camera, x, y, size, size, EGUIState.NORMAL);
    }

    // Before its texture is given back
    void releaseIcon() {
        if (icon == null)
            return;
        try (Views.Scope ignored = Views.enter(view)) {
            icon.unload();
        }
        icon = null;
    }

    void unload() {
        releaseIcon();
        try (Views.Scope ignored = Views.enter(view)) {
            titleText.unload();
            labelText.unload();
            background.unload();
        }
    }

    private static final class OverlayView implements IView {
        private final Engine engine;
        private final WindowContext window;
        private final Camera2D camera;
        // Created at the first draw
        private DrawBatch2D batch2D;

        private OverlayView(Engine engine, WindowContext window) {
            this.engine = engine;
            this.window = window;
            camera = new Camera2D(window.getWindow().getInfo(), new Vector2f());
        }

        @Override
        public Engine engine() { return engine; }

        @Override
        public WindowContext context() { return window; }

        @Override
        public Camera2D camera2D() { return camera; }

        @Override
        public Camera2D screenCamera2D() { return camera; }

        @Override
        public Camera3D camera3D() {
            throw new IllegalStateException("The notices of the achievements have no 3D camera");
        }

        @Override
        public DrawBatch2D batch2D() {
            if (batch2D == null)
                batch2D = Batches2D.of(engine).createBatch("AchievementNotices");
            return batch2D;
        }

        // Its batched draws are sent before another view draws
        private void end() {
            if (batch2D != null)
                BatchAccess.drawBatch().endView(batch2D);
        }

        // Drawn straight on the window, which is not sRGB
        @Override
        public ERenderColorSpace colorSpace() { return ERenderColorSpace.GAMMA; }
    }
}
