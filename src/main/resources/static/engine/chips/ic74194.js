// Port of IC74194.java: 4-bit universal shift register, positive edge, active-LOW clear.
// Modes (S1 S0): 00 hold, 01 shift right, 10 shift left, 11 parallel load.

import { SequentialChip } from '../sequential-chip.js';
import { levelOf, readsAsHighTtl } from '../level.js';

const CLEAR = 1;
const SERIAL_RIGHT = 2;
const SERIAL_LEFT = 7;
const S0 = 9;
const S1 = 10;
const CLK = 11;

// Index 0 = QA ... 3 = QD.
const PARALLEL_IN = Object.freeze([3, 4, 5, 6]);
const OUTPUTS = Object.freeze([15, 14, 13, 12]);
const BITS = Object.freeze(['QA', 'QB', 'QC', 'QD']);

export class IC74194 extends SequentialChip {
  constructor() {
    super('74194', '4-bit universal shift register', 16, 16, 8, CLK);
    for (const bit of BITS) {
      this.setBit(bit, false);
    }
  }

  getOutputPins() {
    return new Set(OUTPUTS);
  }

  evaluate(pins) {
    const clear = !readsAsHighTtl(pins[CLEAR]); // active LOW
    const outputs = new Map();
    for (let i = 0; i < 4; i++) {
      outputs.set(OUTPUTS[i], levelOf(!clear && this.getBit(BITS[i])));
    }
    return outputs;
  }

  onClockEdge(clockPin, rising, pins) {
    if (!rising) {
      return; // only LOW → HIGH counts
    }
    const s0 = readsAsHighTtl(pins[S0]);
    const s1 = readsAsHighTtl(pins[S1]);
    if (s1 && s0) {
      // Parallel load.
      for (let i = 0; i < 4; i++) {
        this.setBit(BITS[i], readsAsHighTtl(pins[PARALLEL_IN[i]]));
      }
    } else if (!s1 && s0) {
      // Shift right (towards QD). Work from QD backwards so we copy OLD values.
      for (let i = 3; i >= 1; i--) {
        this.setBit(BITS[i], this.getBit(BITS[i - 1]));
      }
      this.setBit(BITS[0], readsAsHighTtl(pins[SERIAL_RIGHT]));
    } else if (s1) {
      // Shift left (towards QA). Work from QA forwards so we copy OLD values.
      for (let i = 0; i <= 2; i++) {
        this.setBit(BITS[i], this.getBit(BITS[i + 1]));
      }
      this.setBit(BITS[3], readsAsHighTtl(pins[SERIAL_LEFT]));
    }
    // S1 = S0 = 0: hold.
  }

  applyAsyncInputs(pins) {
    if (!readsAsHighTtl(pins[CLEAR])) {
      for (const bit of BITS) {
        this.setBit(bit, false);
      }
    }
  }

  getPinLabels() {
    return [
      '/CLR', 'SR', 'A', 'B', 'C', 'D', 'SL', 'GND', // pins 1-8
      'S0', 'S1', 'CLK', 'QD', 'QC', 'QB', 'QA', 'VCC',
    ];
  }
}
