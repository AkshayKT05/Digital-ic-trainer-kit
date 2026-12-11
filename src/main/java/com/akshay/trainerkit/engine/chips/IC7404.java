package com.akshay.trainerkit.engine.chips;

import com.akshay.trainerkit.engine.Chip;
import com.akshay.trainerkit.engine.Level;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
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

    /** Pin names worked out from LAYOUT: gate 1 is 1A → 1Y, gate 2 is 2A → 2Y, ... */
    @Override
    public List<String> getPinLabels() {
        String[] labels = new String[getPinCount() + 1]; // index 0 unused, like pins[]
        for (int g = 0; g < LAYOUT.length; g++) {
            labels[LAYOUT[g][0]] = (g + 1) + "A";
            labels[LAYOUT[g][1]] = (g + 1) + "Y";
        }
        labels[getVccPin()] = "VCC";
        labels[getGndPin()] = "GND";
        return Arrays.asList(labels).subList(1, labels.length);
    }
}
