package com.akshay.trainerkit.engine.chips;

import com.akshay.trainerkit.engine.QuadGateChip;
import org.junit.jupiter.api.Test;

class IC7432Test {

    @Test
    void orTruthTable() {
        //                                                         00     01    10    11
        ChipTestSupport.assertTwoInputTruthTable(new IC7432(), QuadGateChip.STANDARD_LAYOUT,
                new boolean[] {false, true, true, true});
    }
}
