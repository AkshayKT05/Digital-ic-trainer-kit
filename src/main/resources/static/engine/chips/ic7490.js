// Port of IC7490.java: decade counter. Note: Vcc is pin 5 and GND is pin 10.
//
// Two counters, both counting on the FALLING edge:
//   divide-by-2: clock CKA (pin 14), output QA (pin 12);
//   divide-by-5: clock CKB (pin 1), outputs QB, QC, QD (pins 9, 8, 11), counting 0..4.
// Wire QA to CKB and clock CKA: together they count 0..9 in BCD on QD QC QB QA.
// Resets (active HIGH, no clock needed): R0(1) AND R0(2) → 0; R9(1) AND R9(2) → 9; R9 wins.
// A floating input reads as HIGH, so unconnected R0 pins keep the counter at 0.

import { SequentialChip } from '../sequential-chip.js';
import { levelOf, readsAsHighTtl } from '../level.js';

const CKB = 1;
const R0_1 = 2;
const R0_2 = 3;
const R9_1 = 6;
const R9_2 = 7;
const QC = 8;
const QB = 9;
const QD = 11;
const QA = 12;
const CKA = 14;

function setTo9(pins) {
  return readsAsHighTtl(pins[R9_1]) && readsAsHighTtl(pins[R9_2]);
}

function resetTo0(pins) {
  return readsAsHighTtl(pins[R0_1]) && readsAsHighTtl(pins[R0_2]);
}

export class IC7490 extends SequentialChip {
  constructor() {
    super('7490', 'Decade counter', 14, 5, 10, CKA, CKB);
    this.setBit('QA', false);
    this.setBit('QB', false);
    this.setBit('QC', false);
    this.setBit('QD', false);
  }

  getOutputPins() {
    return new Set([QA, QB, QC, QD]);
  }

  evaluate(pins) {
    let qa;
    let qb;
    let qc;
    let qd;
    if (setTo9(pins)) {
      qa = true;     // 9 = 1001
      qb = false;
      qc = false;
      qd = true;
    } else if (resetTo0(pins)) {
      qa = false;
      qb = false;
      qc = false;
      qd = false;
    } else {
      qa = this.getBit('QA');
      qb = this.getBit('QB');
      qc = this.getBit('QC');
      qd = this.getBit('QD');
    }
    const outputs = new Map();
    outputs.set(QA, levelOf(qa));
    outputs.set(QB, levelOf(qb));
    outputs.set(QC, levelOf(qc));
    outputs.set(QD, levelOf(qd));
    return outputs;
  }

  onClockEdge(clockPin, rising, pins) {
    if (rising) {
      return; // this chip only counts on HIGH → LOW
    }
    if (clockPin === CKA) {
      this.setBit('QA', !this.getBit('QA')); // divide by 2: just toggle
    } else if (clockPin === CKB) {
      // Divide by 5: read QD QC QB as a number 0..4 and add one, wrapping 4 → 0.
      const count = (this.getBit('QB') ? 1 : 0) + (this.getBit('QC') ? 2 : 0) + (this.getBit('QD') ? 4 : 0);
      const next = count >= 4 ? 0 : count + 1;
      this.setBit('QB', (next & 1) !== 0);
      this.setBit('QC', (next & 2) !== 0);
      this.setBit('QD', (next & 4) !== 0);
    }
  }

  applyAsyncInputs(pins) {
    if (setTo9(pins)) {
      this.setBit('QA', true);
      this.setBit('QB', false);
      this.setBit('QC', false);
      this.setBit('QD', true);
    } else if (resetTo0(pins)) {
      this.setBit('QA', false);
      this.setBit('QB', false);
      this.setBit('QC', false);
      this.setBit('QD', false);
    }
  }

  getPinLabels() {
    return [
      'CKB', 'R0(1)', 'R0(2)', 'NC', 'VCC', 'R9(1)', 'R9(2)', // pins 1-7
      'QC', 'QB', 'GND', 'QD', 'QA', 'NC', 'CKA',
    ];
  }
}
