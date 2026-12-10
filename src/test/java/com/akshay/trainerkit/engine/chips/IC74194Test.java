package com.akshay.trainerkit.engine.chips;

import com.akshay.trainerkit.engine.Level;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IC74194Test {

    private static final int[] OUTPUTS = {15, 14, 13, 12}; // QA..QD
    private static final int CLK = 11;

    private static String outputs(IC74194 chip, Level[] pins) {
        Map<Integer, Level> out = chip.evaluate(pins);
        StringBuilder text = new StringBuilder();
        for (int pin : OUTPUTS) {
            text.append(out.get(pin) == Level.HIGH ? '1' : '0');
        }
        return text.toString();
    }

    private static void setMode(Level[] pins, int s1, int s0) {
        pins[10] = Level.of(s1 == 1);
        pins[9] = Level.of(s0 == 1);
    }

    @Test
    void loadThenShiftRightThenShiftLeftThenHold() {
        IC74194 chip = new IC74194();
        Level[] pins = ChipTestSupport.floatingPins(chip);
        pins[1] = Level.HIGH; // CLR̅ inactive

        // Parallel load A B C D = 1 1 0 0
        setMode(pins, 1, 1);
        pins[3] = Level.HIGH;
        pins[4] = Level.HIGH;
        pins[5] = Level.LOW;
        pins[6] = Level.LOW;
        ChipTestSupport.pulse(chip, pins, CLK);
        assertEquals("1100", outputs(chip, pins));

        // Shift right with SR = 0
        setMode(pins, 0, 1);
        pins[2] = Level.LOW;
        ChipTestSupport.pulse(chip, pins, CLK);
        assertEquals("0110", outputs(chip, pins));

        // Shift left with SL = 1
        setMode(pins, 1, 0);
        pins[7] = Level.HIGH;
        ChipTestSupport.pulse(chip, pins, CLK);
        assertEquals("1101", outputs(chip, pins));

        // Hold
        setMode(pins, 0, 0);
        ChipTestSupport.pulse(chip, pins, CLK);
        assertEquals("1101", outputs(chip, pins));
    }

    @Test
    void reactsOnlyToTheRisingEdge() {
        IC74194 chip = new IC74194();
        Level[] pins = ChipTestSupport.floatingPins(chip); // all float: S1 = S0 = 1 = load 1111
        ChipTestSupport.setClock(chip, pins, CLK, Level.HIGH);
        ChipTestSupport.setClock(chip, pins, CLK, Level.LOW);   // falling: nothing
        assertEquals("0000", outputs(chip, pins));
        ChipTestSupport.setClock(chip, pins, CLK, Level.HIGH);  // rising: load
        assertEquals("1111", outputs(chip, pins));
    }

    @Test
    void clearEmptiesTheRegister() {
        IC74194 chip = new IC74194();
        Level[] pins = ChipTestSupport.floatingPins(chip);
        ChipTestSupport.pulse(chip, pins, CLK); // loads 1111
        assertEquals("1111", outputs(chip, pins));

        pins[1] = Level.LOW;
        chip.update(pins);
        pins[1] = Level.HIGH;
        chip.update(pins);
        assertEquals("0000", outputs(chip, pins));
    }
}
