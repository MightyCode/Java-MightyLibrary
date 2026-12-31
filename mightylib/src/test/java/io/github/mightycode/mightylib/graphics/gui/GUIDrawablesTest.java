package io.github.mightycode.mightylib.graphics.gui;

import io.github.mightycode.mightylib.graphics.renderer._2D.NineSlice;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.resources.svg.SVGData;
import io.github.mightycode.mightylib.resources.svg.SVGTestAccess;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

// The choices of the drawings of the GUI by state, where a texture is drawn, the ids and margins of an SVG, without GL
class GUIDrawablesTest {
    private static final float EPSILON = 1e-6f;
    private static final Color4f RED = new Color4f(1, 0, 0, 1);
    private static final Color4f GREEN = new Color4f(0, 1, 0, 1);
    private static final Color4f BLUE = new Color4f(0, 0, 1, 0.8f);

    // A file nothing loads is told; one that a batch wants is still loading
    @Test
    void aFileDrawnThatNothingLoadsIsWarned() {
        SVGData file = new SVGData("button", "svg/button.svg");
        List<LogEntry> logs = new CopyOnWriteArrayList<>();
        ILogListener listener = logs::add;
        Logger.AddListener(listener);
        try {
            assertTrue(DrawableFiles.WarnIfNotLoaded(file, SVGDrawable.class));
            file.addReference("batch");
            assertFalse(DrawableFiles.WarnIfNotLoaded(file, SVGDrawable.class));
        } finally {
            Logger.RemoveListener(listener);
        }

        assertEquals(1, logs.stream().filter(entry -> entry.level() == ELogLevel.WARNING
                && entry.message().contains("SVGDrawable: the file button")).count());
    }

    @Test
    void aStateWithoutItsColorTakesTheNormalOne() {
        ColorDrawable drawable = new ColorDrawable(RED).setColor(EGUIState.HOVERED, GREEN);

        assertEquals(RED, drawable.color(EGUIState.NORMAL));
        assertEquals(GREEN, drawable.color(EGUIState.HOVERED));
        assertEquals(RED, drawable.color(EGUIState.PRESSED));
    }

    @Test
    void disabledWithoutItsColorIsTheNormalOneFaded() {
        ColorDrawable drawable = new ColorDrawable(BLUE);

        assertEquals(new Color4f(0, 0, 1, 0.4f), drawable.color(EGUIState.DISABLED));
        drawable.setColor(EGUIState.DISABLED, GREEN);
        assertEquals(GREEN, drawable.color(EGUIState.DISABLED));
        drawable.setColor(EGUIState.DISABLED, null);
        assertEquals(0.4f, drawable.color(EGUIState.DISABLED).w, EPSILON);
    }

    @Test
    void theColorsAreCopied() {
        Color4f color = RED.copy();
        ColorDrawable drawable = new ColorDrawable(color);
        color.set(0, 0, 0, 0);

        assertEquals(RED, drawable.color(EGUIState.NORMAL));
    }

    @Test
    void theNormalColorCantBeRemoved() {
        assertThrows(NullPointerException.class, () -> new ColorDrawable(RED).setColor(EGUIState.NORMAL, null));
    }

    @Test
    void aTextureIsWhiteByDefaultAndFadedWhenDisabled() {
        TextureDrawable drawable = new TextureDrawable("button").setTint(EGUIState.PRESSED, GREEN);

        assertEquals(new Color4f(1, 1, 1, 1), drawable.tint(EGUIState.HOVERED));
        assertEquals(GREEN, drawable.tint(EGUIState.PRESSED));
        assertEquals(new Color4f(1, 1, 1, 0.5f), drawable.tint(EGUIState.DISABLED));
    }

    @Test
    void aTextureIsStretchedByDefault() {
        NineSlice slice = new NineSlice();
        new TextureDrawable("t").layout(slice, 10, 20, 100, 30, 16, 16);

        assertEquals(1, slice.count());
        assertEquals(10, slice.left(0), EPSILON);
        assertEquals(110, slice.right(0), EPSILON);
        assertEquals(50, slice.bottom(0), EPSILON);
        assertEquals(1, slice.uRight(0), EPSILON);
    }

