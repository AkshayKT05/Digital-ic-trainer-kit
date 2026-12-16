package com.akshay.trainerkit.engine.chips;

import com.akshay.trainerkit.engine.Level;
import com.akshay.trainerkit.engine.SequentialChip;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 7490: decade counter. Note: Vcc is pin 5 and GND is pin 10.
 *
 * <p>It is really two counters in one package, both counting on the <b>falling</b> edge:
 * <ul>
 *   <li>a divide-by-2 counter: clock CKA (pin 14), output QA (pin 12);</li>
 *   <li>a divide-by-5 counter: clock CKB (pin 1), outputs QB, QC, QD (pins 9, 8, 11),
 *       counting 0, 1, 2, 3, 4, 0, ... (QD QC QB = 000, 001, 010, 011, 100).</li>
 * </ul>
 * Wire QA to CKB and clock CKA: together they count 0..9 in BCD on QD QC QB QA.
 *
 * <p>Reset inputs (active HIGH, they work without a clock):
 * R0(1) AND R0(2) HIGH → count 0. R9(1) AND R9(2) HIGH → count 9 (1001); R9 wins over R0.
 * Remember that a floating TTL input reads as HIGH: if R0(1) and R0(2) are not connected,
 * the counter stays at 0. On the real kit you connect them to GND.
 */
public class IC7490 extends SequentialChip {

    private static final int CKB = 1;
    private static final int R0_1 = 2;
    private static final int R0_2 = 3;
    private static final int R9_1 = 6;
    private static final int R9_2 = 7;
    private static final int QC = 8;
    private static final int QB = 9;
    private static final int QD = 11;
    private static final int QA = 12;
    private static final int CKA = 14;

    public IC7490() {
        super("7490", "Decade counter", 14, 5, 10, CKA, CKB);
        setBit("QA", false);
        setBit("QB", false);
        setBit("QC", false);
        setBit("QD", false);
    }

    @Override
    public Set<Integer> getOutputPins() {
        return Set.of(QA, QB, QC, QD);
    }

    private static boolean setTo9(Level[] pins) {
        return pins[R9_1].readsAsHighTtl() && pins[R9_2].readsAsHighTtl();
    }

    private static boolean resetTo0(Level[] pins) {
        return pins[R0_1].readsAsHighTtl() && pins[R0_2].readsAsHighTtl();
    }

    @Override
    public Map<Integer, Level> evaluate(Level[] pins) {
        boolean qa;
        boolean qb;
        boolean qc;
        boolean qd;
        if (setTo9(pins)) {
            qa = true;     // 9 = 1001
            qb = false;
            qc = false;
            qd = true;
        } else if (resetTo0(pins)) {
            qa = false;
            qb = false;
            qc = false;
            qd = false;
        } else {
            qa = getBit("QA");
            qb = getBit("QB");
            qc = getBit("QC");
            qd = getBit("QD");
        }
        Map<Integer, Level> outputs = new HashMap<>();
        outputs.put(QA, Level.of(qa));
        outputs.put(QB, Level.of(qb));
        outputs.put(QC, Level.of(qc));
        outputs.put(QD, Level.of(qd));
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
            // Divide by 5: read QD QC QB as a number 0..4 and add one, wrapping 4 → 0.
            int count = (getBit("QB") ? 1 : 0) + (getBit("QC") ? 2 : 0) + (getBit("QD") ? 4 : 0);
            int next = count >= 4 ? 0 : count + 1;
            setBit("QB", (next & 1) != 0);
            setBit("QC", (next & 2) != 0);
            setBit("QD", (next & 4) != 0);
        }
    }

    @Override
    protected void applyAsyncInputs(Level[] pins) {
        if (setTo9(pins)) {
            setBit("QA", true);
            setBit("QB", false);
            setBit("QC", false);
            setBit("QD", true);
        } else if (resetTo0(pins)) {
            setBit("QA", false);
            setBit("QB", false);
            setBit("QC", false);
            setBit("QD", false);
        }
    }

    // ---- Pin diagram ----------------------------------------------------------------

    /** Datasheet pin names, pin 1 first. NC = not connected. */
    private static final List<String> PIN_LABELS = List.of(
            "CKB", "R0(1)", "R0(2)", "NC", "VCC", "R9(1)", "R9(2)",   // pins 1-7
            "QC", "QB", "GND", "QD", "QA", "NC", "CKA");

    @Override
    public List<String> getPinLabels() {
        return PIN_LABELS;
    }
}
