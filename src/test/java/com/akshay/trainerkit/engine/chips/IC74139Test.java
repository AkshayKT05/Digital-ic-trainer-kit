package com.akshay.trainerkit.engine.chips;

import com.akshay.trainerkit.engine.Level;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IC74139Test {

    /** Each row: {enable G̅, A, B, Y0, Y1, Y2, Y3}. */
    private static final int[][] DECODERS = {
        {1, 2, 3, 4, 5, 6, 7},
        {15, 14, 13, 12, 11, 10, 9},
    };

    @Test
    void eachDecoderDrivesOneOutputLow() {
        IC74139 chip = new IC74139();
        for (int[] dec : DECODERS) {
            for (int input = 0; input < 4; input++) {
                Level[] pins = ChipTestSupport.floatingPins(chip);
                pins[dec[0]] = Level.LOW;
                pins[dec[1]] = Level.of((input & 1) != 0);
                pins[dec[2]] = Level.of((input & 2) != 0);

                Map<Integer, Level> out = chip.evaluate(pins);

                for (int n = 0; n < 4; n++) {
                    Level expected = (n == input) ? Level.LOW : Level.HIGH;
                    assertEquals(expected, out.get(dec[3 + n]),
                            "pin " + dec[3 + n] + " for input " + input);
                }
            }
        }
    }

    @Test
    void enableHighMakesAllOutputsHigh() {
        IC74139 chip = new IC74139();
        Level[] pins = ChipTestSupport.floatingPins(chip); // enables float = HIGH = disabled
        Map<Integer, Level> out = chip.evaluate(pins);
        for (int[] dec : DECODERS) {
            for (int n = 0; n < 4; n++) {
                assertEquals(Level.HIGH, out.get(dec[3 + n]));
            }
        }
    }
}
