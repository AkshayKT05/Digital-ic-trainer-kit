// Port of IC7404.java: hex inverter (six NOT gates).
// Gates: 1→2, 3→4, 5→6, 9→8, 11→10, 13→12.

import { Chip } from '../chip.js';
import { levelOf, readsAsHighTtl } from '../level.js';

/** Each row is [input, output]. */
const LAYOUT = Object.freeze([
  [1, 2],
  [3, 4],
  [5, 6],
  [9, 8],
  [11, 10],
  [13, 12],
]);

export class IC7404 extends Chip {
  constructor() {
    super('7404', 'Hex inverter (NOT)', 14, 14, 7);
  }

  getOutputPins() {
    return new Set(LAYOUT.map(([, out]) => out));
  }

  evaluate(pins) {
    const outputs = new Map();
    for (const [input, out] of LAYOUT) {
      outputs.set(out, levelOf(!readsAsHighTtl(pins[input])));
    }
    return outputs;
  }

  /** Pin names worked out from LAYOUT: gate 1 is 1A → 1Y, gate 2 is 2A → 2Y, ... */
  getPinLabels() {
    const labels = new Array(this.pinCount + 1); // index 0 unused, like pins[]
    LAYOUT.forEach(([input, out], g) => {
      labels[input] = `${g + 1}A`;
      labels[out] = `${g + 1}Y`;
    });
    labels[this.vccPin] = 'VCC';
    labels[this.gndPin] = 'GND';
    return labels.slice(1);
  }
}
