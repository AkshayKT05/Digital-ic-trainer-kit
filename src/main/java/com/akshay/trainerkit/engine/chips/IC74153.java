package com.akshay.trainerkit.engine.chips;

import com.akshay.trainerkit.engine.Chip;
import com.akshay.trainerkit.engine.Level;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 74153: dual 4-to-1 line multiplexer.
 *
 * <p>Two multiplexers that share the select inputs B A (B is worth 2, A 1). Each one has
 * its own data inputs C0..C3, output Y and active-LOW strobe G̅. A disabled half
 * (G̅ HIGH) gives Y = 0.
 *
 * <p>Pinout (SN74153 datasheet), Vcc = 16, GND = 8:
 * <pre>
 *   1 1G̅    2 B     3 1C3   4 1C2   5 1C1   6 1C0   7 1Y    8 GND
 *   9 2Y   10 2C0  11 2C1  12 2C2  13 2C3  14 A    15 2G̅   16 Vcc
 * </pre>
 */
public class IC74153 extends Chip {

    private static final int SELECT_A = 14;
    private static final int SELECT_B = 2;

    /** Each row is one half: {strobe, C0, C1, C2, C3, output Y}. */
    private static final int[][] LAYOUT = {
        {1, 6, 5, 4, 3, 7},
        {15, 10, 11, 12, 13, 9},
    };

    public IC74153() {
        super("74153", "Dual 4-to-1 multiplexer", 16, 16, 8);
    }

    @Override
    public Set<Integer> getOutputPins() {
        Set<Integer> outputs = new HashSet<>();
        for (int[] half : LAYOUT) {
            outputs.add(half[5]);
        }
        return outputs;
    }

    @Override
    public Map<Integer, Level> evaluate(Level[] pins) {
        int select = 0;
        if (pins[SELECT_A].readsAsHighTtl()) {
            select += 1;
        }
        if (pins[SELECT_B].readsAsHighTtl()) {
            select += 2;
        }

        Map<Integer, Level> outputs = new HashMap<>();
        for (int[] half : LAYOUT) {
            boolean disabled = pins[half[0]].readsAsHighTtl(); // strobe is active LOW
            // Data input Cn is in column 1 + n of the row.
            boolean y = !disabled && pins[half[1 + select]].readsAsHighTtl();
            outputs.put(half[5], Level.of(y));
        }
        return outputs;
    }

    // ---- Pin diagram ----------------------------------------------------------------

    /** Datasheet pin names, pin 1 first. A leading "/" means active LOW (drawn with a bar). */
    private static final List<String> PIN_LABELS = List.of(
            "/1G", "B", "1C3", "1C2", "1C1", "1C0", "1Y", "GND",      // pins 1-8
            "2Y", "2C0", "2C1", "2C2", "2C3", "A", "/2G", "VCC");

    @Override
    public List<String> getPinLabels() {
        return PIN_LABELS;
    }
}
