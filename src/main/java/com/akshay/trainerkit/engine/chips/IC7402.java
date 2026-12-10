package com.akshay.trainerkit.engine.chips;

import com.akshay.trainerkit.engine.QuadGateChip;

/**
 * 7402: quad 2-input NOR.
 * Note the different pinout: (2,3→1), (5,6→4), (8,9→10), (11,12→13).
 */
public class IC7402 extends QuadGateChip {

    public IC7402() {
        super("7402", "Quad 2-input NOR", NOR_7402_LAYOUT);
    }

    @Override
    protected boolean gate(boolean a, boolean b) {
        return !(a || b);
    }
}
