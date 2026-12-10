package com.akshay.trainerkit.engine.chips;

import com.akshay.trainerkit.engine.Level;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IC74138Test {

    private static final int[] OUTPUT_PINS = {15, 14, 13, 12, 11, 10, 9, 7}; // Y0..Y7

    private static Level[] enabledPins(IC74138 chip, int input) {
        Level[] pins = ChipTestSupport.floatingPins(chip);
        pins[6] = Level.HIGH; // G1
        pins[4] = Level.LOW;  // G2A
        pins[5] = Level.LOW;  // G2B
        pins[1] = Level.of((input & 1) != 0); // A
        pins[2] = Level.of((input & 2) != 0); // B
        pins[3] = Level.of((input & 4) != 0); // C
        return pins;
    }

    @Test
    void onlyTheSelectedOutputGoesLow() {
        IC74138 chip = new IC74138();
        for (int input = 0; input < 8; input++) {
            Map<Integer, Level> out = chip.evaluate(enabledPins(chip, input));
            for (int n = 0; n < 8; n++) {
                Level expected = (n == input) ? Level.LOW : Level.HIGH;
                assertEquals(expected, out.get(OUTPUT_PINS[n]), "Y" + n + " for input " + input);
            }
        }
    }

    @Test
    void anyDisabledEnableMakesAllOutputsHigh() {
        IC74138 chip = new IC74138();
        int[][] disable = {{6, 0}, {4, 1}, {5, 1}}; // {pin, level that disables}
        for (int[] d : disable) {
            Level[] pins = enabledPins(chip, 3);
            pins[d[0]] = Level.of(d[1] == 1);

            Map<Integer, Level> out = chip.evaluate(pins);

            for (int pin : OUTPUT_PINS) {
                assertEquals(Level.HIGH, out.get(pin), "pin " + pin + " with enable pin " + d[0] + " off");
            }
        }
    }
}
