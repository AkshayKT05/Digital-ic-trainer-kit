package com.akshay.trainerkit.engine.chips;

import com.akshay.trainerkit.engine.Level;
import com.akshay.trainerkit.engine.SequentialChip;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 7476: dual JK flip-flop with preset and clear.
 *
 * <p>The outputs change on the <b>falling</b> clock edge (HIGH → LOW), using J and K:
 * <pre>
 *   J K  | Q next
 *   0 0  | Q        (hold)
 *   0 1  | 0        (reset)
 *   1 0  | 1        (set)
 *   1 1  | not Q    (toggle)
 * </pre>
 * PR̅ and CLR̅ are active LOW and work without the clock, like on the 7474.
 *
 * <p>Simplification: the original 7476 is a "master-slave" chip whose master already
 * listens while the clock is HIGH. We model it like the 74LS76 (J and K read at the
 * falling edge), which is how it is taught in the lab and gives the same results as long
 * as J and K do not change while the clock is HIGH.
 *
 * <p>Pinout (SN7476 datasheet). Note the unusual power pins: <b>Vcc = 5, GND = 13</b>.
 * <pre>
 *   1 1CLK  2 1PR̅   3 1CLR̅  4 1J    5 Vcc   6 2CLK  7 2PR̅   8 2CLR̅
 *   9 2J   10 2Q̅   11 2Q   12 2K   13 GND  14 1Q̅   15 1Q   16 1K
 * </pre>
 */
public class IC7476 extends SequentialChip {

    // Column numbers inside one LAYOUT row.
    private static final int CLK = 0;
    private static final int PR = 1;
    private static final int CLR = 2;
    private static final int J = 3;
    private static final int K = 4;
    private static final int Q = 5;
    private static final int Q_BAR = 6;

    /** Each row is one flip-flop: {CLK, PR̅, CLR̅, J, K, Q, Q̅}. */
    private static final int[][] LAYOUT = {
        {1, 2, 3, 4, 16, 15, 14},
        {6, 7, 8, 9, 12, 11, 10},
    };

    public IC7476() {
        super("7476", "Dual JK flip-flop (-ve edge)", 16, 5, 13, 1, 6);
        setBit("Q1", false);
        setBit("Q2", false);
    }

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
            boolean preset = !pins[row[PR]].readsAsHighTtl();
            boolean clear = !pins[row[CLR]].readsAsHighTtl();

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
        if (rising) {
            return; // this chip only reacts to HIGH → LOW
        }
        for (int ff = 0; ff < LAYOUT.length; ff++) {
            int[] row = LAYOUT[ff];
            if (row[CLK] != clockPin) {
                continue;
            }
            boolean j = pins[row[J]].readsAsHighTtl();
            boolean k = pins[row[K]].readsAsHighTtl();
            boolean q = getBit(bitName(ff));

            if (j && k) {
                q = !q;        // toggle
            } else if (j) {
                q = true;      // set
            } else if (k) {
                q = false;     // reset
            }
            // J = K = 0: hold, q stays the same
            setBit(bitName(ff), q);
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
        }
    }

    // ---- Pin diagram ----------------------------------------------------------------

    /** Datasheet pin names, pin 1 first. A leading "/" means active LOW (drawn with a bar). */
    private static final List<String> PIN_LABELS = List.of(
            "1CLK", "/1PR", "/1CLR", "1J", "VCC", "2CLK", "/2PR", "/2CLR", // pins 1-8
            "2J", "/2Q", "2Q", "2K", "GND", "/1Q", "1Q", "1K");

    @Override
    public List<String> getPinLabels() {
        return PIN_LABELS;
    }
}
