package com.akshay.trainerkit.engine.chips;

import com.akshay.trainerkit.engine.Chip;
import com.akshay.trainerkit.engine.Level;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 74139: dual 2-to-4 line decoder / demultiplexer.
 *
 * <p>Two independent decoders. In each, the inputs B A form a number 0..3 (B is worth 2,
 * A 1) and that output goes LOW; the others stay HIGH (outputs are <b>active LOW</b>).
 * The enable G̅ is active LOW: when it is HIGH, all four outputs are HIGH.
 *
 * <p>Pinout (SN74139 datasheet), Vcc = 16, GND = 8:
 * <pre>
 *   1 1G̅    2 1A    3 1B    4 1Y0   5 1Y1   6 1Y2   7 1Y3   8 GND
 *   9 2Y3  10 2Y2  11 2Y1  12 2Y0  13 2B   14 2A   15 2G̅   16 Vcc
 * </pre>
 */
public class IC74139 extends Chip {

    /** Each row is one decoder: {enable G̅, A, B, Y0, Y1, Y2, Y3}. */
    private static final int[][] LAYOUT = {
        {1, 2, 3, 4, 5, 6, 7},
        {15, 14, 13, 12, 11, 10, 9},
    };

    public IC74139() {
        super("74139", "Dual 2-to-4 decoder", 16, 16, 8);
    }

    @Override
    public Set<Integer> getOutputPins() {
        Set<Integer> outputs = new HashSet<>();
        for (int[] decoder : LAYOUT) {
            for (int n = 0; n < 4; n++) {
                outputs.add(decoder[3 + n]);
            }
        }
        return outputs;
    }

    @Override
    public Map<Integer, Level> evaluate(Level[] pins) {
        Map<Integer, Level> outputs = new HashMap<>();
        for (int[] decoder : LAYOUT) {
            boolean enabled = !pins[decoder[0]].readsAsHighTtl(); // active LOW
            int selected = 0;
            if (pins[decoder[1]].readsAsHighTtl()) {
                selected += 1;
            }
            if (pins[decoder[2]].readsAsHighTtl()) {
                selected += 2;
            }
            for (int n = 0; n < 4; n++) {
                boolean active = enabled && n == selected;
                outputs.put(decoder[3 + n], Level.of(!active)); // active LOW
            }
        }
        return outputs;
    }

    // ---- Pin diagram ----------------------------------------------------------------

    /** Datasheet pin names, pin 1 first. A leading "/" means active LOW (drawn with a bar). */
    private static final List<String> PIN_LABELS = List.of(
            "/1G", "1A", "1B", "/1Y0", "/1Y1", "/1Y2", "/1Y3", "GND", // pins 1-8
            "/2Y3", "/2Y2", "/2Y1", "/2Y0", "2B", "2A", "/2G", "VCC");

    @Override
    public List<String> getPinLabels() {
        return PIN_LABELS;
    }
}
