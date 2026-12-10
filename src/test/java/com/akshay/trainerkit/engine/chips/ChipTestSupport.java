package com.akshay.trainerkit.engine.chips;

import com.akshay.trainerkit.engine.Chip;
import com.akshay.trainerkit.engine.Level;
import com.akshay.trainerkit.engine.SequentialChip;

import java.util.Arrays;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Small helpers shared by the IC truth-table tests. */
final class ChipTestSupport {

    private ChipTestSupport() {
    }

    /** A pin array for the chip with every pin FLOAT (index 0 unused). */
    static Level[] floatingPins(Chip chip) {
        Level[] pins = new Level[chip.getPinCount() + 1];
        Arrays.fill(pins, Level.FLOAT);
        return pins;
    }

    /**
     * Checks all four gates of a 2-input chip against a truth table.
     *
     * @param layout   rows of {inputA, inputB, output}
     * @param expected outputs for inputs (A,B) = 00, 01, 10, 11, in that order
     */
    static void assertTwoInputTruthTable(Chip chip, int[][] layout, boolean[] expected) {
        boolean[][] inputs = {{false, false}, {false, true}, {true, false}, {true, true}};
        for (int row = 0; row < inputs.length; row++) {
            for (int[] gate : layout) {
                Level[] pins = floatingPins(chip);
                pins[gate[0]] = Level.of(inputs[row][0]);
                pins[gate[1]] = Level.of(inputs[row][1]);

                Map<Integer, Level> out = chip.evaluate(pins);

                assertEquals(Level.of(expected[row]), out.get(gate[2]),
                        chip.getId() + " gate on pins " + gate[0] + "," + gate[1] + "→" + gate[2]
                                + " with inputs " + inputs[row][0] + "," + inputs[row][1]);
            }
        }
    }

    /**
     * Sets a clock pin and lets a sequential chip react, like the simulator does after
     * the circuit has settled. Call it with LOW then HIGH for a rising edge.
     */
    static void setClock(SequentialChip chip, Level[] pins, int clockPin, Level level) {
        pins[clockPin] = level;
        chip.update(pins);
    }

    /** A full clock pulse LOW → HIGH → LOW, so the chip sees both a rising and a falling edge. */
    static void pulse(SequentialChip chip, Level[] pins, int clockPin) {
        setClock(chip, pins, clockPin, Level.LOW);
        setClock(chip, pins, clockPin, Level.HIGH);
        setClock(chip, pins, clockPin, Level.LOW);
    }
}
