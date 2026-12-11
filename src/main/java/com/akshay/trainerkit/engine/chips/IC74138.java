package com.akshay.trainerkit.engine.chips;

import com.akshay.trainerkit.engine.Chip;
import com.akshay.trainerkit.engine.Level;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 74138: 3-to-8 line decoder / demultiplexer.
 *
 * <p>The inputs C B A form a number 0..7 (C is worth 4, B 2, A 1). The output with that
 * number goes LOW and all others stay HIGH: the outputs are <b>active LOW</b>.
 * The chip is enabled only when G1 = 1, G2A̅ = 0 and G2B̅ = 0; otherwise every output is HIGH.
 *
 * <p>Pinout (SN74138 datasheet), Vcc = 16, GND = 8:
 * <pre>
 *   1 A     2 B     3 C     4 G2A̅   5 G2B̅   6 G1    7 Y7    8 GND
 *   9 Y6   10 Y5   11 Y4   12 Y3   13 Y2   14 Y1   15 Y0   16 Vcc
 * </pre>
 */
public class IC74138 extends Chip {

    private static final int INPUT_A = 1;
    private static final int INPUT_B = 2;
    private static final int INPUT_C = 3;
    private static final int ENABLE_G2A = 4; // active LOW
    private static final int ENABLE_G2B = 5; // active LOW
    private static final int ENABLE_G1 = 6;  // active HIGH

    /** OUTPUT_PINS[n] is the pin of output Yn. */
    private static final int[] OUTPUT_PINS = {15, 14, 13, 12, 11, 10, 9, 7};

    public IC74138() {
        super("74138", "3-to-8 decoder", 16, 16, 8);
    }

    @Override
    public Set<Integer> getOutputPins() {
        return Set.of(15, 14, 13, 12, 11, 10, 9, 7);
    }

    @Override
    public Map<Integer, Level> evaluate(Level[] pins) {
        boolean enabled = pins[ENABLE_G1].readsAsHighTtl()
                && !pins[ENABLE_G2A].readsAsHighTtl()
                && !pins[ENABLE_G2B].readsAsHighTtl();

        int selected = 0;
        if (pins[INPUT_A].readsAsHighTtl()) {
            selected += 1;
        }
        if (pins[INPUT_B].readsAsHighTtl()) {
            selected += 2;
        }
        if (pins[INPUT_C].readsAsHighTtl()) {
            selected += 4;
        }

        Map<Integer, Level> outputs = new HashMap<>();
        for (int n = 0; n < OUTPUT_PINS.length; n++) {
            boolean active = enabled && n == selected;
            outputs.put(OUTPUT_PINS[n], Level.of(!active)); // active LOW
        }
        return outputs;
    }

    // ---- Pin diagram ----------------------------------------------------------------

    /** Datasheet pin names, pin 1 first. A leading "/" means active LOW (drawn with a bar). */
    private static final List<String> PIN_LABELS = List.of(
            "A", "B", "C", "/G2A", "/G2B", "G1", "/Y7", "GND",       // pins 1-8
            "/Y6", "/Y5", "/Y4", "/Y3", "/Y2", "/Y1", "/Y0", "VCC");

    @Override
    public List<String> getPinLabels() {
        return PIN_LABELS;
    }
}
