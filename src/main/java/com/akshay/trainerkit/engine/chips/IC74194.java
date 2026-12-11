package com.akshay.trainerkit.engine.chips;

import com.akshay.trainerkit.engine.Level;
import com.akshay.trainerkit.engine.SequentialChip;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 74194: 4-bit bidirectional universal shift register.
 *
 * <p>On every <b>rising</b> clock edge it does one of four things, chosen by S1 S0:
 * <pre>
 *   S1 S0 | action
 *    0  0 | hold (do nothing)
 *    0  1 | shift right: QA ← SR, QB ← QA, QC ← QB, QD ← QC
 *    1  0 | shift left:  QD ← SL, QC ← QD, QB ← QC, QA ← QB
 *    1  1 | parallel load: QA ← A, QB ← B, QC ← C, QD ← D
 * </pre>
 * CLR̅ is active LOW and clears all four outputs at once, without the clock.
 *
 * <p>Pinout (SN74194 datasheet), Vcc = 16, GND = 8:
 * <pre>
 *   1 CLR̅   2 SR    3 A     4 B     5 C     6 D     7 SL    8 GND
 *   9 S0   10 S1   11 CLK  12 QD   13 QC   14 QB   15 QA   16 Vcc
 * </pre>
 */
public class IC74194 extends SequentialChip {

    private static final int CLEAR = 1;
    private static final int SERIAL_RIGHT = 2;
    private static final int SERIAL_LEFT = 7;
    private static final int S0 = 9;
    private static final int S1 = 10;
    private static final int CLK = 11;

    // Index 0 = QA ... 3 = QD.
    private static final int[] PARALLEL_IN = {3, 4, 5, 6};
    private static final int[] OUTPUTS = {15, 14, 13, 12};
    private static final String[] BITS = {"QA", "QB", "QC", "QD"};

    public IC74194() {
        super("74194", "4-bit universal shift register", 16, 16, 8, CLK);
        for (String bit : BITS) {
            setBit(bit, false);
        }
    }

    @Override
    public Set<Integer> getOutputPins() {
        return Set.of(15, 14, 13, 12);
    }

    @Override
    public Map<Integer, Level> evaluate(Level[] pins) {
        boolean clear = !pins[CLEAR].readsAsHighTtl(); // active LOW
        Map<Integer, Level> outputs = new HashMap<>();
        for (int i = 0; i < 4; i++) {
            outputs.put(OUTPUTS[i], Level.of(!clear && getBit(BITS[i])));
        }
        return outputs;
    }

    @Override
    protected void onClockEdge(int clockPin, boolean rising, Level[] pins) {
        if (!rising) {
            return; // only LOW → HIGH counts
        }
        boolean s0 = pins[S0].readsAsHighTtl();
        boolean s1 = pins[S1].readsAsHighTtl();

        if (s1 && s0) {
            // Parallel load.
            for (int i = 0; i < 4; i++) {
                setBit(BITS[i], pins[PARALLEL_IN[i]].readsAsHighTtl());
            }
        } else if (!s1 && s0) {
            // Shift right (towards QD). Work from QD backwards so we copy OLD values.
            for (int i = 3; i >= 1; i--) {
                setBit(BITS[i], getBit(BITS[i - 1]));
            }
            setBit(BITS[0], pins[SERIAL_RIGHT].readsAsHighTtl());
        } else if (s1) {
            // Shift left (towards QA). Work from QA forwards so we copy OLD values.
            for (int i = 0; i <= 2; i++) {
                setBit(BITS[i], getBit(BITS[i + 1]));
            }
            setBit(BITS[3], pins[SERIAL_LEFT].readsAsHighTtl());
        }
        // S1 = S0 = 0: hold.
    }

    @Override
    protected void applyAsyncInputs(Level[] pins) {
        if (!pins[CLEAR].readsAsHighTtl()) {
            for (String bit : BITS) {
                setBit(bit, false);
            }
        }
    }

    // ---- Pin diagram ----------------------------------------------------------------

    /** Datasheet pin names, pin 1 first. A leading "/" means active LOW (drawn with a bar). */
    private static final List<String> PIN_LABELS = List.of(
            "/CLR", "SR", "A", "B", "C", "D", "SL", "GND",            // pins 1-8
            "S0", "S1", "CLK", "QD", "QC", "QB", "QA", "VCC");

    @Override
    public List<String> getPinLabels() {
        return PIN_LABELS;
    }
}
