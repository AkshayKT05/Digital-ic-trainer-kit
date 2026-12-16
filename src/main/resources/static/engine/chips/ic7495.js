// Port of IC7495.java: 4-bit shift register (shift right or parallel load), negative edge.

import { SequentialChip } from '../sequential-chip.js';
import { levelOf, readsAsHighTtl } from '../level.js';

const SERIAL_IN = 1;
const MODE = 6;
const CLK_LOAD = 8;   // "clock 2", used when MODE = 1
const CLK_SHIFT = 9;  // "clock 1", used when MODE = 0

// Index 0 = QA ... 3 = QD.
const PARALLEL_IN = Object.freeze([2, 3, 4, 5]);
const OUTPUTS = Object.freeze([13, 12, 11, 10]);
const BITS = Object.freeze(['QA', 'QB', 'QC', 'QD']);

export class IC7495 extends SequentialChip {
  constructor() {
    super('7495', '4-bit shift register', 14, 14, 7, CLK_SHIFT, CLK_LOAD);
    for (const bit of BITS) {
      this.setBit(bit, false);
    }
  }

  getOutputPins() {
    return new Set(OUTPUTS);
  }

  evaluate(pins) {
    const outputs = new Map();
    for (let i = 0; i < 4; i++) {
      outputs.set(OUTPUTS[i], levelOf(this.getBit(BITS[i])));
    }
    return outputs;
  }

  onClockEdge(clockPin, rising, pins) {
    if (rising) {
      return; // only HIGH → LOW counts
    }
    const parallelMode = readsAsHighTtl(pins[MODE]);
    if (clockPin === CLK_SHIFT && !parallelMode) {
      // Shift right. Go from QD down to QB so each stage copies the OLD value
      // of the stage before it.
      for (let i = 3; i >= 1; i--) {
        this.setBit(BITS[i], this.getBit(BITS[i - 1]));
      }
      this.setBit(BITS[0], readsAsHighTtl(pins[SERIAL_IN]));
    } else if (clockPin === CLK_LOAD && parallelMode) {
      for (let i = 0; i < 4; i++) {
        this.setBit(BITS[i], readsAsHighTtl(pins[PARALLEL_IN[i]]));
      }
    }
    // The other clock is ignored in the current mode.
  }

  getPinLabels() {
    return [
      'SER', 'A', 'B', 'C', 'D', 'MODE', 'GND', // pins 1-7
      'CLK2', 'CLK1', 'QD', 'QC', 'QB', 'QA', 'VCC',
    ];
  }
}
