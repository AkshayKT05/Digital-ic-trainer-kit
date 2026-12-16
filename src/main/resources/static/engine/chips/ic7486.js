// Port of IC7486.java. Gates: (1,2→3), (4,5→6), (9,10→8), (12,13→11).

import { QuadGateChip } from '../quad-gate-chip.js';

export class IC7486 extends QuadGateChip {
  constructor() {
    super('7486', 'Quad 2-input XOR', QuadGateChip.STANDARD_LAYOUT);
  }

  gate(a, b) {
    return a !== b;
  }
}
