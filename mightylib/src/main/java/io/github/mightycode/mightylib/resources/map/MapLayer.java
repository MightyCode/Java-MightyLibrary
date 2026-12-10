package io.github.mightycode.mightylib.resources.map;

import org.apiguardian.api.API;

import java.util.Objects;

import static org.apiguardian.api.API.Status.EXPERIMENTAL;

/**
 * A layer of a {@link TileMap}, of tiles ({@link TileLayer}) or of objects ({@link ObjectLayer}), at its place in the
 * order of the map ({@link TileMap#layers()}, the back ones first). Its attributes are read only; opacity, offset,
 * tint and parallax are kept for the game, not applied by the renderers.
 */
@API(status = EXPERIMENTAL)
public abstract class MapLayer {
    /**
     * The attributes of a layer given to its constructor (copied): the defaults are those of a layer of the engine's
     * format (id 0, no name, visible, opaque, in place, white, parallax 1).
     */
    public static final class Attributes {
        private int id;
        private String name = "";
        private String className = "";
        private boolean visible = true;
        private float opacity = 1;
        private float offsetX, offsetY;
        private int tint = 0xFFFFFFFF;
        private float parallaxX = 1, parallaxY = 1;
        private MapProperties properties = MapProperties.EMPTY;

        // The id the editor gives (unique in the map), 0 for none
        public Attributes id(int id) {
            this.id = id;
            return this;
        }

        public Attributes name(String name) {
            this.name = name == null ? "" : name;
            return this;
        }

        public Attributes className(String className) {
            this.className = className == null ? "" : className;
            return this;
        }

        public Attributes visible(boolean visible) {
            this.visible = visible;
            return this;
        }

        // From 0 to 1
        public Attributes opacity(float opacity) {
            this.opacity = opacity;
            return this;
        }

        // In pixels of the map
        public Attributes offset(float x, float y) {
            offsetX = x;
            offsetY = y;
            return this;
        }

        // 0xAARRGGBB
        public Attributes tint(int argb) {
            tint = argb;
            return this;
        }

        public Attributes parallax(float x, float y) {
            parallaxX = x;
            parallaxY = y;
            return this;
        }

        public Attributes properties(MapProperties properties) {
            this.properties = Objects.requireNonNull(properties, "properties");
            return this;
        }
    }

    private final int id;
    private final String name;
    private final String className;
    private final boolean visible;
    private final float opacity;
    private final float offsetX, offsetY;
    private final int tint;
    private final float parallaxX, parallaxY;
    private final MapProperties properties;
    // The place in TileMap.layers(), set by the map (-1 before)
    private int index = -1;

    MapLayer(Attributes attributes) {
        Objects.requireNonNull(attributes, "attributes");
        id = attributes.id;
        name = attributes.name;
        className = attributes.className;
        visible = attributes.visible;
        opacity = attributes.opacity;
        offsetX = attributes.offsetX;
        offsetY = attributes.offsetY;
        tint = attributes.tint;
        parallaxX = attributes.parallaxX;
        parallaxY = attributes.parallaxY;
        properties = attributes.properties;
    }

    // The id the editor gives, 0 for none; the names may repeat, the ids don't
    public final int id() {
        return id;
    }

    public final String name() {
        return name;
    }

    // The class of the editor, "" if none
    public final String className() {
        return className;
    }

    public final boolean isVisible() {
        return visible;
    }

    public final float opacity() {
        return opacity;
    }

    // In pixels of the map
    public final float offsetX() {
        return offsetX;
    }

    public final float offsetY() {
        return offsetY;
    }

    // 0xAARRGGBB
    public final int tintArgb() {
        return tint;
    }

    public final float parallaxX() {
        return parallaxX;
    }

    public final float parallaxY() {
        return parallaxY;
    }

    public final MapProperties properties() {
        return properties;
    }

    // The place of the layer in TileMap.layers(), -1 until it is in a map
    public final int index() {
        return index;
    }

    final void setIndex(int index) {
        this.index = index;
    }

    // True when it has an opacity, an offset, a tint or a parallax that the renderers do not apply
    public final boolean usesDrawingAttributes() {
        return opacity != 1 || offsetX != 0 || offsetY != 0 || tint != 0xFFFFFFFF || parallaxX != 1
                || parallaxY != 1;
    }
}
