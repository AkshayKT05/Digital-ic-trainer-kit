package com.akshay.trainerkit.engine.chips;

import com.akshay.trainerkit.engine.Chip;
import com.akshay.trainerkit.engine.Level;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 7483: 4-bit binary full adder with fast carry.
 *
 * <p>Adds two 4-bit numbers A (A4 A3 A2 A1) and B (B4 B3 B2 B1) plus a carry-in C0,
 * giving a 4-bit sum (Σ4 Σ3 Σ2 Σ1) and a carry-out C4. Bit 1 is the least significant bit.
 *
 * <p>Pinout (SN7483A datasheet). Note the unusual power pins: <b>Vcc = 5, GND = 12</b>.
 * <pre>
 *   1 A4    2 Σ3    3 A3    4 B3    5 Vcc   6 Σ2    7 B2    8 A2
 *   9 Σ1   10 A1   11 B1   12 GND  13 C0   14 C4   15 Σ4   16 B4
 * </pre>
 */
public class IC7483 extends Chip {

    // Pins of each bit, index 0 = bit 1 (least significant) ... index 3 = bit 4.
    private static final int[] A_PINS = {10, 8, 3, 1};
    private static final int[] B_PINS = {11, 7, 4, 16};
    private static final int[] SUM_PINS = {9, 6, 2, 15};
    private static final int CARRY_IN_PIN = 13;
    private static final int CARRY_OUT_PIN = 14;

    public IC7483() {
        super("7483", "4-bit binary full adder", 16, 5, 12);
    }

    @Override
    public Set<Integer> getOutputPins() {
        return Set.of(SUM_PINS[0], SUM_PINS[1], SUM_PINS[2], SUM_PINS[3], CARRY_OUT_PIN);
    }

    @Override
    public Map<Integer, Level> evaluate(Level[] pins) {
        // Read A and B as ordinary numbers 0..15. Bit i is worth 2^i (1, 2, 4, 8).
        int a = readNumber(pins, A_PINS);
        int b = readNumber(pins, B_PINS);
        int carryIn = pins[CARRY_IN_PIN].readsAsHighTtl() ? 1 : 0;

        int total = a + b + carryIn; // 0..31, so it fits in 5 bits

        Map<Integer, Level> outputs = new HashMap<>();
        for (int bit = 0; bit < 4; bit++) {
            boolean bitIsSet = ((total >> bit) & 1) == 1;
            outputs.put(SUM_PINS[bit], Level.of(bitIsSet));
        }
        // The 5th bit (worth 16) is the carry-out.
        outputs.put(CARRY_OUT_PIN, Level.of(total >= 16));
        return outputs;
    }

    /** Turns four input pins into a number, e.g. pins HIGH,LOW,HIGH,LOW → 0b0101 = 5. */
    private static int readNumber(Level[] pins, int[] bitPins) {
        int value = 0;
        for (int bit = 0; bit < 4; bit++) {
            if (pins[bitPins[bit]].readsAsHighTtl()) {
                value += 1 << bit; // 1 << bit is 2 to the power of bit
            }
        }
        return value;
    }

    // ---- Pin diagram ----------------------------------------------------------------

    /** Datasheet pin names, pin 1 first. A leading "/" means active LOW (drawn with a bar). */
    private static final List<String> PIN_LABELS = List.of(
            "A4", "Σ3", "A3", "B3", "VCC", "Σ2", "B2", "A2",       // pins 1-8
            "Σ1", "A1", "B1", "GND", "C0", "C4", "Σ4", "B4");

    @Override
    public List<String> getPinLabels() {
        return PIN_LABELS;
    }
}
