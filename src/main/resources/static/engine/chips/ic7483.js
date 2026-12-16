// Port of IC7483.java: 4-bit binary full adder. Note: Vcc is pin 5 and GND is pin 12.

import { Chip } from '../chip.js';
import { levelOf, readsAsHighTtl } from '../level.js';

// Pins of each bit, index 0 = bit 1 (least significant) ... index 3 = bit 4.
const A_PINS = Object.freeze([10, 8, 3, 1]);
const B_PINS = Object.freeze([11, 7, 4, 16]);
const SUM_PINS = Object.freeze([9, 6, 2, 15]);
const CARRY_IN_PIN = 13;
const CARRY_OUT_PIN = 14;

/** Turns four input pins into a number, e.g. pins HIGH,LOW,HIGH,LOW → 0b0101 = 5. */
function readNumber(pins, bitPins) {
  let value = 0;
  for (let bit = 0; bit < 4; bit++) {
    if (readsAsHighTtl(pins[bitPins[bit]])) {
      value += 1 << bit; // 1 << bit is 2 to the power of bit
    }
  }
  return value;
}

export class IC7483 extends Chip {
  constructor() {
    super('7483', '4-bit binary full adder', 16, 5, 12);
  }

  getOutputPins() {
    return new Set([...SUM_PINS, CARRY_OUT_PIN]);
  }

  evaluate(pins) {
    // Read A and B as ordinary numbers 0..15.
    const a = readNumber(pins, A_PINS);
    const b = readNumber(pins, B_PINS);
    const carryIn = readsAsHighTtl(pins[CARRY_IN_PIN]) ? 1 : 0;

    const total = a + b + carryIn; // 0..31, so it fits in 5 bits

    const outputs = new Map();
    for (let bit = 0; bit < 4; bit++) {
      outputs.set(SUM_PINS[bit], levelOf(((total >> bit) & 1) === 1));
    }
    // The 5th bit (worth 16) is the carry-out.
    outputs.set(CARRY_OUT_PIN, levelOf(total >= 16));
    return outputs;
  }

  getPinLabels() {
    return [
      'A4', 'Σ3', 'A3', 'B3', 'VCC', 'Σ2', 'B2', 'A2', // pins 1-8
      'Σ1', 'A1', 'B1', 'GND', 'C0', 'C4', 'Σ4', 'B4',
    ];
  }
}
