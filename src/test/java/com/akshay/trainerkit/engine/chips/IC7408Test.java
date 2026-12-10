package com.akshay.trainerkit.engine.chips;

import com.akshay.trainerkit.engine.QuadGateChip;
import org.junit.jupiter.api.Test;

class IC7408Test {

    @Test
    void andTruthTable() {
        //                                                         00     01     10     11
        ChipTestSupport.assertTwoInputTruthTable(new IC7408(), QuadGateChip.STANDARD_LAYOUT,
                new boolean[] {false, false, false, true});
    }
}
