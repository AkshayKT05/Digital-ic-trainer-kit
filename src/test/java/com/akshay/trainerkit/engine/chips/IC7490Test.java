package com.akshay.trainerkit.engine.chips;

import com.akshay.trainerkit.engine.Level;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IC7490Test {

    private static final int CKA = 14;
    private static final int CKB = 1;

    /** The count as a number, from QD QC QB QA (pins 11, 8, 9, 12). */
    private static int count(IC7490 chip, Level[] pins) {
        Map<Integer, Level> out = chip.evaluate(pins);
        return (out.get(12) == Level.HIGH ? 1 : 0) + (out.get(9) == Level.HIGH ? 2 : 0)
                + (out.get(8) == Level.HIGH ? 4 : 0) + (out.get(11) == Level.HIGH ? 8 : 0);
    }

    /** Pins with R0 and R9 to GND (resets inactive, like on the lab bench) and both clocks LOW. */
    private static Level[] countingPins(IC7490 chip) {
        Level[] pins = ChipTestSupport.floatingPins(chip);
        pins[2] = Level.LOW;
        pins[3] = Level.LOW;
        pins[6] = Level.LOW;
        pins[7] = Level.LOW;
        // Both clocks start LOW. (A floating clock reads as HIGH, and its first LOW would
        // already be a falling edge, i.e. an extra count.)
        pins[CKA] = Level.LOW;
        pins[CKB] = Level.LOW;
        return pins;
    }

    @Test
    void countsZeroToNineInBcdWhenQaFeedsCkb() {
        IC7490 chip = new IC7490();
        Level[] pins = countingPins(chip);
        for (int expected = 1; expected <= 12; expected++) {
            // QA is wired to CKB: copy QA onto CKB after every CKA pulse, like the wire does.
            ChipTestSupport.setClock(chip, pins, CKA, Level.HIGH);
            ChipTestSupport.setClock(chip, pins, CKA, Level.LOW);
            pins[CKB] = chip.evaluate(pins).get(12);
            chip.update(pins);
            assertEquals(expected % 10, count(chip, pins), "after " + expected + " pulses");
        }
    }

    @Test
    void countsOnlyOnTheFallingEdge() {
        IC7490 chip = new IC7490();
        Level[] pins = countingPins(chip);
        ChipTestSupport.setClock(chip, pins, CKA, Level.LOW);
        ChipTestSupport.setClock(chip, pins, CKA, Level.HIGH); // rising: nothing
        assertEquals(0, count(chip, pins));
        ChipTestSupport.setClock(chip, pins, CKA, Level.LOW);  // falling: QA = 1
        assertEquals(1, count(chip, pins));
    }

    @Test
    void divideByFiveSectionWrapsAfterFour() {
        IC7490 chip = new IC7490();
        Level[] pins = countingPins(chip);
        int[] expectedQdQcQb = {1, 2, 3, 4, 0, 1};
        for (int value : expectedQdQcQb) {
            ChipTestSupport.pulse(chip, pins, CKB);
            assertEquals(value * 2, count(chip, pins)); // QA stays 0, so count = 2 × (QD QC QB)
        }
    }

    @Test
    void resetsToZeroAndSetsToNineAndR9Wins() {
        IC7490 chip = new IC7490();
        Level[] pins = countingPins(chip);
        ChipTestSupport.pulse(chip, pins, CKB);
        ChipTestSupport.pulse(chip, pins, CKB); // count 4
        assertEquals(4, count(chip, pins));

        pins[2] = Level.HIGH;
        pins[3] = Level.HIGH;                   // R0 active
        assertEquals(0, count(chip, pins), "R0 shows 0 at once");
        chip.update(pins);
        pins[6] = Level.HIGH;
        pins[7] = Level.HIGH;                   // R9 active too: R9 wins
        chip.update(pins);
        assertEquals(9, count(chip, pins));

        pins[2] = Level.LOW;
        pins[3] = Level.LOW;
        pins[6] = Level.LOW;
        pins[7] = Level.LOW;
        chip.update(pins);
        assertEquals(9, count(chip, pins), "9 is remembered after R9 is released");
    }

    @Test
    void floatingResetInputsKeepTheCounterAtZero() {
        IC7490 chip = new IC7490();
        Level[] pins = ChipTestSupport.floatingPins(chip); // R0 inputs float = HIGH
        pins[6] = Level.LOW;
        pins[7] = Level.LOW;
        ChipTestSupport.pulse(chip, pins, CKA);
        assertEquals(0, count(chip, pins));
    }
}