    @Test
    void aUniformTextureIsFittedAndCentered() {
        NineSlice slice = new NineSlice();
        new TextureDrawable("t").setRegion(0, 0, 16, 8).setUniform(true).layout(slice, 0, 0, 100, 100, 32, 32);

        assertEquals(1, slice.count());
        assertEquals(0, slice.left(0), EPSILON);
        assertEquals(25, slice.top(0), EPSILON);
        assertEquals(100, slice.right(0), EPSILON);
        assertEquals(75, slice.bottom(0), EPSILON);
        assertEquals(0.5f, slice.uRight(0), EPSILON);
        assertEquals(0.25f, slice.vBottom(0), EPSILON);
    }

    @Test
    void aNineSliceKeepsItsCornersAtTheirPixelsTimesTheScale() {
        NineSlice slice = new NineSlice();
        new TextureDrawable("t").setRegion(16, 0, 16, 16).setNineSlice(4, 4, 4, 4).setCornerScale(2)
                .layout(slice, 0, 0, 80, 40, 64, 16);

        assertEquals(9, slice.count());
        assertEquals(8, slice.right(0), EPSILON);
        assertEquals(8, slice.bottom(0), EPSILON);
        assertEquals(0.25f, slice.uLeft(0), EPSILON);
        assertEquals(20f / 64f, slice.uRight(0), EPSILON);
        assertEquals(72, slice.left(8), EPSILON);
        assertEquals(0.5f, slice.uRight(8), EPSILON);
    }

    @Test
    void anEmptyRegionOrCornerScaleIsRefused() {
        TextureDrawable drawable = new TextureDrawable("t");

        assertThrows(IllegalArgumentException.class, () -> drawable.setRegion(0, 0, 0, 16));
        assertThrows(IllegalArgumentException.class, () -> drawable.setCornerScale(0));
    }

    // ---- SVGDrawable: the ids of the states and the margins, read from a document ----

    private static final String STATES = "<g id='normal'/><g id='hover'/><g id='pressed'/>";

    @Test
    void eachStateShowsItsGroupAndAMissingOneTheNormalOne() {
        SVGDrawable drawable = new SVGDrawable("button");
        drawable.resolve(SVGTestAccess.readBody(STATES));

        assertEquals(EGUIState.NORMAL.ordinal(), drawable.look(EGUIState.NORMAL));
        assertEquals(EGUIState.HOVERED.ordinal(), drawable.look(EGUIState.HOVERED));
        assertEquals(EGUIState.PRESSED.ordinal(), drawable.look(EGUIState.PRESSED));
        // No group disabled: the normal one faded
        assertEquals(SVGDrawable.FADED, drawable.look(EGUIState.DISABLED));

        drawable.resolve(SVGTestAccess.readBody("<g id='normal'/><g id='disabled'/>"));
        assertEquals(EGUIState.NORMAL.ordinal(), drawable.look(EGUIState.HOVERED));
        assertEquals(EGUIState.DISABLED.ordinal(), drawable.look(EGUIState.DISABLED));
    }

    @Test
    void aFileWithoutTheGroupsIsDrawnWholeInEveryState() {
        SVGDrawable drawable = new SVGDrawable("icon");
        // A hover group without a normal one is not a set of states
        drawable.resolve(SVGTestAccess.readBody("<g id='hover'/><rect width='10' height='10'/>"));

        assertEquals(EGUIState.NORMAL.ordinal(), drawable.look(EGUIState.HOVERED));
        assertEquals(EGUIState.NORMAL.ordinal(), drawable.look(EGUIState.PRESSED));
        assertEquals(SVGDrawable.FADED, drawable.look(EGUIState.DISABLED));
    }

    @Test
    void theIdsOfTheStatesCanBeChanged() {
        SVGDrawable drawable = new SVGDrawable("button").setStateId(EGUIState.NORMAL, "up")
                .setStateId(EGUIState.HOVERED, "over").setStateId(EGUIState.PRESSED, null);
        drawable.resolve(SVGTestAccess.readBody("<g id='up'/><g id='over'/><g id='pressed'/>"));

        assertEquals("over", drawable.stateId(EGUIState.HOVERED));
        assertEquals(EGUIState.HOVERED.ordinal(), drawable.look(EGUIState.HOVERED));
        assertEquals(EGUIState.NORMAL.ordinal(), drawable.look(EGUIState.PRESSED));
    }

