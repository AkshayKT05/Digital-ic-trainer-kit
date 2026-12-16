// Port of IC74138.java: 3-to-8 decoder with active-LOW outputs.

import { Chip } from '../chip.js';
import { levelOf, readsAsHighTtl } from '../level.js';

const INPUT_A = 1;
const INPUT_B = 2;
const INPUT_C = 3;
const ENABLE_G2A = 4; // active LOW
const ENABLE_G2B = 5; // active LOW
const ENABLE_G1 = 6;  // active HIGH

/** OUTPUT_PINS[n] is the pin of output Yn. */
const OUTPUT_PINS = Object.freeze([15, 14, 13, 12, 11, 10, 9, 7]);

export class IC74138 extends Chip {
  constructor() {
    super('74138', '3-to-8 decoder', 16, 16, 8);
  }

  getOutputPins() {
    return new Set(OUTPUT_PINS);
  }

  evaluate(pins) {
    const enabled = readsAsHighTtl(pins[ENABLE_G1])
      && !readsAsHighTtl(pins[ENABLE_G2A])
      && !readsAsHighTtl(pins[ENABLE_G2B]);

    let selected = 0;
    if (readsAsHighTtl(pins[INPUT_A])) {
      selected += 1;
    }
    if (readsAsHighTtl(pins[INPUT_B])) {
      selected += 2;
    }
    if (readsAsHighTtl(pins[INPUT_C])) {
      selected += 4;
    }

    const outputs = new Map();
    OUTPUT_PINS.forEach((pin, n) => {
      const active = enabled && n === selected;
      outputs.set(pin, levelOf(!active)); // active LOW
    });
    return outputs;
  }

  getPinLabels() {
    return [
      'A', 'B', 'C', '/G2A', '/G2B', 'G1', '/Y7', 'GND', // pins 1-8
      '/Y6', '/Y5', '/Y4', '/Y3', '/Y2', '/Y1', '/Y0', 'VCC',
    ];
  }
}
