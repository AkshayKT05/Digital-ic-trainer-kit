package com.akshay.trainerkit.engine.chips;

import com.akshay.trainerkit.engine.Level;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IC7495Test {

    private static final int[] OUTPUTS = {13, 12, 11, 10}; // QA..QD
    private static final int CLK_SHIFT = 9;
    private static final int CLK_LOAD = 8;

    /** Reads QA..QD as a string like "1010". */
    private static String outputs(IC7495 chip, Level[] pins) {
        Map<Integer, Level> out = chip.evaluate(pins);
        StringBuilder text = new StringBuilder();
        for (int pin : OUTPUTS) {
            text.append(out.get(pin) == Level.HIGH ? '1' : '0');
        }
        return text.toString();
    }

    @Test
    void shiftsRightInMode0() {
        IC7495 chip = new IC7495();
        Level[] pins = ChipTestSupport.floatingPins(chip);
        pins[6] = Level.LOW; // MODE = 0

        int[] serialBits = {1, 0, 1, 1};
        String[] expected = {"1000", "0100", "1010", "1101"};
        for (int i = 0; i < serialBits.length; i++) {
            pins[1] = Level.of(serialBits[i] == 1);
            ChipTestSupport.pulse(chip, pins, CLK_SHIFT);
            assertEquals(expected[i], outputs(chip, pins), "after shift " + (i + 1));
        }

        ChipTestSupport.pulse(chip, pins, CLK_LOAD); // load clock is ignored in mode 0
        assertEquals("1101", outputs(chip, pins));
    }

    @Test
    void loadsInParallelInMode1() {
        IC7495 chip = new IC7495();
        Level[] pins = ChipTestSupport.floatingPins(chip);
        pins[6] = Level.HIGH; // MODE = 1
        pins[2] = Level.HIGH; // A
        pins[3] = Level.LOW;  // B
        pins[4] = Level.LOW;  // C
        pins[5] = Level.HIGH; // D

        ChipTestSupport.pulse(chip, pins, CLK_SHIFT); // shift clock is ignored in mode 1
        assertEquals("0000", outputs(chip, pins));

        ChipTestSupport.pulse(chip, pins, CLK_LOAD);
        assertEquals("1001", outputs(chip, pins));
    }
}
