// =====================================================================
// sequential-chip.js: port of SequentialChip.java
//
// Java → JavaScript:
//   - `int... clockPins` (Java varargs) becomes `...clockPins` (a JavaScript rest
//     parameter): both collect the remaining arguments into an array.
//   - `protected` methods: JavaScript has no protected. onClockEdge(), applyAsyncInputs(),
//     getBit() and setBit() are meant for subclasses only; that is a promise, not a rule.
//   - `public final boolean update(...)`: there is no `final` either; subclasses simply
//     must not override update().
//   - ChipState (a Java record) becomes a plain object { chipId, memory, lastClock }.
//     In JSON every object key is a string, so lastClock looks like {"3": false} in both
//     languages.
// =====================================================================

import { Chip } from './chip.js';
import { readsAsHighTtl } from './level.js';

/**
 * Base class for chips that remember something: flip-flops, shift registers, counters.
 *
 *  1. evaluate() (from Chip) only READS the memory and shows it on the output pins. It must
 *     never change the memory: the simulator calls it many times while the circuit settles.
 *  2. update() is called by the simulator once the circuit has settled. It compares each
 *     clock pin with its level last time; a change is an EDGE, and the subclass's
 *     onClockEdge() decides what to store. Then applyAsyncInputs() handles inputs like
 *     CLEAR that work without a clock.
 *
 * Subclasses name their stored bits ("Q1", "QA", ...) and give every bit a starting value
 * in their constructor with setBit(), so a fresh chip starts with Q = 0.
 */
export class SequentialChip extends Chip {
  constructor(id, name, pinCount, vccPin, gndPin, ...clockPins) {
    super(id, name, pinCount, vccPin, gndPin);
    this.clockPins = clockPins;
    this.memory = new Map();    // bit name → boolean (a Map keeps the order, like LinkedHashMap)
    this.lastClock = new Map(); // clock pin → was it HIGH at the last update? Missing = not seen yet
  }

  // ---- what subclasses implement ------------------------------------------------------

  /**
   * "Abstract": called when a clock pin changes level.
   * @param {number} clockPin which clock pin changed
   * @param {boolean} rising true for LOW→HIGH, false for HIGH→LOW
   * @param {string[]} pins the settled level on every pin just after the edge
   */
  onClockEdge(clockPin, rising, pins) {
    throw new Error(`${this.id}: onClockEdge() is not implemented`);
  }

  /** Inputs that act without a clock (e.g. CLEAR). Runs after the clock edges. Default: nothing. */
  applyAsyncInputs(pins) {
  }

  // ---- helpers for subclasses ----------------------------------------------------------

  getBit(name) {
    const value = this.memory.get(name);
    if (value === undefined) {
      throw new Error(`${this.id}: memory bit '${name}' was never set. `
        + 'Give it a starting value in the constructor.');
    }
    return value;
  }

  setBit(name, value) {
    this.memory.set(name, value);
  }

  // ---- used by the simulator -----------------------------------------------------------

  /**
   * Looks for clock edges and updates the memory.
   * @returns {boolean} true if any stored bit changed (the simulator must settle again)
   */
  update(pins) {
    const before = new Map(this.memory);

    for (const clockPin of this.clockPins) {
      const isHigh = readsAsHighTtl(pins[clockPin]);
      const wasHigh = this.lastClock.get(clockPin);
      // The very first time we see a clock there is no "before", so no edge.
      if (wasHigh !== undefined && wasHigh !== isHigh) {
        this.onClockEdge(clockPin, isHigh, pins);
      }
      this.lastClock.set(clockPin, isHigh);
    }
    this.applyAsyncInputs(pins);

    // Java compares the two maps with equals(); here we compare bit by bit.
    for (const [name, value] of this.memory) {
      if (before.get(name) !== value) {
        return true;
      }
    }
    return false;
  }

  /** Copies the memory out as a plain object, so the browser can send it back next time. */
  saveState() {
    return {
      chipId: this.id,
      memory: Object.fromEntries(this.memory),
      lastClock: Object.fromEntries(this.lastClock), // number keys become "3", "11", ...
    };
  }

  /**
   * Restores memory saved by saveState(). Anything that does not fit this chip (another
   * chip's state, unknown bit names, non-clock pins) is ignored.
   */
  loadState(state) {
    if (!state || state.chipId !== this.id) {
      return;
    }
    if (state.memory) {
      for (const [name, value] of Object.entries(state.memory)) {
        if (this.memory.has(name) && typeof value === 'boolean') {
          this.memory.set(name, value);
        }
      }
    }
    if (state.lastClock) {
      for (const clockPin of this.clockPins) {
        const wasHigh = state.lastClock[clockPin]; // the key 3 is looked up as "3"
        if (typeof wasHigh === 'boolean') {
          this.lastClock.set(clockPin, wasHigh);
        }
      }
    }
  }
}