    @Test
    void aButtonContainsItsRectangleAndItsSides() {
        assertTrue(Button.Contains(10, 20, 100, 40, 10, 20));
        assertTrue(Button.Contains(10, 20, 100, 40, 110, 60));
        assertTrue(Button.Contains(10, 20, 100, 40, 50, 30));
        assertFalse(Button.Contains(10, 20, 100, 40, 9.9f, 30));
        assertFalse(Button.Contains(10, 20, 100, 40, 50, 60.1f));
    }

    @Test
    void theTextOfAButtonIsCenteredInTheContentAfterTheIcon() {
        Vector2f center = new Vector2f();
        // Padding of 4 on each side
        ButtonStyle style = new ButtonStyle();
        Button.textAnchor(center, style, style.icon() != null, 10, 20, 100, 40);
        assertEquals(new Vector2f(60, 40), center);

        // An icon of 16 at the left, 4 before the text
        style.setIcon(new ColorDrawable(new Color4f(1f)));
        Button.textAnchor(center, style, style.icon() != null, 10, 20, 100, 40);
        assertEquals(new Vector2f(70, 40), center);
        style.setIconPlace(EIconPlace.ALONE);
        Button.textAnchor(center, style, style.icon() != null, 10, 20, 100, 40);
        assertEquals(new Vector2f(60, 40), center);

        // Smaller than its padding: at the start of the content, never past it
        Button.textAnchor(center, new ButtonStyle(), false, 10, 20, 6, 4);
        assertEquals(new Vector2f(14, 24), center);
    }

    @Test
    void theTextIsBesideOrUnderTheIcon() {
        Vector2f center = new Vector2f();
        // An icon of 16, 4 before the text, a padding of 4: the content is 14 to 106, 24 to 56
        ButtonStyle style = new ButtonStyle().setIcon(new ColorDrawable(RED)).setIconPlace(EIconPlace.RIGHT);
        Button.textAnchor(center, style, true, 10, 20, 100, 40);
        assertEquals(new Vector2f(50, 40), center);
        assertEquals(1f, Button.iconSide(style));
        assertEquals(20f, Button.BesideIcon(style, true));

        style.setIconPlace(EIconPlace.ABOVE);
        Button.textAnchor(center, style, true, 10, 20, 100, 40);
        assertEquals(new Vector2f(60, 50), center);
        assertEquals(0f, Button.BesideIcon(style, true), "all the width to the text");

        // On the side of the text
        assertEquals(0.5f, Button.iconSide(style));
        assertEquals(0f, Button.iconSide(style.setTextAlign(ETextAlignment.Left)));
        assertEquals(1f, Button.iconSide(style.setTextAlign(ETextAlignment.Right)));

        // Without icon, the place says nothing
        Button.textAnchor(center, style.setTextAlign(ETextAlignment.Center), false, 10, 20, 100, 40);
        assertEquals(new Vector2f(60, 40), center);
        style.setIconPlace(EIconPlace.RIGHT);
        Button.textAnchor(center, style, false, 10, 20, 100, 40);
        assertEquals(new Vector2f(60, 40), center);
    }

