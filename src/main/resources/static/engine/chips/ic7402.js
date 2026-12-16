// Port of IC7402.java. Different layout! Gates: (2,3→1), (5,6→4), (8,9→10), (11,12→13).

import { QuadGateChip } from '../quad-gate-chip.js';

export class IC7402 extends QuadGateChip {
  constructor() {
    super('7402', 'Quad 2-input NOR', QuadGateChip.NOR_7402_LAYOUT);
  }

  gate(a, b) {
    return !(a || b);
  }
}
