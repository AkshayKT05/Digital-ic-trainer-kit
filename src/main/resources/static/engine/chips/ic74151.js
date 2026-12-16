// Port of IC74151.java: 8-to-1 multiplexer.

import { Chip } from '../chip.js';
import { levelOf, readsAsHighTtl } from '../level.js';

/** DATA_PINS[n] is the pin of input Dn. */
const DATA_PINS = Object.freeze([4, 3, 2, 1, 15, 14, 13, 12]);
const SELECT_A = 11;
const SELECT_B = 10;
const SELECT_C = 9;
const STROBE = 7;
const OUTPUT_Y = 5;
const OUTPUT_W = 6;

export class IC74151 extends Chip {
  constructor() {
    super('74151', '8-to-1 multiplexer', 16, 16, 8);
  }

  getOutputPins() {
    return new Set([OUTPUT_Y, OUTPUT_W]);
  }

  evaluate(pins) {
    const disabled = readsAsHighTtl(pins[STROBE]); // active LOW: HIGH means "off"

    let y;
    if (disabled) {
      y = false;
    } else {
      let select = 0;
      if (readsAsHighTtl(pins[SELECT_A])) {
        select += 1;
      }
      if (readsAsHighTtl(pins[SELECT_B])) {
        select += 2;
      }
      if (readsAsHighTtl(pins[SELECT_C])) {
        select += 4;
      }
      y = readsAsHighTtl(pins[DATA_PINS[select]]);
    }

    const outputs = new Map();
    outputs.set(OUTPUT_Y, levelOf(y));
    outputs.set(OUTPUT_W, levelOf(!y));
    return outputs;
  }

  getPinLabels() {
    return [
      'D3', 'D2', 'D1', 'D0', 'Y', 'W', '/G', 'GND', // pins 1-8
      'C', 'B', 'A', 'D7', 'D6', 'D5', 'D4', 'VCC',
    ];
  }
}
