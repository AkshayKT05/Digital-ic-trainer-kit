package com.akshay.trainerkit.engine.chips;

import com.akshay.trainerkit.engine.Level;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IC74151Test {

    private static final int[] DATA_PINS = {4, 3, 2, 1, 15, 14, 13, 12}; // D0..D7

    /** Sets C B A (pins 9, 10, 11) to the binary digits of select. */
    private static void writeSelect(Level[] pins, int select) {
        pins[11] = Level.of((select & 1) != 0); // A
        pins[10] = Level.of((select & 2) != 0); // B
        pins[9] = Level.of((select & 4) != 0);  // C
    }

    @Test
    void selectsEachDataInput() {
        IC74151 chip = new IC74151();
        for (int select = 0; select < 8; select++) {
            for (boolean value : new boolean[] {false, true}) {
                Level[] pins = ChipTestSupport.floatingPins(chip);
                pins[7] = Level.LOW; // strobe active
                // Every other input gets the opposite value, so picking the wrong one shows up.
                for (int d = 0; d < 8; d++) {
                    pins[DATA_PINS[d]] = Level.of(d == select ? value : !value);
                }
                writeSelect(pins, select);

                Map<Integer, Level> out = chip.evaluate(pins);

                assertEquals(Level.of(value), out.get(5), "Y for select " + select);
                assertEquals(Level.of(!value), out.get(6), "W for select " + select);
            }
        }
    }

    @Test
    void strobeHighDisablesTheChip() {
        IC74151 chip = new IC74151();
        Level[] pins = ChipTestSupport.floatingPins(chip);
        pins[7] = Level.HIGH;
        pins[4] = Level.HIGH; // D0 = 1, select = 0
        writeSelect(pins, 0);

        Map<Integer, Level> out = chip.evaluate(pins);

        assertEquals(Level.LOW, out.get(5));
        assertEquals(Level.HIGH, out.get(6));
    }
}
