package com.akshay.trainerkit.engine.chips;

import com.akshay.trainerkit.engine.QuadGateChip;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IC7402Test {

    @Test
    void norTruthTable() {
        //                                                         00    01     10     11
        ChipTestSupport.assertTwoInputTruthTable(new IC7402(), QuadGateChip.NOR_7402_LAYOUT,
                new boolean[] {true, false, false, false});
    }

    @Test
    void outputsAreOnPins1_4_10_13() {
        // The 7402 is the odd one out, so check its pinout explicitly.
        assertEquals(Set.of(1, 4, 10, 13), new IC7402().getOutputPins());
    }
}
