package io.github.mightycode.mightylib.tweaks;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.tweaks.TweakPanelModel.EControl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.*;

// The controls of the debug window of the tweaks without GL: control by type, values of the controls, scroll bar
@ExtendWith(BareEngineExtension.class)
class TweakPanelModelTest {
    private enum EMode { WALK, RUN, FLY }

    private TweakGroup group;

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
        group = Tweaks.group("panel");
    }

    @Test
    void eachTypeHasItsControl() {
        assertEquals(EControl.CHECKBOX, TweakPanelModel.ControlOf(group.boolValue("bool", true)));
        assertEquals(EControl.CHOICE, TweakPanelModel.ControlOf(group.enumValue("mode", EMode.WALK)));
        assertEquals(EControl.SLIDER, TweakPanelModel.ControlOf(group.intValue("bounded", 1).range(0, 5)));
        assertEquals(EControl.FIELDS, TweakPanelModel.ControlOf(group.intValue("free", 1)));
        assertEquals(EControl.SLIDER, TweakPanelModel.ControlOf(group.floatValue("ratio", 0f).range(0f, 1f)));
        assertEquals(EControl.FIELDS, TweakPanelModel.ControlOf(group.floatValue("free_float", 0f)));
        assertEquals(EControl.FIELDS, TweakPanelModel.ControlOf(group.stringValue("name", "a")));

        Vector2Tweak gravity = group.vector2Value("gravity", 0f, -9.5f);
        ColorTweak tint = group.colorValue("tint", 1f, 0.5f, 0f, 1f);
        assertEquals(2, TweakPanelModel.FieldCount(gravity));
        assertEquals(4, TweakPanelModel.FieldCount(tint));
        assertArrayEquals(new String[]{ "0", "-9.5" }, TweakPanelModel.FieldTexts(gravity));
        assertArrayEquals(new String[]{ "1", "0.5", "0", "1" }, TweakPanelModel.FieldTexts(tint));

        StringTweak name = group.stringValue("label", " two  words ");
        assertArrayEquals(new String[]{ " two  words " }, TweakPanelModel.FieldTexts(name), "a text is one field");
    }

    @Test
    void theFieldsAreWrittenAsTheTextOfTheCommand() {
        Vector2Tweak gravity = group.vector2Value("gravity", 0f, 0f);
        gravity.setText(TweakPanelModel.JoinFields(new String[]{ " 3 ", "-4.5" }));
        assertEquals(3f, gravity.x());
        assertEquals(-4.5f, gravity.y());

        ColorTweak tint = group.colorValue("tint", 0f, 0f, 0f, 1f);
        tint.setText(TweakPanelModel.JoinFields(new String[]{ "1", "0.25", "0", "0.5" }));
        assertEquals("1 0.25 0 0.5", tint.text());
    }

    @Test
    void aSliderGivesTheNearestStepBetweenItsBounds() {
        IntTweak lives = group.intValue("lives", 3).range(0, 10).step(2);
        assertEquals("0", TweakPanelModel.SliderText(lives, 0f));
        assertEquals("4", TweakPanelModel.SliderText(lives, 0.38f));
        assertEquals("10", TweakPanelModel.SliderText(lives, 1.5f), "kept at the end of the bar");
        assertEquals("0", TweakPanelModel.SliderText(lives, -1f));
        lives.setText("5");
        assertEquals(0.5f, TweakPanelModel.SliderFraction(lives), 1e-6f);

        // A step that does not end on the maximum: the maximum
        IntTweak odd = group.intValue("odd", 0).range(0, 5).step(2);
        assertEquals("5", TweakPanelModel.SliderText(odd, 1f));

        FloatTweak speed = group.floatValue("speed", 15f).range(0f, 40f).step(0.5f);
        assertEquals("13.5", TweakPanelModel.SliderText(speed, 13.6f / 40f));
        assertEquals("40", TweakPanelModel.SliderText(speed, 1f));
        assertEquals(15f / 40f, TweakPanelModel.SliderFraction(speed), 1e-6f);

        // Without step: three significant digits over the range
        FloatTweak ratio = group.floatValue("ratio", 0f).range(0f, 1f);
        assertEquals("0.33", TweakPanelModel.SliderText(ratio, 1f / 3f));
        FloatTweak wide = group.floatValue("wide", 0f).range(-100f, 100f);
        assertEquals("33", TweakPanelModel.SliderText(wide, 0.666f));

        // The text of the slider is the one of the command
        speed.setText(TweakPanelModel.SliderText(speed, 0.25f));
        assertEquals(10f, speed.get());
    }

    @Test
    void aSliderTextHasNoBinaryRoundingNoise() {
        FloatTweak unit = group.floatValue("unit", 0f).range(0f, 1f).step(0.1f);
        for (int i = 1; i <= 9; ++i)
            assertEquals("0." + i, TweakPanelModel.SliderText(unit, i / 10f));
        assertEquals("0.7", TweakPanelModel.SliderText(unit, 0.7f));
        assertEquals("1", TweakPanelModel.SliderText(unit, 0.99999f));

        FloatTweak free = group.floatValue("free", 0f).range(0f, 1f);
        assertEquals("1", TweakPanelModel.SliderText(free, 0.99999f));
        assertEquals("0.99", TweakPanelModel.SliderText(free, 0.99f));
        FloatTweak small = group.floatValue("small", 0.1f).range(0.1f, 0.4f).step(0.01f);
        assertEquals("0.29", TweakPanelModel.SliderText(small, 0.63333f));
    }

    @Test
    void aChoiceLoopsOnTheConstants() {
        EnumTweak<EMode> mode = group.enumValue("mode", EMode.WALK);
        assertEquals("RUN", TweakPanelModel.NextChoice(mode, 1));
        assertEquals("FLY", TweakPanelModel.NextChoice(mode, -1));
        mode.setText(TweakPanelModel.NextChoice(mode, -1));
        assertEquals(EMode.FLY, mode.get());
        assertEquals("WALK", TweakPanelModel.NextChoice(mode, 1));
    }

    @Test
    void theThumbOfAScrollBarShowsThePartAndThePlaceOfTheRows() {
        // 40 rows, 10 shown: a quarter of the track, at its bottom with the last rows
        assertEquals(100f, TweakPanelModel.ThumbHeight(400f, 40, 10));
        assertEquals(0f, TweakPanelModel.ThumbTop(400f, 0, 40, 10));
        assertEquals(150f, TweakPanelModel.ThumbTop(400f, 15, 40, 10));
        assertEquals(300f, TweakPanelModel.ThumbTop(400f, 30, 40, 10));

        // Still easy to grab with a very long list, and still at the bottom with the last rows
        assertEquals(TweakPanelModel.MIN_THUMB_HEIGHT, TweakPanelModel.ThumbHeight(400f, 10_000, 10));
        assertEquals(400f - TweakPanelModel.MIN_THUMB_HEIGHT, TweakPanelModel.ThumbTop(400f, 9_990, 10_000, 10));

        // Every row shown: the whole track
        assertEquals(400f, TweakPanelModel.ThumbHeight(400f, 10, 10));
        assertEquals(0f, TweakPanelModel.ThumbTop(400f, 0, 10, 10));
    }

    @Test
    void theThumbDraggedGivesTheFirstRow() {
        for (int first = 0; first <= 30; ++first) {
            float top = TweakPanelModel.ThumbTop(400f, first, 40, 10);
            assertEquals(first, TweakPanelModel.FirstRowAt(400f, top, 40, 10), "there and back");
        }
        assertEquals(0, TweakPanelModel.FirstRowAt(400f, -50f, 40, 10), "above the track");
        assertEquals(30, TweakPanelModel.FirstRowAt(400f, 900f, 40, 10), "under it");
        assertEquals(0, TweakPanelModel.FirstRowAt(400f, 100f, 10, 10), "nothing to scroll");
        assertEquals(0, TweakPanelModel.FirstRowAt(10f, 5f, 40, 10), "a track smaller than the thumb");
    }
}