    @Test
    void aTextIsPlacedAgainstTheSideOfItsStyle() {
        Vector2f anchor = new Vector2f();
        ButtonStyle style = new ButtonStyle().setPadding(5, 4, 7, 4);
        assertEquals(ETextAlignment.Center, style.textAlign());
        assertEquals(EDirection.None, Button.textReference(ETextAlignment.Center));

        style.setTextAlign(ETextAlignment.Left);
        Button.textAnchor(anchor, style, style.icon() != null, 10, 20, 100, 40);
        assertEquals(new Vector2f(15, 40), anchor);
        assertEquals(EDirection.Left, Button.textReference(ETextAlignment.Left));

        style.setTextAlign(ETextAlignment.Right);
        Button.textAnchor(anchor, style, style.icon() != null, 10, 20, 100, 40);
        assertEquals(new Vector2f(103, 40), anchor);
        assertEquals(EDirection.Right, Button.textReference(ETextAlignment.Right));

        // After the icon at its left, never past the content
        style.setIcon(new ColorDrawable(RED)).setTextAlign(ETextAlignment.Left);
        Button.textAnchor(anchor, style, style.icon() != null, 10, 20, 100, 40);
        assertEquals(new Vector2f(35, 40), anchor);
        style.setTextAlign(ETextAlignment.Right);
        Button.textAnchor(anchor, style, style.icon() != null, 10, 20, 20, 40);
        assertEquals(new Vector2f(35, 40), anchor);
    }

    @Test
    void theDecorationOfTheTextIsTheOneOfItsState() {
        ButtonStyle style = new ButtonStyle();
        assertDecoration(style, EGUIState.HOVERED, "", "");

        // Held: the decoration of the hover, until its own; the other states have none
        style.setTextDecoration(EGUIState.HOVERED, "> ", " <");
        assertDecoration(style, EGUIState.HOVERED, "> ", " <");
        assertDecoration(style, EGUIState.PRESSED, "> ", " <");
        assertDecoration(style, EGUIState.NORMAL, "", "");
        assertDecoration(style, EGUIState.DISABLED, "", "");

        style.setTextDecoration(EGUIState.PRESSED, ">> ", null);
        assertDecoration(style, EGUIState.PRESSED, ">> ", "");
        style.setTextDecoration(EGUIState.PRESSED, null, null);
        assertDecoration(style, EGUIState.PRESSED, "> ", " <");

        // The one of NORMAL is its own only
        style.setTextDecoration(EGUIState.HOVERED, null, null).setTextDecoration(EGUIState.NORMAL, "- ", "");
        assertDecoration(style, EGUIState.NORMAL, "- ", "");
        assertDecoration(style, EGUIState.HOVERED, "", "");
        assertDecoration(style, EGUIState.PRESSED, "", "");
    }

    private static void assertDecoration(ButtonStyle style, EGUIState state, String prefix, String suffix) {
        assertEquals(prefix, style.textPrefix(state), "prefix of " + state);
        assertEquals(suffix, style.textSuffix(state), "suffix of " + state);
    }

    @Test
    void statesGivenTheSameIdShareTheirLook() {
        SVGDrawable drawable = new SVGDrawable("button").setStateId(EGUIState.HOVERED, "normal");
        drawable.resolve(SVGTestAccess.readBody(STATES));

        assertEquals(EGUIState.NORMAL.ordinal(), drawable.look(EGUIState.HOVERED));
        assertEquals(EGUIState.PRESSED.ordinal(), drawable.look(EGUIState.PRESSED));
    }

    @Test
    void theMarginsOfTheDrawingWinOverThoseOfTheFile() {
        SVGDrawable drawable = new SVGDrawable("frame");
        String sliced = STATES + "<rect id='slice' x='10' y='20' width='70' height='60'/>";
        drawable.resolve(SVGTestAccess.readBody(sliced));
        assertTrue(drawable.isSliced());
        assertEquals(new Vector4f(10, 20, 20, 20), drawable.margins());

        drawable.setNineSlice(4, 4, 4, 4).resolve(SVGTestAccess.readBody(sliced));
        assertEquals(new Vector4f(4, 4, 4, 4), drawable.margins());
    }

    @Test
    void withoutMarginsNorRectangleThereIsNoNineSlice() {
        SVGDrawable drawable = new SVGDrawable("icon");
        drawable.resolve(SVGTestAccess.readBody(STATES));
        assertFalse(drawable.isSliced());

        drawable.setSliceId("frame").resolve(SVGTestAccess.readBody(STATES + "<rect id='frame' x='5' y='5'"
                + " width='90' height='90'/>"));
        assertTrue(drawable.isSliced());
        assertEquals(new Vector4f(5, 5, 5, 5), drawable.margins());
    }
}
