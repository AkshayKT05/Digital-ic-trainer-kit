// Port of IC7476.java: dual JK flip-flop, negative edge, with active-LOW preset and clear.
// Note: Vcc is pin 5 and GND is pin 13.

import { SequentialChip } from '../sequential-chip.js';
import { levelOf, readsAsHighTtl } from '../level.js';

// Column numbers inside one LAYOUT row.
const CLK = 0;
const PR = 1;
const CLR = 2;
const J = 3;
const K = 4;
const Q = 5;
const Q_BAR = 6;

/** Each row is one flip-flop: [CLK, /PR, /CLR, J, K, Q, /Q]. */
const LAYOUT = Object.freeze([
  [1, 2, 3, 4, 16, 15, 14],
  [6, 7, 8, 9, 12, 11, 10],
]);

function bitName(ff) {
  return `Q${ff + 1}`;
}

export class IC7476 extends SequentialChip {
  constructor() {
    super('7476', 'Dual JK flip-flop (-ve edge)', 16, 5, 13, 1, 6);
    this.setBit('Q1', false);
    this.setBit('Q2', false);
  }

  getOutputPins() {
    return new Set(LAYOUT.flatMap((row) => [row[Q], row[Q_BAR]]));
  }

  evaluate(pins) {
    const outputs = new Map();
    LAYOUT.forEach((row, ff) => {
      const preset = !readsAsHighTtl(pins[row[PR]]);
      const clear = !readsAsHighTtl(pins[row[CLR]]);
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
    if (rising) {
      return; // this chip only reacts to HIGH → LOW
    }
    LAYOUT.forEach((row, ff) => {
      if (row[CLK] !== clockPin) {
        return; // (inside forEach, return skips to the next row, like `continue`)
      }
      const j = readsAsHighTtl(pins[row[J]]);
      const k = readsAsHighTtl(pins[row[K]]);
      let q = this.getBit(bitName(ff));
      if (j && k) {
        q = !q;        // toggle
      } else if (j) {
        q = true;      // set
      } else if (k) {
        q = false;     // reset
      }
      // J = K = 0: hold, q stays the same
      this.setBit(bitName(ff), q);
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
    });
  }

  getPinLabels() {
    return [
      '1CLK', '/1PR', '/1CLR', '1J', 'VCC', '2CLK', '/2PR', '/2CLR', // pins 1-8
      '2J', '/2Q', '2Q', '2K', 'GND', '/1Q', '1Q', '1K',
    ];
  }
}
