package com.akshay.trainerkit.engine.chips;

import com.akshay.trainerkit.engine.Level;
import com.akshay.trainerkit.engine.SequentialChip;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 7474: dual D flip-flop, positive-edge triggered, with preset and clear.
 *
 * <ul>
 *   <li>On a <b>rising</b> clock edge (LOW → HIGH), Q takes the value of D.</li>
 *   <li>PR̅ (preset) and CLR̅ (clear) are active LOW and work without the clock:
 *       PR̅ = 0 forces Q = 1, CLR̅ = 0 forces Q = 0. Both LOW at once is not allowed;
 *       the real chip then makes Q and Q̅ both HIGH, and so do we.</li>
 *   <li>Left floating, PR̅ and CLR̅ read HIGH (TTL rule), so they are inactive.</li>
 * </ul>
 *
 * <p>Pinout (SN7474 datasheet), Vcc = 14, GND = 7:
 * <pre>
 *   1 1CLR̅  2 1D    3 1CLK  4 1PR̅   5 1Q    6 1Q̅    7 GND
 *   8 2Q̅    9 2Q   10 2PR̅  11 2CLK 12 2D   13 2CLR̅  14 Vcc
 * </pre>
 */
public class IC7474 extends SequentialChip {

    // Column numbers inside one LAYOUT row, so the code below reads like the pin names.
    private static final int CLR = 0;
    private static final int D = 1;
    private static final int CLK = 2;
    private static final int PR = 3;
    private static final int Q = 4;
    private static final int Q_BAR = 5;

    /** Each row is one flip-flop: {CLR̅, D, CLK, PR̅, Q, Q̅}. */
    private static final int[][] LAYOUT = {
        {1, 2, 3, 4, 5, 6},
        {13, 12, 11, 10, 9, 8},
    };

    public IC7474() {
        super("7474", "Dual D flip-flop (+ve edge)", 14, 14, 7, 3, 11);
        setBit("Q1", false);
        setBit("Q2", false);
    }

    /** Memory bit name of flip-flop number ff (0 or 1). */
    private static String bitName(int ff) {
        return "Q" + (ff + 1);
    }

    @Override
    public Set<Integer> getOutputPins() {
        Set<Integer> outputs = new HashSet<>();
        for (int[] ff : LAYOUT) {
            outputs.add(ff[Q]);
            outputs.add(ff[Q_BAR]);
        }
        return outputs;
    }

    @Override
    public Map<Integer, Level> evaluate(Level[] pins) {
        Map<Integer, Level> outputs = new HashMap<>();
        for (int ff = 0; ff < LAYOUT.length; ff++) {
            int[] row = LAYOUT[ff];
            boolean preset = !pins[row[PR]].readsAsHighTtl();  // active LOW
            boolean clear = !pins[row[CLR]].readsAsHighTtl();  // active LOW

            boolean q;
            boolean qBar;
            if (preset && clear) {
                q = true;     // forbidden input: both outputs HIGH
                qBar = true;
            } else if (preset) {
                q = true;
                qBar = false;
            } else if (clear) {
                q = false;
                qBar = true;
            } else {
                q = getBit(bitName(ff));
                qBar = !q;
            }
            outputs.put(row[Q], Level.of(q));
            outputs.put(row[Q_BAR], Level.of(qBar));
        }
        return outputs;
    }

    @Override
    protected void onClockEdge(int clockPin, boolean rising, Level[] pins) {
        if (!rising) {
            return; // this chip only reacts to LOW → HIGH
        }
        for (int ff = 0; ff < LAYOUT.length; ff++) {
            if (LAYOUT[ff][CLK] == clockPin) {
                setBit(bitName(ff), pins[LAYOUT[ff][D]].readsAsHighTtl());
            }
        }
    }

    @Override
    protected void applyAsyncInputs(Level[] pins) {
        for (int ff = 0; ff < LAYOUT.length; ff++) {
            boolean preset = !pins[LAYOUT[ff][PR]].readsAsHighTtl();
            boolean clear = !pins[LAYOUT[ff][CLR]].readsAsHighTtl();
            if (preset && !clear) {
                setBit(bitName(ff), true);
            } else if (clear && !preset) {
                setBit(bitName(ff), false);
            }
            // Both active: outputs are forced HIGH in evaluate(); the memory is left alone.
        }
    }

    // ---- Pin diagram ----------------------------------------------------------------

    /** Datasheet pin names, pin 1 first. A leading "/" means active LOW (drawn with a bar). */
    private static final List<String> PIN_LABELS = List.of(
            "/1CLR", "1D", "1CLK", "/1PR", "1Q", "/1Q", "GND",        // pins 1-7
            "/2Q", "2Q", "/2PR", "2CLK", "2D", "/2CLR", "VCC");

    @Override
    public List<String> getPinLabels() {
        return PIN_LABELS;
    }
}
