package com.akshay.trainerkit.engine.chips;

import com.akshay.trainerkit.engine.QuadGateChip;

/** 7486: quad 2-input XOR. Gates: (1,2→3), (4,5→6), (9,10→8), (12,13→11). */
public class IC7486 extends QuadGateChip {

    public IC7486() {
        super("7486", "Quad 2-input XOR", STANDARD_LAYOUT);
    }

    @Override
    protected boolean gate(boolean a, boolean b) {
        return a != b;
    }
}
