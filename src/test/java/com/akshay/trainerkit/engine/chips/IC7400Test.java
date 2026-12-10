package com.akshay.trainerkit.engine.chips;

import com.akshay.trainerkit.engine.Level;
import com.akshay.trainerkit.engine.QuadGateChip;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IC7400Test {

    @Test
    void nandTruthTable() {
        //                                                         00    01    10    11
        ChipTestSupport.assertTwoInputTruthTable(new IC7400(), QuadGateChip.STANDARD_LAYOUT,
                new boolean[] {true, true, true, false});
    }

    @Test
    void floatingInputsReadAsHigh() {
        // Both inputs unconnected = 1 NAND 1 = 0 (TTL behaviour).
        IC7400 chip = new IC7400();
        assertEquals(Level.LOW, chip.evaluate(ChipTestSupport.floatingPins(chip)).get(3));
    }
}
