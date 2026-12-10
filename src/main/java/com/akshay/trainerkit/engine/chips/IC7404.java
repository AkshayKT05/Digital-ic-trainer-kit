package com.akshay.trainerkit.engine.chips;

import com.akshay.trainerkit.engine.Chip;
import com.akshay.trainerkit.engine.Level;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * 7404: hex inverter (six NOT gates).
 * Gates: 1→2, 3→4, 5→6, 9→8, 11→10, 13→12.
 */
public class IC7404 extends Chip {

    /** Each row is {input, output}. */
    private static final int[][] LAYOUT = {
        {1, 2},
        {3, 4},
        {5, 6},
        {9, 8},
        {11, 10},
        {13, 12},
    };

    public IC7404() {
        super("7404", "Hex inverter (NOT)", 14, 14, 7);
    }

    @Override
    public Set<Integer> getOutputPins() {
        Set<Integer> outputs = new HashSet<>();
        for (int[] g : LAYOUT) {
            outputs.add(g[1]);
        }
        return outputs;
    }

    @Override
    public Map<Integer, Level> evaluate(Level[] pins) {
        Map<Integer, Level> outputs = new HashMap<>();
        for (int[] g : LAYOUT) {
            boolean in = pins[g[0]].readsAsHighTtl();
            outputs.put(g[1], Level.of(!in));
        }
        return outputs;
    }
}
