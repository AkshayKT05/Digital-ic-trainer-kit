package com.akshay.trainerkit.engine;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Helper base class for the 14-pin "quad 2-input gate" chips (7400, 7402, 7408, 7432, 7486).
 *
 * <p>All of them contain four identical gates. A subclass only has to say
 * <ol>
 *   <li>where the gates are (the pin layout), and</li>
 *   <li>what one gate does ({@link #gate(boolean, boolean)}).</li>
 * </ol>
 */
public abstract class QuadGateChip extends Chip {

    /**
     * Pin layout used by 7400, 7408, 7432 and 7486.
     * Each row is {inputA, inputB, output}.
     */
    public static final int[][] STANDARD_LAYOUT = {
        {1, 2, 3},
        {4, 5, 6},
        {9, 10, 8},
        {12, 13, 11},
    };

    /**
     * Pin layout of the 7402 NOR chip. It is different: the output comes first on each side.
     * Each row is {inputA, inputB, output}.
     */
    public static final int[][] NOR_7402_LAYOUT = {
        {2, 3, 1},
        {5, 6, 4},
        {8, 9, 10},
        {11, 12, 13},
    };

    private final int[][] layout;

    protected QuadGateChip(String id, String name, int[][] layout) {
        super(id, name, 14, 14, 7);
        this.layout = layout;
    }

    /** The logic of one gate, e.g. {@code a && b} for AND. */
    protected abstract boolean gate(boolean a, boolean b);

    @Override
    public Set<Integer> getOutputPins() {
        Set<Integer> outputs = new HashSet<>();
        for (int[] g : layout) {
            outputs.add(g[2]);
        }
        return outputs;
    }

    @Override
    public Map<Integer, Level> evaluate(Level[] pins) {
        Map<Integer, Level> outputs = new HashMap<>();
        for (int[] g : layout) {
            boolean a = pins[g[0]].readsAsHighTtl();
            boolean b = pins[g[1]].readsAsHighTtl();
            outputs.put(g[2], Level.of(gate(a, b)));
        }
        return outputs;
    }
}
