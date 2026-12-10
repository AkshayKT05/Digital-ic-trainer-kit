package com.akshay.trainerkit.engine.chips;

import com.akshay.trainerkit.engine.Level;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IC7476Test {

    /** Each row: {CLK, PR̅, CLR̅, J, K, Q, Q̅}. */
    private static final int[][] FLIP_FLOPS = {
        {1, 2, 3, 4, 16, 15, 14},
        {6, 7, 8, 9, 12, 11, 10},
    };

    @Test
    void followsTheJkTruthTableOnTheFallingEdge() {
        IC7476 chip = new IC7476();
        for (int[] ff : FLIP_FLOPS) {
            Level[] pins = ChipTestSupport.floatingPins(chip);

            // {J, K, expected Q after the clock pulse}, applied one after another.
            int[][] steps = {
                {1, 0, 1},  // set
                {0, 0, 1},  // hold
                {0, 1, 0},  // reset
                {0, 0, 0},  // hold
                {1, 1, 1},  // toggle
                {1, 1, 0},  // toggle
            };
            for (int[] step : steps) {
                pins[ff[3]] = Level.of(step[0] == 1);
                pins[ff[4]] = Level.of(step[1] == 1);
                ChipTestSupport.pulse(chip, pins, ff[0]);

                Map<Integer, Level> out = chip.evaluate(pins);
                String what = "J=" + step[0] + " K=" + step[1] + " on clock pin " + ff[0];
                assertEquals(Level.of(step[2] == 1), out.get(ff[5]), what);
                assertEquals(Level.of(step[2] == 0), out.get(ff[6]), what);
            }
        }
    }

    @Test
    void risingEdgeAloneDoesNothing() {
        IC7476 chip = new IC7476();
        Level[] pins = ChipTestSupport.floatingPins(chip);
        pins[4] = Level.HIGH;  // J
        pins[16] = Level.LOW;  // K
        ChipTestSupport.setClock(chip, pins, 1, Level.LOW);
        ChipTestSupport.setClock(chip, pins, 1, Level.HIGH);
        assertEquals(Level.LOW, chip.evaluate(pins).get(15));

        ChipTestSupport.setClock(chip, pins, 1, Level.LOW);   // now the falling edge
        assertEquals(Level.HIGH, chip.evaluate(pins).get(15));
    }

    @Test
    void clearOverridesTheClock() {
        IC7476 chip = new IC7476();
        Level[] pins = ChipTestSupport.floatingPins(chip);
        pins[3] = Level.LOW;   // CLR̅1 active; J and K float = 1, so the clock would toggle
        ChipTestSupport.pulse(chip, pins, 1);
        assertEquals(Level.LOW, chip.evaluate(pins).get(15));
    }
}
