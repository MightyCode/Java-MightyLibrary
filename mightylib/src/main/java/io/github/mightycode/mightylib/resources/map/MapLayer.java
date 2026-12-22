package io.github.mightycode.mightylib.resources.map;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import org.apiguardian.api.API;

import java.util.Objects;

import static org.apiguardian.api.API.Status.EXPERIMENTAL;

/**
 * A layer of a {@link TileMap}, of tiles ({@link TileLayer}), of objects ({@link ObjectLayer}) or of an image
 * ({@link ImageLayer}), at its place in the order of the map ({@link TileMap#layers()}, the back ones first). Its
 * attributes are read only. The opacity, offset, tint, parallax and light reception of a layer of tiles or of an image
 * are applied by SlicedTileMapRenderer; those of an object layer are kept for the game, which draws its objects.
 */
@API(status = EXPERIMENTAL)
public abstract class MapLayer {
    /**
     * The property of a layer that gives how it receives the 2D light: the name of an {@link ELightReception2D}
     * ({@link #lightReception()}). Read on the layer itself, not on its groups.
     */
    public static final String LIGHT_RECEPTION_PROPERTY = "LightReception";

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
    private final ELightReception2D lightReception;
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
        lightReception = properties.has(LIGHT_RECEPTION_PROPERTY)
                ? Reception(properties.getString(LIGHT_RECEPTION_PROPERTY, "")) : null;
    }

    // INHERIT for an unknown name (reported by the map, reportLightReceptions)
    private static ELightReception2D Reception(String name) {
        for (ELightReception2D reception : ELightReception2D.values()) {
            if (reception.name().equals(name))
                return reception;
        }
        return ELightReception2D.INHERIT;
    }

    // True when its property LightReception is not the name of a reception
    final boolean hasUnknownLightReception() {
        return lightReception == ELightReception2D.INHERIT
                && !lightReception.name().equals(properties.getString(LIGHT_RECEPTION_PROPERTY, ""));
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

    /**
     * How the layer receives the 2D light, by its property {@link #LIGHT_RECEPTION_PROPERTY}: null without the
     * property, INHERIT for an unknown value (a warning at the load of the map).
     */
    public final ELightReception2D lightReception() {
        return lightReception;
    }

    // The place of the layer in TileMap.layers(), -1 until it is in a map
    public final int index() {
        return index;
    }

    final void setIndex(int index) {
        this.index = index;
    }

    // True when it has an opacity, an offset, a tint or a parallax
    public final boolean usesDrawingAttributes() {
        return opacity != 1 || tint != 0xFFFFFFFF || isShifted();
    }

    // True when it is not drawn on the grid of the map: an offset or a parallax
    public final boolean isShifted() {
        return offsetX != 0 || offsetY != 0 || parallaxX != 1 || parallaxY != 1;
    }

    // True when both are drawn with the same attributes: they may share a slice
    final boolean isDrawnLike(MapLayer other) {
        return opacity == other.opacity && tint == other.tint && offsetX == other.offsetX && offsetY == other.offsetY
                && parallaxX == other.parallaxX && parallaxY == other.parallaxY
                && lightReception == other.lightReception;
    }
}
