package com.akshay.trainerkit.engine.chips;

import com.akshay.trainerkit.engine.Level;
import com.akshay.trainerkit.engine.SequentialChip;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 7493: 4-bit binary counter. Note: Vcc is pin 5 and GND is pin 10.
 *
 * <p>Like the 7490 it is two counters, both counting on the <b>falling</b> edge:
 * <ul>
 *   <li>divide-by-2: clock CKA (pin 14), output QA (pin 12);</li>
 *   <li>divide-by-8: clock CKB (pin 1), outputs QB, QC, QD (pins 9, 8, 11), counting 0..7.</li>
 * </ul>
 * Wire QA to CKB and clock CKA: together they count 0..15 on QD QC QB QA.
 *
 * <p>Reset: R0(1) AND R0(2) HIGH → count 0 (works without a clock). Floating inputs read
 * as HIGH, so connect R0(1)/R0(2) to GND, or the counter stays at 0.
 */
public class IC7493 extends SequentialChip {

    private static final int CKB = 1;
    private static final int R0_1 = 2;
    private static final int R0_2 = 3;
    private static final int QC = 8;
    private static final int QB = 9;
    private static final int QD = 11;
    private static final int QA = 12;
    private static final int CKA = 14;

    public IC7493() {
        super("7493", "4-bit binary counter", 14, 5, 10, CKA, CKB);
        setBit("QA", false);
        setBit("QB", false);
        setBit("QC", false);
        setBit("QD", false);
    }

    @Override
    public Set<Integer> getOutputPins() {
        return Set.of(QA, QB, QC, QD);
    }

    private static boolean resetTo0(Level[] pins) {
        return pins[R0_1].readsAsHighTtl() && pins[R0_2].readsAsHighTtl();
    }

    @Override
    public Map<Integer, Level> evaluate(Level[] pins) {
        boolean reset = resetTo0(pins);
        Map<Integer, Level> outputs = new HashMap<>();
        outputs.put(QA, Level.of(!reset && getBit("QA")));
        outputs.put(QB, Level.of(!reset && getBit("QB")));
        outputs.put(QC, Level.of(!reset && getBit("QC")));
        outputs.put(QD, Level.of(!reset && getBit("QD")));
        return outputs;
    }

    @Override
    protected void onClockEdge(int clockPin, boolean rising, Level[] pins) {
        if (rising) {
            return; // this chip only counts on HIGH → LOW
        }
        if (clockPin == CKA) {
            setBit("QA", !getBit("QA")); // divide by 2: just toggle
        } else if (clockPin == CKB) {
            // Divide by 8: read QD QC QB as a number 0..7 and add one, wrapping 7 → 0.
            int count = (getBit("QB") ? 1 : 0) + (getBit("QC") ? 2 : 0) + (getBit("QD") ? 4 : 0);
            int next = (count + 1) % 8;
            setBit("QB", (next & 1) != 0);
            setBit("QC", (next & 2) != 0);
            setBit("QD", (next & 4) != 0);
        }
    }

    @Override
    protected void applyAsyncInputs(Level[] pins) {
        if (resetTo0(pins)) {
            setBit("QA", false);
            setBit("QB", false);
            setBit("QC", false);
            setBit("QD", false);
        }
    }

    // ---- Pin diagram ----------------------------------------------------------------

    /** Datasheet pin names, pin 1 first. NC = not connected. */
    private static final List<String> PIN_LABELS = List.of(
            "CKB", "R0(1)", "R0(2)", "NC", "VCC", "NC", "NC",         // pins 1-7
            "QC", "QB", "GND", "QD", "QA", "NC", "CKA");

    @Override
    public List<String> getPinLabels() {
        return PIN_LABELS;
    }
}
