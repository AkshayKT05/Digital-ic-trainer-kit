package com.akshay.trainerkit.engine.chips;

import com.akshay.trainerkit.engine.QuadGateChip;

/** 7408: quad 2-input AND. Gates: (1,2→3), (4,5→6), (9,10→8), (12,13→11). */
public class IC7408 extends QuadGateChip {

    public IC7408() {
        super("7408", "Quad 2-input AND", STANDARD_LAYOUT);
    }

    @Override
    protected boolean gate(boolean a, boolean b) {
        return a && b;
    }
}
