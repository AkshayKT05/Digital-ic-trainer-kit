// Port of IC7493.java: 4-bit binary counter. Note: Vcc is pin 5 and GND is pin 10.
//
// Two counters, both counting on the FALLING edge:
//   divide-by-2: clock CKA (pin 14), output QA (pin 12);
//   divide-by-8: clock CKB (pin 1), outputs QB, QC, QD (pins 9, 8, 11), counting 0..7.
// Wire QA to CKB and clock CKA: together they count 0..15 on QD QC QB QA.
// Reset: R0(1) AND R0(2) HIGH → 0 (no clock needed). Unconnected R0 pins read HIGH!

import { SequentialChip } from '../sequential-chip.js';
import { levelOf, readsAsHighTtl } from '../level.js';

const CKB = 1;
const R0_1 = 2;
const R0_2 = 3;
const QC = 8;
const QB = 9;
const QD = 11;
const QA = 12;
const CKA = 14;

function resetTo0(pins) {
  return readsAsHighTtl(pins[R0_1]) && readsAsHighTtl(pins[R0_2]);
}

export class IC7493 extends SequentialChip {
  constructor() {
    super('7493', '4-bit binary counter', 14, 5, 10, CKA, CKB);
    this.setBit('QA', false);
    this.setBit('QB', false);
    this.setBit('QC', false);
    this.setBit('QD', false);
  }

  getOutputPins() {
    return new Set([QA, QB, QC, QD]);
  }

  evaluate(pins) {
    const reset = resetTo0(pins);
    const outputs = new Map();
    outputs.set(QA, levelOf(!reset && this.getBit('QA')));
    outputs.set(QB, levelOf(!reset && this.getBit('QB')));
    outputs.set(QC, levelOf(!reset && this.getBit('QC')));
    outputs.set(QD, levelOf(!reset && this.getBit('QD')));
    return outputs;
  }

  onClockEdge(clockPin, rising, pins) {
    if (rising) {
      return; // this chip only counts on HIGH → LOW
    }
    if (clockPin === CKA) {
      this.setBit('QA', !this.getBit('QA')); // divide by 2: just toggle
    } else if (clockPin === CKB) {
      // Divide by 8: read QD QC QB as a number 0..7 and add one, wrapping 7 → 0.
      const count = (this.getBit('QB') ? 1 : 0) + (this.getBit('QC') ? 2 : 0) + (this.getBit('QD') ? 4 : 0);
      const next = (count + 1) % 8;
      this.setBit('QB', (next & 1) !== 0);
      this.setBit('QC', (next & 2) !== 0);
      this.setBit('QD', (next & 4) !== 0);
    }
  }

  applyAsyncInputs(pins) {
    if (resetTo0(pins)) {
      this.setBit('QA', false);
      this.setBit('QB', false);
      this.setBit('QC', false);
      this.setBit('QD', false);
    }
  }

  getPinLabels() {
    return [
      'CKB', 'R0(1)', 'R0(2)', 'NC', 'VCC', 'NC', 'NC', // pins 1-7
      'QC', 'QB', 'GND', 'QD', 'QA', 'NC', 'CKA',
    ];
  }
}
