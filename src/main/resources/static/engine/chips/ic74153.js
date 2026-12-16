// Port of IC74153.java: dual 4-to-1 multiplexer (shared select inputs A and B).

import { Chip } from '../chip.js';
import { levelOf, readsAsHighTtl } from '../level.js';

const SELECT_A = 14;
const SELECT_B = 2;

/** Each row is one half: [strobe, C0, C1, C2, C3, output Y]. */
const LAYOUT = Object.freeze([
  [1, 6, 5, 4, 3, 7],
  [15, 10, 11, 12, 13, 9],
]);

export class IC74153 extends Chip {
  constructor() {
    super('74153', 'Dual 4-to-1 multiplexer', 16, 16, 8);
  }

  getOutputPins() {
    return new Set(LAYOUT.map((half) => half[5]));
  }

  evaluate(pins) {
    let select = 0;
    if (readsAsHighTtl(pins[SELECT_A])) {
      select += 1;
    }
    if (readsAsHighTtl(pins[SELECT_B])) {
      select += 2;
    }

    const outputs = new Map();
    for (const half of LAYOUT) {
      const disabled = readsAsHighTtl(pins[half[0]]); // strobe is active LOW
      // Data input Cn is in column 1 + n of the row.
      const y = !disabled && readsAsHighTtl(pins[half[1 + select]]);
      outputs.set(half[5], levelOf(y));
    }
    return outputs;
  }

  getPinLabels() {
    return [
      '/1G', 'B', '1C3', '1C2', '1C1', '1C0', '1Y', 'GND', // pins 1-8
      '2Y', '2C0', '2C1', '2C2', '2C3', 'A', '/2G', 'VCC',
    ];
  }
}
