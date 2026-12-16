package io.github.mightycode.mightylib.utils.math.color;

/**
 * Named colors, each call a new copy: white, greys, black and the main hues.
 */
public final class ColorList {
    private static final Color4f WHITE = new Color4f(1.0f, 1.0f, 1.0f, 1.0f);
    public static Color4f White() { return WHITE.copy();}
    private static final Color4f LIGHT_GREY = new Color4f(0.75f, 0.75f, 0.75f, 1.0f);
    public static Color4f LightGrey() { return LIGHT_GREY.copy();}
    private static final Color4f GREY = new Color4f(0.5f, 0.5f, 0.5f, 1.0f);

    public static Color4f Grey() { return GREY.copy();}
    private static final Color4f DARK_GREY = new Color4f(0.25f, 0.25f, 0.25f, 1.0f);
    public static Color4f DarkGrey() { return DARK_GREY.copy();}
    private static final Color4f BLACK = new Color4f(0.0f, 0.0f, 0.0f, 1.0f);
    public static Color4f Black() { return BLACK.copy();}
    private static final Color4f RED = new Color4f(1.0f, 0.0f, 0.0f, 1.0f);
    public static Color4f Red() { return RED.copy();}
    private static final Color4f GREEN = new Color4f(0.0f, 1.0f, 0.0f, 1.0f);
    public static Color4f Green() { return GREEN.copy();}
    private static final Color4f BLUE = new Color4f(0.0f, 0.0f, 1.0f, 1.0f);
    public static Color4f Blue() { return BLUE.copy();}
    private static final Color4f ORANGE = new Color4f(1.0f, 0.5843f, 0.0f, 1.0f);
    public static Color4f Orange() { return ORANGE.copy();}

    private static final Color4f YELLOW = new Color4f(1.0f, 1.0f, 0.0f, 1.0f);
    public static Color4f Yellow() { return YELLOW.copy(); }
    private static final Color4f PURPLE = new Color4f(0.5f, 0.0f, 0.5f, 1.0f);
    public static Color4f Purple() { return PURPLE.copy(); }
    private static final Color4f PINK = new Color4f(1.0f, 0.75f, 0.8f, 1.0f);
    public static Color4f Pink() { return PINK.copy(); }

    private static final Color4f CYAN = new Color4f(0.0f, 1.0f, 1.0f, 1.0f);
    public static Color4f Cyan() { return CYAN.copy(); }

    private static final Color4f MAGENTA = new Color4f(1.0f, 0.0f, 1.0f, 1.0f);
    public static Color4f Magenta() { return MAGENTA.copy(); }

    private static final Color4f GOLD = new Color4f(1.0f, 0.8431f, 0.0f, 1.0f);
    public static Color4f Gold() { return GOLD.copy(); }

    private static final Color4f SILVER = new Color4f(0.7529f, 0.7529f, 0.7529f, 1.0f);
    public static Color4f Silver() { return SILVER.copy(); }

    private static final Color4f TEAL = new Color4f(0.0f, 0.5019f, 0.5019f, 1.0f);
    public static Color4f Teal() { return TEAL.copy(); }

    private static final Color4f LAVENDER = new Color4f(0.902f, 0.902f, 0.9804f, 1.0f);
    public static Color4f Lavender() { return LAVENDER.copy(); }

    private static final Color4f CORAL = new Color4f(1.0f, 0.498f, 0.3137f, 1.0f);
    public static Color4f Coral() { return CORAL.copy(); }

    private static final Color4f LIGHT_LIGHT_GREY = new Color4f(0.9f, 0.9f, 0.9f, 1.0f);
    public static Color4f LightLightGrey() { return LIGHT_LIGHT_GREY.copy(); }

    private static final Color4f DARK_RED = new Color4f(0.5f, 0.0f, 0.0f, 1.0f);
    public static Color4f DarkRed() { return DARK_RED.copy(); }

    private static final Color4f LIGHT_GREEN = new Color4f(0.4f, 0.8f, 0.4f, 1.0f);
    public static Color4f LightGreen() { return LIGHT_GREEN.copy(); }

    private static final Color4f DARK_BLUE = new Color4f(0.0f, 0.0f, 0.5f, 1.0f);
    public static Color4f DarkBlue() { return DARK_BLUE.copy(); }

    private static final Color4f LIGHT_ORANGE = new Color4f(1.0f, 0.7f, 0.0f, 1.0f);
    public static Color4f LightOrange() { return LIGHT_ORANGE.copy(); }
}
