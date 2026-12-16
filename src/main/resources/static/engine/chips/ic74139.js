// Port of IC74139.java: dual 2-to-4 decoder with active-LOW outputs.

import { Chip } from '../chip.js';
import { levelOf, readsAsHighTtl } from '../level.js';

/** Each row is one decoder: [enable /G, A, B, Y0, Y1, Y2, Y3]. */
const LAYOUT = Object.freeze([
  [1, 2, 3, 4, 5, 6, 7],
  [15, 14, 13, 12, 11, 10, 9],
]);

export class IC74139 extends Chip {
  constructor() {
    super('74139', 'Dual 2-to-4 decoder', 16, 16, 8);
  }

  getOutputPins() {
    const outputs = new Set();
    for (const decoder of LAYOUT) {
      for (let n = 0; n < 4; n++) {
        outputs.add(decoder[3 + n]);
      }
    }
    return outputs;
  }

  evaluate(pins) {
    const outputs = new Map();
    for (const decoder of LAYOUT) {
      const enabled = !readsAsHighTtl(pins[decoder[0]]); // active LOW
      let selected = 0;
      if (readsAsHighTtl(pins[decoder[1]])) {
        selected += 1;
      }
      if (readsAsHighTtl(pins[decoder[2]])) {
        selected += 2;
      }
      for (let n = 0; n < 4; n++) {
        const active = enabled && n === selected;
        outputs.set(decoder[3 + n], levelOf(!active)); // active LOW
      }
    }
    return outputs;
  }

  getPinLabels() {
    return [
      '/1G', '1A', '1B', '/1Y0', '/1Y1', '/1Y2', '/1Y3', 'GND', // pins 1-8
      '/2Y3', '/2Y2', '/2Y1', '/2Y0', '2B', '2A', '/2G', 'VCC',
    ];
  }
}
