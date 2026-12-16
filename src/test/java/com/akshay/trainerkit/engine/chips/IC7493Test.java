package com.akshay.trainerkit.engine.chips;

import com.akshay.trainerkit.engine.Level;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IC7493Test {

    private static final int CKA = 14;
    private static final int CKB = 1;

    /** The count as a number, from QD QC QB QA (pins 11, 8, 9, 12). */
    private static int count(IC7493 chip, Level[] pins) {
        Map<Integer, Level> out = chip.evaluate(pins);
        return (out.get(12) == Level.HIGH ? 1 : 0) + (out.get(9) == Level.HIGH ? 2 : 0)
                + (out.get(8) == Level.HIGH ? 4 : 0) + (out.get(11) == Level.HIGH ? 8 : 0);
    }

    /** Pins with the reset inactive (R0(1), R0(2) to GND), and both clocks LOW. */
    private static Level[] countingPins(IC7493 chip) {
        Level[] pins = ChipTestSupport.floatingPins(chip);
        pins[2] = Level.LOW;
        pins[3] = Level.LOW;
        // Both clocks start LOW. (A floating clock reads as HIGH, and its first LOW would
        // already be a falling edge, i.e. an extra count.)
        pins[CKA] = Level.LOW;
        pins[CKB] = Level.LOW;
        return pins;
    }

    @Test
    void countsZeroToFifteenWhenQaFeedsCkb() {
        IC7493 chip = new IC7493();
        Level[] pins = countingPins(chip);
        for (int expected = 1; expected <= 18; expected++) {
            // QA is wired to CKB: copy QA onto CKB after every CKA pulse, like the wire does.
            ChipTestSupport.setClock(chip, pins, CKA, Level.HIGH);
            ChipTestSupport.setClock(chip, pins, CKA, Level.LOW);
            pins[CKB] = chip.evaluate(pins).get(12);
            chip.update(pins);
            assertEquals(expected % 16, count(chip, pins), "after " + expected + " pulses");
        }
    }

    @Test
    void divideByEightSectionWrapsAfterSeven() {
        IC7493 chip = new IC7493();
        Level[] pins = countingPins(chip);
        for (int pulses = 1; pulses <= 9; pulses++) {
            ChipTestSupport.pulse(chip, pins, CKB);
            assertEquals((pulses % 8) * 2, count(chip, pins)); // QA stays 0
        }
    }

    @Test
    void countsOnlyOnTheFallingEdge() {
        IC7493 chip = new IC7493();
        Level[] pins = countingPins(chip);
        ChipTestSupport.setClock(chip, pins, CKA, Level.LOW);
        ChipTestSupport.setClock(chip, pins, CKA, Level.HIGH);
        assertEquals(0, count(chip, pins));
        ChipTestSupport.setClock(chip, pins, CKA, Level.LOW);
        assertEquals(1, count(chip, pins));
    }

    @Test
    void resetNeedsBothR0InputsHigh() {
        IC7493 chip = new IC7493();
        Level[] pins = countingPins(chip);
        ChipTestSupport.pulse(chip, pins, CKA);
        ChipTestSupport.pulse(chip, pins, CKB); // count 3
        assertEquals(3, count(chip, pins));

        pins[2] = Level.HIGH;                   // only one reset input: nothing happens
        chip.update(pins);
        assertEquals(3, count(chip, pins));

        pins[3] = Level.HIGH;                   // both: reset
        assertEquals(0, count(chip, pins), "the outputs show 0 at once");
        chip.update(pins);
        pins[2] = Level.LOW;
        pins[3] = Level.LOW;
        chip.update(pins);
        assertEquals(0, count(chip, pins), "and the memory is cleared");
    }
}
