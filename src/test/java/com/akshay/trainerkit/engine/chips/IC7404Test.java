package com.akshay.trainerkit.engine.chips;

import com.akshay.trainerkit.engine.Level;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IC7404Test {

    /** {input, output} for all six inverters, from the datasheet. */
    private static final int[][] GATES = {{1, 2}, {3, 4}, {5, 6}, {9, 8}, {11, 10}, {13, 12}};

    @Test
    void notTruthTable() {
        IC7404 chip = new IC7404();
        for (int[] gate : GATES) {
            Level[] pins = ChipTestSupport.floatingPins(chip);

            pins[gate[0]] = Level.LOW;
            Map<Integer, Level> out = chip.evaluate(pins);
            assertEquals(Level.HIGH, out.get(gate[1]), "NOT 0 on pin " + gate[0]);

            pins[gate[0]] = Level.HIGH;
            out = chip.evaluate(pins);
            assertEquals(Level.LOW, out.get(gate[1]), "NOT 1 on pin " + gate[0]);
        }
    }
}
