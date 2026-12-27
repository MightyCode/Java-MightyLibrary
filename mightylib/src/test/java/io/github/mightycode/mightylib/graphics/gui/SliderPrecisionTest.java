package io.github.mightycode.mightylib.graphics.gui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SliderPrecisionTest {
    @Test
    void negativePrecisionDisablesTheRounding() {
        assertEquals(-1, Slider.CapPrecision(-5));
        assertEquals(0.123456789123, Slider.RoundToPrecision(0.123456789123, -1));
    }

    @Test
    void tooLargePrecisionIsCapped() {
        assertEquals(9, Slider.CapPrecision(42));
        assertEquals(3, Slider.CapPrecision(3));
        assertEquals(0, Slider.CapPrecision(0));
    }

    @Test
    void roundsToTheNearestValue() {
        assertEquals(0.29, Slider.RoundToPrecision(0.29, 2));
        assertEquals(0.67, Slider.RoundToPrecision(0.666, 2));
        assertEquals(3.0, Slider.RoundToPrecision(2.7, 0));
        assertEquals(-1.25, Slider.RoundToPrecision(-1.249, 2));
    }

    @Test
    void aTieRoundsUpwards() {
        // Not to the even digit: 0.125 is exact in binary, a tie
        assertEquals(0.13, Slider.RoundToPrecision(0.125, 2));
        assertEquals(3.0, Slider.RoundToPrecision(2.5, 0));
        assertEquals(-2.0, Slider.RoundToPrecision(-2.5, 0));
    }

    @Test
    void largeValuesDoNotOverflow() {
        // The former rounding went through an int: 5 * 10^9 overflowed
        assertEquals(5.5, Slider.RoundToPrecision(5.5, 9));
        assertEquals(123456.5, Slider.RoundToPrecision(123456.5, 9));
    }

    @Test
    void keepsTheDoublePrecision() {
        // The former rounding went through a float: 1/3 lost its digits after the seventh
        assertEquals(0.333333333, Slider.RoundToPrecision(1.0 / 3.0, 9));
    }

    @Test
    void theStepsKeepNoError() {
        double value = 0;
        for (int i = 0; i < 20; ++i)
            value = Slider.Stepped(value, 0, 1, 0.05, 1);
        assertEquals(1.0, value);
        value = -1;
        for (int i = 0; i < 10; ++i)
            value = Slider.Stepped(value, -1, 1, 0.1, 1);
        assertEquals(0.0, value);

        // From between two steps, and along inverted values
        assertEquals(0.42, Slider.Stepped(0.37, 0, 1, 0.05, 1), 1e-12);
        assertEquals(9.0, Slider.Stepped(10, 10, 0, 1, 1));
        assertEquals(10.0, Slider.Stepped(9, 10, 0, 1, -1));
    }

    // The last step is shorter: back from the end, none is skipped
    @Test
    void theEndMayBeBetweenTwoSteps() {
        assertEquals(0.9, Slider.Stepped(1, 0, 1, 0.3, -1), 1e-12);
        assertEquals(0.6, Slider.Stepped(0.9, 0, 1, 0.3, -1), 1e-12);
        assertEquals(1.0, Slider.Stepped(0, 10, 0, 3, -1), 1e-12, "along inverted values");
        assertEquals(0.75, Slider.Stepped(1, 0, 1, 0.25, -1), 1e-12);
    }
}
