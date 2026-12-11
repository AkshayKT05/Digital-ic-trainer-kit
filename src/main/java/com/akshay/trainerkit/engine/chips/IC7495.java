package com.akshay.trainerkit.engine.chips;

import com.akshay.trainerkit.engine.Level;
import com.akshay.trainerkit.engine.SequentialChip;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 7495: 4-bit shift register with parallel load (shift right / parallel in).
 *
 * <p>Both clocks act on the <b>falling</b> edge. The MODE pin decides which clock is used:
 * <ul>
 *   <li>MODE = 0: <b>shift right</b> on CLK1. QA ← SER, QB ← QA, QC ← QB, QD ← QC.</li>
 *   <li>MODE = 1: <b>parallel load</b> on CLK2. QA ← A, QB ← B, QC ← C, QD ← D.</li>
 * </ul>
 * A shift <em>left</em> is done with wires, as in the lab: MODE = 1 and connect QD→C,
 * QC→B, QB→A, and feed the serial input into D.
 *
 * <p>Pinout (SN7495A datasheet), Vcc = 14, GND = 7:
 * <pre>
 *   1 SER   2 A     3 B     4 C     5 D     6 MODE  7 GND
 *   8 CLK2  9 CLK1 10 QD   11 QC   12 QB   13 QA   14 Vcc
 * </pre>
 */
public class IC7495 extends SequentialChip {

    private static final int SERIAL_IN = 1;
    private static final int MODE = 6;
    private static final int CLK_LOAD = 8;   // "clock 2", used when MODE = 1
    private static final int CLK_SHIFT = 9;  // "clock 1", used when MODE = 0

    // Index 0 = QA ... 3 = QD.
    private static final int[] PARALLEL_IN = {2, 3, 4, 5};
    private static final int[] OUTPUTS = {13, 12, 11, 10};
    private static final String[] BITS = {"QA", "QB", "QC", "QD"};

    public IC7495() {
        super("7495", "4-bit shift register", 14, 14, 7, CLK_SHIFT, CLK_LOAD);
        for (String bit : BITS) {
            setBit(bit, false);
        }
    }

    @Override
    public Set<Integer> getOutputPins() {
        return Set.of(13, 12, 11, 10);
    }

    @Override
    public Map<Integer, Level> evaluate(Level[] pins) {
        Map<Integer, Level> outputs = new HashMap<>();
        for (int i = 0; i < 4; i++) {
            outputs.put(OUTPUTS[i], Level.of(getBit(BITS[i])));
        }
        return outputs;
    }

    @Override
    protected void onClockEdge(int clockPin, boolean rising, Level[] pins) {
        if (rising) {
            return; // only HIGH → LOW counts
        }
        boolean parallelMode = pins[MODE].readsAsHighTtl();

        if (clockPin == CLK_SHIFT && !parallelMode) {
            // Shift right. Go from QD down to QB so each stage copies the OLD value
            // of the stage before it (going the other way would copy QA into every stage).
            for (int i = 3; i >= 1; i--) {
                setBit(BITS[i], getBit(BITS[i - 1]));
            }
            setBit(BITS[0], pins[SERIAL_IN].readsAsHighTtl());
        } else if (clockPin == CLK_LOAD && parallelMode) {
            for (int i = 0; i < 4; i++) {
                setBit(BITS[i], pins[PARALLEL_IN[i]].readsAsHighTtl());
            }
        }
        // The other clock is ignored in the current mode.
    }

    // ---- Pin diagram ----------------------------------------------------------------

    /** Datasheet pin names, pin 1 first. A leading "/" means active LOW (drawn with a bar). */
    private static final List<String> PIN_LABELS = List.of(
            "SER", "A", "B", "C", "D", "MODE", "GND",                // pins 1-7
            "CLK2", "CLK1", "QD", "QC", "QB", "QA", "VCC");

    @Override
    public List<String> getPinLabels() {
        return PIN_LABELS;
    }
}
