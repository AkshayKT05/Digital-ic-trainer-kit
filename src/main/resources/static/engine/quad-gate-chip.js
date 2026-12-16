// =====================================================================
// quad-gate-chip.js: port of QuadGateChip.java
//
// Java → JavaScript:
//   `public static final int[][] STANDARD_LAYOUT` becomes a `static` field of the class.
//   Arrays in JavaScript cannot be made truly constant by `const`, so we freeze them.
// =====================================================================

import { Chip } from './chip.js';
import { levelOf, readsAsHighTtl } from './level.js';

/**
 * Helper base class for the 14-pin "quad 2-input gate" chips (7400, 7402, 7408, 7432, 7486).
 * A subclass only says where the gates are (the layout) and what one gate does (gate()).
 */
export class QuadGateChip extends Chip {
  /** Pin layout used by 7400, 7408, 7432 and 7486. Each row is [inputA, inputB, output]. */
  static STANDARD_LAYOUT = Object.freeze([
    [1, 2, 3],
    [4, 5, 6],
    [9, 10, 8],
    [12, 13, 11],
  ]);

  /** Pin layout of the 7402 NOR chip: the output comes first on each side. */
  static NOR_7402_LAYOUT = Object.freeze([
    [2, 3, 1],
    [5, 6, 4],
    [8, 9, 10],
    [11, 12, 13],
  ]);

  constructor(id, name, layout) {
    super(id, name, 14, 14, 7);
    this.layout = layout;
  }

  /** "Abstract": the logic of one gate, e.g. a && b for AND. */
  gate(a, b) {
    throw new Error(`${this.id}: gate() is not implemented`);
  }

  getOutputPins() {
    return new Set(this.layout.map((g) => g[2]));
  }

  evaluate(pins) {
    const outputs = new Map();
    for (const [pinA, pinB, pinY] of this.layout) {
      const a = readsAsHighTtl(pins[pinA]);
      const b = readsAsHighTtl(pins[pinB]);
      outputs.set(pinY, levelOf(this.gate(a, b)));
    }
    return outputs;
  }

  /** Pin names worked out from the layout: 1A, 1B, 1Y, 2A, ... so they match the logic. */
  getPinLabels() {
    const labels = new Array(this.pinCount + 1); // index 0 unused, like pins[]
    this.layout.forEach(([pinA, pinB, pinY], g) => {
      labels[pinA] = `${g + 1}A`;
      labels[pinB] = `${g + 1}B`;
      labels[pinY] = `${g + 1}Y`;
    });
    labels[this.vccPin] = 'VCC';
    labels[this.gndPin] = 'GND';
    return labels.slice(1);
  }
}
