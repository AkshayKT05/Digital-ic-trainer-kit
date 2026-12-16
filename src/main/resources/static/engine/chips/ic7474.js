// Port of IC7474.java: dual D flip-flop, positive edge, with active-LOW preset and clear.

import { SequentialChip } from '../sequential-chip.js';
import { levelOf, readsAsHighTtl } from '../level.js';

// Column numbers inside one LAYOUT row, so the code below reads like the pin names.
const CLR = 0;
const D = 1;
const CLK = 2;
const PR = 3;
const Q = 4;
const Q_BAR = 5;

/** Each row is one flip-flop: [/CLR, D, CLK, /PR, Q, /Q]. */
const LAYOUT = Object.freeze([
  [1, 2, 3, 4, 5, 6],
  [13, 12, 11, 10, 9, 8],
]);

/** Memory bit name of flip-flop number ff (0 or 1). */
function bitName(ff) {
  return `Q${ff + 1}`;
}

export class IC7474 extends SequentialChip {
  constructor() {
    super('7474', 'Dual D flip-flop (+ve edge)', 14, 14, 7, 3, 11);
    this.setBit('Q1', false);
    this.setBit('Q2', false);
  }

  getOutputPins() {
    return new Set(LAYOUT.flatMap((row) => [row[Q], row[Q_BAR]]));
  }

  evaluate(pins) {
    const outputs = new Map();
    LAYOUT.forEach((row, ff) => {
      const preset = !readsAsHighTtl(pins[row[PR]]); // active LOW
      const clear = !readsAsHighTtl(pins[row[CLR]]); // active LOW
      let q;
      let qBar;
      if (preset && clear) {
        q = true;     // forbidden input: both outputs HIGH
        qBar = true;
      } else if (preset) {
        q = true;
        qBar = false;
      } else if (clear) {
        q = false;
        qBar = true;
      } else {
        q = this.getBit(bitName(ff));
        qBar = !q;
      }
      outputs.set(row[Q], levelOf(q));
      outputs.set(row[Q_BAR], levelOf(qBar));
    });
    return outputs;
  }

  onClockEdge(clockPin, rising, pins) {
    if (!rising) {
      return; // this chip only reacts to LOW → HIGH
    }
    LAYOUT.forEach((row, ff) => {
      if (row[CLK] === clockPin) {
        this.setBit(bitName(ff), readsAsHighTtl(pins[row[D]]));
      }
    });
  }

  applyAsyncInputs(pins) {
    LAYOUT.forEach((row, ff) => {
      const preset = !readsAsHighTtl(pins[row[PR]]);
      const clear = !readsAsHighTtl(pins[row[CLR]]);
      if (preset && !clear) {
        this.setBit(bitName(ff), true);
      } else if (clear && !preset) {
        this.setBit(bitName(ff), false);
      }
      // Both active: outputs are forced HIGH in evaluate(); the memory is left alone.
    });
  }

  getPinLabels() {
    return [
      '/1CLR', '1D', '1CLK', '/1PR', '1Q', '/1Q', 'GND', // pins 1-7
      '/2Q', '2Q', '/2PR', '2CLK', '2D', '/2CLR', 'VCC',
    ];
  }
}
