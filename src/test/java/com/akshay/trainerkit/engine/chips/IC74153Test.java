package com.akshay.trainerkit.engine.chips;

import com.akshay.trainerkit.engine.Level;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IC74153Test {

    /** Each row: {strobe, C0, C1, C2, C3, Y}. */
    private static final int[][] HALVES = {
        {1, 6, 5, 4, 3, 7},
        {15, 10, 11, 12, 13, 9},
    };

    @Test
    void eachHalfSelectsTheRightInput() {
        IC74153 chip = new IC74153();
        for (int[] half : HALVES) {
            for (int select = 0; select < 4; select++) {
                for (boolean value : new boolean[] {false, true}) {
                    Level[] pins = ChipTestSupport.floatingPins(chip);
                    pins[half[0]] = Level.LOW; // enabled
                    for (int c = 0; c < 4; c++) {
                        pins[half[1 + c]] = Level.of(c == select ? value : !value);
                    }
                    pins[14] = Level.of((select & 1) != 0); // A
                    pins[2] = Level.of((select & 2) != 0);  // B

                    Map<Integer, Level> out = chip.evaluate(pins);

                    assertEquals(Level.of(value), out.get(half[5]),
                            "Y on pin " + half[5] + " for select " + select);
                }
            }
        }
    }

    @Test
    void strobeHighForcesOutputLow() {
        IC74153 chip = new IC74153();
        Level[] pins = ChipTestSupport.floatingPins(chip); // all data inputs float = 1
        pins[1] = Level.HIGH;  // half 1 disabled
        pins[15] = Level.LOW;  // half 2 enabled

        Map<Integer, Level> out = chip.evaluate(pins);

        assertEquals(Level.LOW, out.get(7));
        assertEquals(Level.HIGH, out.get(9));
    }
}
