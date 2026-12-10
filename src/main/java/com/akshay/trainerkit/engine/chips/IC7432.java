package com.akshay.trainerkit.engine.chips;

import com.akshay.trainerkit.engine.QuadGateChip;

/** 7432: quad 2-input OR. Gates: (1,2→3), (4,5→6), (9,10→8), (12,13→11). */
public class IC7432 extends QuadGateChip {

    public IC7432() {
        super("7432", "Quad 2-input OR", STANDARD_LAYOUT);
    }

    @Override
    protected boolean gate(boolean a, boolean b) {
        return a || b;
    }
}
