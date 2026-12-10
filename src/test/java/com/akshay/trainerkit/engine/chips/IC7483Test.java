package com.akshay.trainerkit.engine.chips;

import com.akshay.trainerkit.engine.Level;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IC7483Test {

    // Same pin tables as the datasheet, index 0 = bit 1 (LSB).
    private static final int[] A_PINS = {10, 8, 3, 1};
    private static final int[] B_PINS = {11, 7, 4, 16};
    private static final int[] SUM_PINS = {9, 6, 2, 15};

    /** Sets four pins to the binary digits of a number 0..15. */
    private static void writeNumber(Level[] pins, int[] bitPins, int value) {
        for (int bit = 0; bit < 4; bit++) {
            pins[bitPins[bit]] = Level.of(((value >> bit) & 1) == 1);
        }
    }

    /** Reads the 4-bit sum plus the carry-out (worth 16) back into a number. */
    private static int readResult(Map<Integer, Level> out) {
        int value = 0;
        for (int bit = 0; bit < 4; bit++) {
            if (out.get(SUM_PINS[bit]) == Level.HIGH) {
                value += 1 << bit;
            }
        }
        if (out.get(14) == Level.HIGH) {
            value += 16;
        }
        return value;
    }

    @Test
    void addsEveryCombination() {
        // The full truth table: 16 × 16 × 2 = 512 cases.
        IC7483 chip = new IC7483();
        for (int a = 0; a < 16; a++) {
            for (int b = 0; b < 16; b++) {
                for (int carryIn = 0; carryIn <= 1; carryIn++) {
                    Level[] pins = ChipTestSupport.floatingPins(chip);
                    writeNumber(pins, A_PINS, a);
                    writeNumber(pins, B_PINS, b);
                    pins[13] = Level.of(carryIn == 1);

                    int result = readResult(chip.evaluate(pins));

                    assertEquals(a + b + carryIn, result, a + " + " + b + " + " + carryIn);
                }
            }
        }
    }

    @Test
    void examplesFromTheLab() {
        IC7483 chip = new IC7483();
        Level[] pins = ChipTestSupport.floatingPins(chip);

        // 5 + 3 = 8 → sum 1000, no carry
        writeNumber(pins, A_PINS, 5);
        writeNumber(pins, B_PINS, 3);
        pins[13] = Level.LOW;
        Map<Integer, Level> out = chip.evaluate(pins);
        assertEquals(Level.HIGH, out.get(15)); // Σ4
        assertEquals(Level.LOW, out.get(2));   // Σ3
        assertEquals(Level.LOW, out.get(6));   // Σ2
        assertEquals(Level.LOW, out.get(9));   // Σ1
        assertEquals(Level.LOW, out.get(14));  // C4

        // 9 + 9 = 18 → sum 0010, carry 1
        writeNumber(pins, A_PINS, 9);
        writeNumber(pins, B_PINS, 9);
        out = chip.evaluate(pins);
        assertEquals(Level.HIGH, out.get(14)); // C4
        assertEquals(Level.HIGH, out.get(6));  // Σ2
    }
}
