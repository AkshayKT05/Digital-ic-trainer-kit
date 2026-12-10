package com.akshay.trainerkit.engine.chips;

import com.akshay.trainerkit.engine.QuadGateChip;

/** 7400: quad 2-input NAND. Gates: (1,2→3), (4,5→6), (9,10→8), (12,13→11). */
public class IC7400 extends QuadGateChip {

    public IC7400() {
        super("7400", "Quad 2-input NAND", STANDARD_LAYOUT);
    }

    @Override
    protected boolean gate(boolean a, boolean b) {
        return !(a && b);
    }
}
