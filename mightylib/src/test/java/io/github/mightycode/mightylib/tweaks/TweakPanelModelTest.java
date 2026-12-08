package io.github.mightycode.mightylib.tweaks;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.tweaks.TweakPanelModel.EControl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The debug window of the tweaks without GL: filter, order, scroll, control by type, values of the controls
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
    void theFilterKeepsAPartOfTheIdentifierOrOfTheDescriptionSorted() {
        FloatTweak speed = group.floatValue("speed", 1f).describe("How fast the player runs");
        BoolTweak debug = group.boolValue("debug", false);
        IntTweak lives = group.intValue("lives", 3);

        TweakPanelModel model = new TweakPanelModel();
        assertTrue(model.refresh(List.of(speed, debug, lives), 10));
        assertEquals(List.of(debug, lives, speed), model.rows());
        assertFalse(model.refresh(List.of(lives, speed, debug), 10), "same tweaks: nothing to rebuild");

        model.setFilter("  LIV ");
        assertTrue(model.refresh(List.of(speed, debug, lives), 10));
        assertEquals(List.of(lives), model.rows());

        model.setFilter("runs");
        model.refresh(List.of(speed, debug, lives), 10);
        assertEquals(List.of(speed), model.rows(), "found by its description");

        model.setFilter("none");
        model.refresh(List.of(speed, debug, lives), 10);
        assertTrue(model.rows().isEmpty());
    }

    @Test
    void theScrollKeepsTheLastRowsInTheWindow() {
        List<Tweak<?>> all = List.of(group.intValue("a", 0), group.intValue("b", 0), group.intValue("c", 0),
                group.intValue("d", 0), group.intValue("e", 0));
        TweakPanelModel model = new TweakPanelModel();
        model.refresh(all, 3);

        assertFalse(model.scroll(-1, 3), "already at the top");
        assertTrue(model.scroll(1, 3));
        assertEquals(1, model.first());
        assertTrue(model.scroll(10, 3));
        assertEquals(2, model.first(), "the last three rows fill the window");

        // Fewer rows after a filter: the first row shown comes back
        model.setFilter(".a");
        assertTrue(model.refresh(all, 3));
        assertEquals(1, model.rows().size());
        assertEquals(0, model.first());
        assertEquals(1, TweakPanelModel.ClampFirst(4, 2, 0), "a window without room shows the last row");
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
    void aChoiceLoopsOnTheConstants() {
        EnumTweak<EMode> mode = group.enumValue("mode", EMode.WALK);
        assertEquals("RUN", TweakPanelModel.NextChoice(mode, 1));
        assertEquals("FLY", TweakPanelModel.NextChoice(mode, -1));
        mode.setText(TweakPanelModel.NextChoice(mode, -1));
        assertEquals(EMode.FLY, mode.get());
        assertEquals("WALK", TweakPanelModel.NextChoice(mode, 1));
    }
}
