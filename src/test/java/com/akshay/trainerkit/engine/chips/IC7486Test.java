package com.akshay.trainerkit.engine.chips;

import com.akshay.trainerkit.engine.QuadGateChip;
import org.junit.jupiter.api.Test;

class IC7486Test {

    @Test
    void xorTruthTable() {
        //                                                         00     01    10    11
        ChipTestSupport.assertTwoInputTruthTable(new IC7486(), QuadGateChip.STANDARD_LAYOUT,
                new boolean[] {false, true, true, false});
    }
}
